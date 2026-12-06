"""TEMPORARY dependency report for one CI job.

Compares the dependency cache listings snapshot.sh took after setup and at the end of the job,
counts the HTTP requests and redirects Gradle logged in the --debug logs gradle.sh kept and the
downloads Robolectric logged in the test result XML, and writes them to the step summary and one
notice annotation. The full lists go to RUNNER_TEMP/dependency-report/lists, which the action
uploads; the debug logs are never uploaded. Evidence that is missing is reported as unavailable,
never as zero. Never fails the job.

Environment: RUNNER_TEMP, GITHUB_WORKSPACE, GITHUB_STEP_SUMMARY, GITHUB_WORKFLOW, GITHUB_JOB,
GITHUB_RUN_ID, GITHUB_RUN_ATTEMPT, GITHUB_EVENT_NAME, GITHUB_SHA, and UNIT_TESTS ('true' for a job
that runs the unit tests).
"""

import os
import re
import sys
import traceback
from collections import Counter
from urllib.parse import urlsplit

CENTRAL_HOSTS = ("repo.maven.apache.org", "repo1.maven.org")
DEFAULT_MIRROR_URL = "https://maven-central.storage-download.googleapis.com/maven2/"
UNAVAILABLE = "unavailable"
NOT_APPLICABLE = "n.a."
LIST_LIMIT = 1500

# HttpClientHelper, before each request Gradle sends.
GRADLE_REQUEST = re.compile(r"Performing HTTP (\S+): (\S+)")
# Apache HttpClient's RedirectExec, before it follows a redirect inside the same request.
GRADLE_REDIRECT = re.compile(r"Redirecting to '([^']+)'")
# Robolectric's MavenArtifactFetcher, before each download.
ROBOLECTRIC_TRANSFER = re.compile(r"Transferring (https?://[^\s<>\"'&]+)")
# The logger category, the third field of a Gradle --debug line.
CATEGORY = re.compile(r"^\S+ \[[A-Z]+\] \[([^\]]*)\]")


def host_of(url):
    try:
        return (urlsplit(url).hostname or "").lower()
    except ValueError:
        return ""


def is_central(url):
    return host_of(url) in CENTRAL_HOSTS


def read_list(path):
    """The lines of a listing snapshot.sh wrote, or None when it wrote none."""
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            return {line.rstrip("\n") for line in f if line.strip()}
    except OSError:
        return None


def read_env(path):
    """The key=value lines of a file, or None when there is no file."""
    values = {}
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            for line in f:
                key, sep, value = line.rstrip("\n").partition("=")
                if sep:
                    values[key] = value
    except OSError:
        return None
    return values


def read_text(path):
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            return f.read().strip()
    except OSError:
        return None


def snapshots(out, name):
    """(after-setup listing, new paths): either is None when its evidence is missing."""
    before = read_list(os.path.join(out, f"{name}.setup.txt"))
    after = read_list(os.path.join(out, f"{name}.end.txt"))
    if before is None or after is None:
        return before, after is not None, None
    return before, True, sorted(after - before)


class GradleLogs:
    def __init__(self, log_dir):
        self.invocations = []  # (log name, args, rc or None)
        self.requests = []  # (method, url)
        self.redirects = []  # target url
        self.central_mentions = 0
        self.mention_categories = Counter()
        try:
            names = sorted(n for n in os.listdir(log_dir) if n.endswith(".log"))
        except OSError:
            names = []
        for name in names:
            path = os.path.join(log_dir, name)
            base = path[: -len(".log")]
            rc = read_text(base + ".rc")
            self.invocations.append((name, read_text(base + ".args") or "", rc or None))
            with open(path, encoding="utf-8", errors="replace") as f:
                for line in f:
                    self._scan(line)

    def _scan(self, line):
        if "Performing HTTP" in line:
            match = GRADLE_REQUEST.search(line)
            if match:
                self.requests.append((match.group(1), match.group(2)))
        if "Redirecting to" in line:
            match = GRADLE_REDIRECT.search(line)
            if match:
                self.redirects.append(match.group(1))
        if any(host in line for host in CENTRAL_HOSTS):
            self.central_mentions += 1
            match = CATEGORY.match(line)
            self.mention_categories[match.group(1) if match else "(no prefix)"] += 1

    @property
    def ran(self):
        return bool(self.invocations)

    @property
    def all_succeeded(self):
        return self.ran and all(rc == "0" for _, _, rc in self.invocations)

    def ran_unit_tests(self):
        return any("UnitTest" in args for _, args, _ in self.invocations)


def test_result_files(workspace):
    found = []
    for dirpath, dirnames, filenames in os.walk(workspace):
        if "test-results" in dirpath.split(os.sep):
            found.extend(os.path.join(dirpath, n) for n in filenames if n.endswith(".xml"))
            continue
        dirnames[:] = [d for d in dirnames if d not in (".git", ".gradle")]
        if os.path.basename(dirpath) == "build":
            dirnames[:] = [d for d in dirnames if d == "test-results"]
    return sorted(found)


def robolectric_transfers(files):
    urls = []
    for path in files:
        with open(path, encoding="utf-8", errors="replace") as f:
            for line in f:
                if "Transferring" in line:
                    urls.extend(ROBOLECTRIC_TRANSFER.findall(line))
    return urls


def fmt(value):
    return UNAVAILABLE if value is None else str(value)


def count(items):
    return None if items is None else len(items)


def escape_annotation(text):
    return text.replace("%", "%25").replace("\r", "%0D").replace("\n", "%0A")


def write_lists(lists_dir, lists):
    """Full lists as text files for the uploaded artifact; an unavailable list gets no file."""
    os.makedirs(lists_dir, exist_ok=True)
    for name, items in lists.items():
        if items is None:
            continue
        tmp = os.path.join(lists_dir, f".{name}.tmp")
        with open(tmp, "w", encoding="utf-8") as f:
            f.writelines(f"{item}\n" for item in items)
        os.replace(tmp, os.path.join(lists_dir, name))


def host_table(title, column, counter):
    if not counter:
        return []
    lines = [f"### {title}", "", f"| host | {column} |", "|---|---|"]
    lines.extend(f"| {h or '?'} | {c} |" for h, c in sorted(counter.items()))
    return lines + [""]


def build(env):
    out = os.path.join(env["RUNNER_TEMP"], "dependency-report")
    workspace = env.get("GITHUB_WORKSPACE") or os.getcwd()
    unit_tests_job = env.get("UNIT_TESTS", "false") == "true"
    artifact = f"dependency-report-{env.get('GITHUB_JOB', '')}-{env.get('GITHUB_RUN_ATTEMPT', '')}"

    setup = read_env(os.path.join(out, "setup.env"))
    mirror_installed = None if setup is None or "mirror_installed" not in setup else setup["mirror_installed"]
    mirror_url = (setup or {}).get("mirror_url") or DEFAULT_MIRROR_URL
    mirror_host = host_of(mirror_url)
    robolectric_logging = (setup or {}).get("robolectric_logging") == "yes"

    files_before, files_end, files_new = snapshots(out, "files-2.1")
    m2_before, m2_end, m2_new = snapshots(out, "m2-robolectric")

    logs = GradleLogs(os.path.join(out, "gradle-logs"))
    if logs.ran:
        gradle_hosts = Counter(host_of(url) for _, url in logs.requests)
        redirect_hosts = Counter(host_of(url) for url in logs.redirects)
        central_requests = [f"{m} {u}" for m, u in logs.requests if is_central(u)]
        central_redirects = [u for u in logs.redirects if is_central(u)]
        gradle_mirror = gradle_hosts[mirror_host]
        central_mentions = logs.central_mentions
    else:
        gradle_hosts = redirect_hosts = Counter()
        central_requests = central_redirects = None
        gradle_mirror = central_mentions = None

    robo_hosts = Counter()
    central_transfers = None
    robo_mirror = None
    if unit_tests_job:
        xml_files = test_result_files(workspace)
        test_xml_files = str(len(xml_files))
        unit_tests_ran = "yes" if logs.ran_unit_tests() else "no"
        if xml_files and robolectric_logging:
            transfers = robolectric_transfers(xml_files)
            robo_hosts = Counter(host_of(url) for url in transfers)
            central_transfers = [u for u in transfers if is_central(u)]
            robo_mirror = robo_hosts[mirror_host]
    else:
        test_xml_files = unit_tests_ran = NOT_APPLICABLE

    incomplete = []
    if not logs.ran:
        incomplete.append("no Gradle invocation was recorded")
    incomplete.extend(
        f"Gradle invocation {name} " + ("left no exit code (killed?)" if rc is None else f"exited {rc}")
        for name, _, rc in logs.invocations
        if rc != "0"
    )
    if setup is None or files_before is None or m2_before is None:
        incomplete.append("the after-setup snapshot is missing")
    if not files_end or not m2_end:
        incomplete.append("the end snapshot is missing")
    if unit_tests_job and not robolectric_logging:
        incomplete.append("Robolectric logging was not installed")
    if unit_tests_job and test_xml_files == "0":
        incomplete.append("there is no test result XML")
    evidence_complete = "no" if incomplete else "yes"

    if unit_tests_job:
        robo_central_value = fmt(count(central_transfers))
        robo_mirror_value = fmt(robo_mirror)
    else:
        robo_central_value = robo_mirror_value = NOT_APPLICABLE

    counts = [
        ("workflow", env.get("GITHUB_WORKFLOW", "")),
        ("job", env.get("GITHUB_JOB", "")),
        ("run", env.get("GITHUB_RUN_ID", "")),
        ("attempt", env.get("GITHUB_RUN_ATTEMPT", "")),
        ("event", env.get("GITHUB_EVENT_NAME", "")),
        ("sha", env.get("GITHUB_SHA", "")[:7]),
        ("evidence_complete", evidence_complete),
        ("mirror_installed", fmt(mirror_installed)),
        ("files21_after_setup", fmt(count(files_before))),
        ("files21_new", fmt(count(files_new))),
        ("m2_robolectric_new", fmt(count(m2_new))),
        ("gradle_central_requests", fmt(count(central_requests))),
        ("gradle_central_redirects", fmt(count(central_redirects))),
        ("central_mentions", fmt(central_mentions)),
        ("robolectric_central_transfers", robo_central_value),
        ("gradle_mirror_requests", fmt(gradle_mirror)),
        ("robolectric_mirror_transfers", robo_mirror_value),
        ("unit_tests_ran", unit_tests_ran),
        ("test_xml_files", test_xml_files),
    ]
    notice = "; ".join(f"{k}={v}" for k, v in counts)

    lists = {
        "files-2.1-new.txt": files_new,
        "m2-robolectric-new.txt": m2_new,
        "gradle-central-requests.txt": central_requests,
        "gradle-central-redirects.txt": central_redirects,
        "robolectric-central-transfers.txt": central_transfers,
    }
    try:
        write_lists(os.path.join(out, "lists"), lists)
        lists_error = None
    except OSError as e:
        lists_error = e
        print(f"::warning::dependency report: could not write the full lists: {e}")
    if lists_error is None:
        full_list = f"the full list is in the artifact {artifact}"
        full_lists = f"the artifact {artifact} has them in full"
    else:
        full_list = full_lists = f"the full lists could not be written to the artifact {artifact}"
    truncated = [name for name, items in lists.items() if items is not None and len(items) > LIST_LIMIT]

    def code_list(items):
        lines = ["```"] + list(items[:LIST_LIMIT]) + ["```"]
        if len(items) > LIST_LIMIT:
            lines.append(f"{len(items) - LIST_LIMIT} more not shown; {full_list}.")
        return lines

    md = ["## Dependency report (temporary)", ""]
    md.append("| | |")
    md.append("|---|---|")
    md.extend(f"| {k} | {v} |" for k, v in counts)
    md.append(f"| mirror host | {mirror_host or UNAVAILABLE} |")
    md.append("")
    if incomplete:
        md.append("Evidence is incomplete, so the counts may be too low: " + "; ".join(incomplete) + ".")
        md.append("")
    if lists_error is not None:
        md.append(f"Writing the full lists failed: {lists_error}.")
        md.append("")
    if truncated:
        md.append(f"Some lists are cut at {LIST_LIMIT} entries here; {full_lists}.")
        md.append("")
    md.append(
        "What is counted: the requests Gradle's HTTP resource client logged as sent (`Performing HTTP`, at debug level), "
        "the redirects it logged as followed inside those requests (`Redirecting to`), and "
        "the downloads Robolectric logged as started (`Transferring`, in the test result XML). Each is "
        "logged before connecting, so one may have failed before it reached the host: "
        "gradle_central_requests + gradle_central_redirects + robolectric_central_transfers is an upper "
        "bound on the requests from that client and Robolectric that reached Maven "
        "Central, given complete evidence. central_mentions counts every Gradle debug log line naming a "
        "Maven Central host, including repository lists and connection lines, as a cross-check for paths "
        "not counted above. Not observed: other processes and clients (the setup actions, the Gradle "
        "wrapper's distribution download, any download a test makes other than Robolectric's), and "
        "Robolectric output Gradle did not record in a test result XML. New files are regular-file paths present at the end of the job and "
        "absent right after setup, not downloads or bytes. `unavailable` means the evidence is missing, "
        "not zero."
    )
    md.append("")

    if logs.invocations:
        md.append("### Gradle invocations")
        md.append("")
        md.extend(
            f"- `{name}` exit {rc if rc is not None else 'missing (killed?)'}: `{args}`"
            for name, args, rc in logs.invocations
        )
        md.append("")

    md.extend(host_table("Gradle requests by host", "requests", gradle_hosts))
    md.extend(host_table("Gradle redirects by target host", "redirects", redirect_hosts))
    md.extend(host_table("Robolectric transfers by host", "transfers", robo_hosts))
    if logs.mention_categories:
        md.append("### Gradle debug log lines naming a Maven Central host, by logger")
        md.append("")
        md.append("| logger | lines |")
        md.append("|---|---|")
        md.extend(f"| {c} | {n} |" for c, n in logs.mention_categories.most_common())
        md.append("")

    for title, value, items in [
        ("Gradle requests to Maven Central", fmt(count(central_requests)), central_requests),
        ("Gradle redirects to Maven Central", fmt(count(central_redirects)), central_redirects),
        ("Robolectric transfers from Maven Central", robo_central_value, central_transfers),
    ]:
        md.append(f"### {title}: {value}")
        md.append("")
        if items:
            md.extend(code_list(items))
            md.append("")

    md.append(f"### New files under files-2.1: {fmt(count(files_new))}")
    md.append("")
    if files_new:
        groups = Counter(path.split("/", 1)[0] for path in files_new)
        md.append("| group | new files |")
        md.append("|---|---|")
        md.extend(f"| {g} | {c} |" for g, c in sorted(groups.items()))
        md.append("")
        md.append("<details><summary>All new files</summary>")
        md.append("")
        md.extend(code_list(files_new))
        md.append("")
        md.append("</details>")
        md.append("")
    md.append(f"### New files under ~/.m2/repository/org/robolectric: {fmt(count(m2_new))}")
    md.append("")
    if m2_new:
        md.extend(code_list(m2_new))
        md.append("")

    return notice, "\n".join(md) + "\n"


def main():
    env = dict(os.environ)
    try:
        notice, summary = build(env)
    except Exception:
        traceback.print_exc()
        print("::warning::dependency report failed, see the log above")
        return 0
    print(f"::notice title=Dependency report::{escape_annotation(notice)}")
    summary_path = env.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        try:
            with open(summary_path, "a", encoding="utf-8") as f:
                f.write(summary)
        except OSError as e:
            print(f"::warning::dependency report: could not write the step summary: {e}")
    else:
        sys.stdout.write(summary)
    return 0


if __name__ == "__main__":
    sys.exit(main())
