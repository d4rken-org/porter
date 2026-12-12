#!/usr/bin/env python3
"""Start Porter the way a user does, from the app itself, and make it survive a reboot."""
import argparse
import importlib.util
import re
from pathlib import Path
import shlex
import time
import xml.etree.ElementTree as ET

spec = importlib.util.spec_from_file_location("porter_smoke", Path(__file__).with_name("emulator-smoke.py"))
base = importlib.util.module_from_spec(spec)
spec.loader.exec_module(base)

# The port adbd is told to listen on. Nothing about it is special; the app reads whichever port
# the device reports, and this is only what the harness sets it to.
TCP_PORT = "5555"
# A reboot has to bring back the framework, the manager's boot receiver, its worker, and the
# connection that worker makes, so "nothing came back" needs a generous window to mean anything.
BOOT_TIMEOUT = 300
# Told apart from an empty reply, which a failed adb call also produces.
NO_PROCESS = "porter-ci-no-server"
# What WorkManager logs when it hands the work to the worker, which is what tells a worker that
# actually ran from one that was only enqueued.
WORKER_STARTED = "Starting work for eu.darken.porter.manager.worker.AdbStartWorker"
# How long the no-port case waits before calling the absence of a server a result. The worker
# retries with backoff, so this only has to outlive the first attempt.
NO_START_SETTLE = 60
# What the manager logs when it turns down a BOOT_COMPLETED for a boot that needs no start.
BOOT_IGNORED = "needs no start; ignoring BOOT_COMPLETED"
# Android 15, which sends BOOT_COMPLETED to an app leaving the stopped state.
UNSTOP_BOOT_SDK = 35
SETTINGS_DIR = "/data/user_de/0/eu.darken.porter/shared_prefs"
AUTOMATION_TOKEN = "porter-ci-automation-token"
AUTOMATION_SECRETS = ('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>'
                      f'<map><string name="auth_token">{AUTOMATION_TOKEN}</string></map>')
SETTINGS = "com.android.settings"
SYSTEMUI = "com.android.systemui"
# Where the system keeps paired keys and the networks wireless debugging is always allowed on.
ADB_KEYSTORE = "/data/misc/adb/adb_temp_keys.xml"
SECURE_SETTINGS = "android.permission.WRITE_SECURE_SETTINGS"
WIRELESS_OFF_KEY = "wireless_debugging_off"
WIRELESS_OFF_TITLE = "Turn off wireless debugging"
ADB_TCP_MODE_KEY = "adb_tcp_mode"
ADB_TCP_MODE_TITLE = "Keep ADB on TCP until reboot"
# The port the switch puts adbd on with the app's default port choice, which the suite keeps.
# Counterpart: PorterSettings.ADB_TCP_MODE_DEFAULT_PORT.
ADB_TCP_MODE_PORT = "5555"
# The titles of what the switch asks before it turns on, and before it closes a port left open.
ADB_TCP_MODE_ASK = "Keep ADB on TCP?"
ADB_TCP_CLOSE_ASK = f"Close port {ADB_TCP_MODE_PORT} now?"
STARTER_RECORD = base.MANAGER + "/.manager.starter.StarterActivity"
# "ActivityRecord{2b0e4d2 u0 eu.darken.porter/.manager.starter.StarterActivity t15}" names the
# component after the user.
ACTIVITY_RECORD = re.compile(r"ActivityRecord\{\S+ u\d+ ([^\s/}]+/[^\s}]+)")
# The manager waits up to 10 s for the grant before it writes, and the write itself is immediate.
WIRELESS_OFF_TIMEOUT = 30
# The starter screen closes 3 s after it reports the start; this only absorbs a slow device.
STARTER_CLOSE_TIMEOUT = 30
# Long enough for adbd to have dropped what it served over wireless debugging, and for anything
# that went down with it to be gone.
WIRELESS_OFF_SETTLE = 15
# The background start runs when WorkManager gets to it, and only then turns wireless debugging on.
NETWORK_PROMPT_TIMEOUT = 120
# How long the reply field gets to show what was typed on two reads in a row. Text the keyboard
# dropped never shows.
REPLY_TIMEOUT = 30
# Deletions that empty a reply field however many late digits reached it after it was read.
REPLY_CLEAR_KEYS = 32
# The id the manager posts its boot start under, and what that notification says while the start
# waits for a network. Counterpart: PorterReceiverStarter.
BOOT_START_NOTIFICATION = 1447
AWAITING_WIFI = "Awaiting Wi-Fi connection before proceeding"
# A reboot straight after svc switched the networks off came back with Wi-Fi on; one a few seconds
# after the settings read off kept both off.
NETWORK_OFF_SETTLE = 5
# The start switching adbd to TCP runs after it found wireless debugging and connected to it.
TCP_SWITCH_TIMEOUT = 120
# Closing the port stops Porter's server first, and only then restarts adbd.
TCP_CLOSE_TIMEOUT = 60
# A start that got its network runs and replaces the waiting text with its own progress, so the text
# still there this much later is a start that is still queued.
AWAITING_WIFI_RECHECK = 5
# "NotificationRecord(0x0c5c7d3e: pkg=eu.darken.porter user=UserHandle{0} id=1447 tag=null ..."
# heads each record; the space before it keeps uid= from matching.
RECORD_ID = re.compile(r"\sid=(\d+)\b")
# The order run() declares, which --case narrows without ever reordering.
CASES = ("setup", "wireless-pairing", "wireless-off-home-start", "wireless-off-background-start",
         "tcp-mode-start", "app-adb-start", "automation-broadcasts", "force-stop-before-boot",
         "start-on-boot", "force-stop-after-boot", "start-on-boot-off", "boot-without-adb",
         "boot-start-superseded")
# Run only when named.
OPT_IN = ("wireless-pairing", "wireless-off-home-start", "wireless-off-background-start", "tcp-mode-start")
# Each of these inherits what the case before it established on the device. boot-without-adb does
# not name start-on-boot-off: it sets the toggle it needs rather than assuming a previous case
# left it either way. boot-start-superseded names nothing: it starts the server whose launch mode
# the boot start then follows.
REQUIRES = {
    # Each starts over the pairing that case leaves behind.
    "wireless-off-home-start": ("wireless-pairing",),
    "wireless-off-background-start": ("wireless-pairing",),
    "tcp-mode-start": ("wireless-pairing",),
    "automation-broadcasts": ("app-adb-start",),
    "force-stop-before-boot": ("app-adb-start",),
    "start-on-boot": ("app-adb-start",),
    "force-stop-after-boot": ("app-adb-start", "start-on-boot"),
    "start-on-boot-off": ("app-adb-start", "start-on-boot"),
    "boot-without-adb": ("app-adb-start", "start-on-boot"),
}


def resumed_components(activities):
    """The components dumpsys activity activities names on its resumed lines."""
    return {found.group(1) for line in activities.splitlines()
            if base.RESUMED_ACTIVITY.match(line) and (found := ACTIVITY_RECORD.search(line))}


def switched_on(prefs, key):
    """Whether a preferences file holds this boolean as true. Never written reads as off."""
    return f'name="{key}" value="true"' in prefs


def record_id(record):
    """The id a notification record was posted under, read from its header line only."""
    found = RECORD_ID.search(record.split("\n", 1)[0])
    return int(found.group(1)) if found else None


def awaiting_wifi(record):
    """Whether a boot start's notification record says it is waiting for Wi-Fi. No record does not."""
    return record is not None and AWAITING_WIFI in record


class Boot(base.Smoke):

    def setup(self):
        assert self.args.serial.startswith("emulator-"), "A disposable emulator serial is required"
        assert self.shell("getprop", "ro.kernel.qemu") == "1", "Refusing a physical device"
        assert self.shell("id", "-u") == "2000", "ADB must run as shell, not root"
        # setprop on a persist. property is refused for the shell, and the reboot case has no
        # other way to leave a TCP port behind for the app to find.
        assert self.root_available(), "this image's su does not give the ADB shell root"
        installed = set(self.shell("pm", "list", "packages").splitlines())
        assert not installed.intersection("package:" + p for p in (base.MANAGER, base.NATIVE)), "Use a fresh emulator"
        for apk in (self.args.manager, self.args.native):
            self.adb("install", str(apk.resolve()))
        self.shell("sh", "-c", f"printf %s {shlex.quote(base.PAYLOAD)} > /data/local/tmp/porter-probe.txt; "
                               "chmod 600 /data/local/tmp/porter-probe.txt")
        # What a user grants through the system UI, which this suite is not about: the wireless
        # start needs secure settings, and the notifications carry what start-on-boot reports.
        self.shell("pm", "grant", base.MANAGER, "android.permission.WRITE_SECURE_SETTINGS")
        self.shell("pm", "grant", base.MANAGER, "android.permission.POST_NOTIFICATIONS", check=False)
        self.shell("dumpsys", "deviceidle", "whitelist", "+" + base.MANAGER)
        self.open_home()
        assert not self.pid("porter_server"), "a server was already running before the app started one"

    def offer_tcp_adb(self):
        """Puts adbd on TCP, which is what a user enabling wireless debugging leaves behind."""
        self.adb("tcpip", TCP_PORT)
        self.adb("wait-for-device")
        # Unchecked: restarting adbd drops connections for a moment, and the failure that shows
        # up here is a closed transport rather than an answer. getprop can be asked again.
        self.until("adbd is listening on TCP",
                   lambda: self.shell("getprop", "service.adb.tcp.port", check=False) == TCP_PORT,
                   timeout=60)

    def reboot(self):
        # The budget every other wait after a reboot in this suite uses.
        super().reboot(timeout=BOOT_TIMEOUT)

    def manager_notifications(self):
        """The manager's own notification records, as dumpsys prints them."""
        dump = self.shell("sh", "-c", "dumpsys notification --noredact")
        records, keeping = [], False
        for line in dump.splitlines():
            if "NotificationRecord(" in line:
                # The trailing space matters: probe packages start with the manager's own name.
                keeping = f"pkg={base.MANAGER} " in f"{line} "
                if keeping:
                    records.append([line])
            elif keeping and records:
                records[-1].append(line)
        return ["\n".join(record) for record in records]

    def manager_notification(self, notification_id):
        """The manager's record posted under this id, or None."""
        return next((record for record in self.manager_notifications()
                     if record_id(record) == notification_id), None)

    def manager_jobs(self, check=False):
        """The JobScheduler jobs the manager has registered, which is where WorkManager keeps work
        that has not finished. Unchecked, a dump that failed lists nothing; check=True raises
        instead, for a caller that must not take that for an absence."""
        dump = self.shell("dumpsys", "jobscheduler", base.MANAGER, check=check)
        # Android 16 prints "JOB <namespace>:u0a216/2: ... @<namespace>@eu.darken.porter/...",
        # where older releases print "JOB #u0a216/2: ... eu.darken.porter/...".
        return [line.strip() for line in dump.splitlines()
                if re.match(r"\s*JOB\s", line) and re.search(rf"[ @]{re.escape(base.MANAGER)}/", line)]

    def networks_off(self):
        """Whether the settings the system boots from have Wi-Fi and mobile data both off. A read
        that failed is not an off."""
        return all(self.shell("settings", "get", "global", key, check=False) == "0"
                   for key in ("wifi_on", "mobile_data"))

    def tap_notification_action(self, title, action, screenshot=None):
        """Taps this action of the notification with this title, expanding that notification in the
        shade where it is collapsed. Every look stays inside its own expandableNotificationRow and
        taps what that same look found, so another notification's Expand or button of the same
        name is never the one tapped. A screen that did not change, or only moved, is looked at and
        tapped again, as base tap() does."""
        self.shell("cmd", "statusbar", "expand-notifications")

        def center(node):
            left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
            return (left + right) // 2, (top + bottom) // 2

        def own_action():
            root = self.ui()
            rows = [row for row in root.iter("node") if row.get("resource-id") == f"{SYSTEMUI}:id/expandableNotificationRow"
                    and any(node.get("text") == title for node in row.iter("node"))]
            if not rows:
                return None
            # The innermost, where a group nests one row inside another.
            row = rows[-1]
            button = next((node for node in row.iter("node") if node.get("text") == action
                           and node.get("enabled") == "true"), None)
            if button is not None:
                return ET.tostring(root), center(button)
            expand = next((node for node in row.iter("node") if node.get("content-desc") == "Expand"), None)
            if expand is not None:
                self.shell("input", "tap", *center(expand))
            return None

        description = f"the notification '{title}' shows '{action}'"
        for attempt in range(base.TAP_ATTEMPTS):
            found = self.until(description, own_action) if attempt == 0 else own_action()
            # Gone between an unanswered tap and this look: it was acted on after all.
            if found is None:
                return
            before, (x, y) = found
            if screenshot and attempt == 0:
                self.screenshot(screenshot)
            self.shell("input", "tap", x, y)
            reason = self.unanswered(before)
            if reason is None:
                return
            evidence = self.unanswered_tap_evidence(f"'{action}' in '{title}'", x, y, reason, before)
            print(f"NOTE the screen did not answer a tap on '{action}' in '{title}' ({reason}); see {evidence}",
                  flush=True)
        raise AssertionError(f"Tapped '{action}' in '{title}' {base.TAP_ATTEMPTS} times and the screen never "
                             f"answered; see {evidence}")

    def type_into_reply(self, text):
        """Types into the open notification's reply field and returns once the field holds exactly
        [text] on two reads in a row. Typing that arrives while the keyboard is still restarting its
        input on the field is dropped, whole or in part, and logged only as "commitText on inactive
        InputConnection", so what the field holds is read back, and a field holding anything else is
        emptied and typed into again."""
        def field():
            """What the focused reply field holds, in a tuple so that an empty field still counts
            as found; an empty field reports its hint as its text."""
            node = next((n for n in self.ui().iter("node")
                         if n.get("resource-id") == f"{SYSTEMUI}:id/remote_input_text"
                         and n.get("focused") == "true"), None)
            if node is None:
                return None
            return ("" if node.get("text") == node.get("hint") else node.get("text", ""),)

        def settles_on(wanted):
            reads = []

            def look():
                reads.append(field())
                return reads[-2:] == [(wanted,)] * 2
            try:
                self.until(f"the reply field holding {wanted!r}", look, timeout=REPLY_TIMEOUT)
                return True
            except AssertionError:
                return False

        held = None
        for attempt in range(base.TAP_ATTEMPTS):
            (held,) = self.until("the focused reply field", field)
            if held:
                self.shell("input", "keyevent", "KEYCODE_MOVE_END", *["KEYCODE_DEL"] * REPLY_CLEAR_KEYS)
                if not settles_on(""):
                    held = (field() or (None,))[0]
                    print(f"NOTE the reply field held {held!r} after clearing it", flush=True)
                    continue
            self.shell("input", "text", text)
            if settles_on(text):
                return
            held = (field() or (None,))[0]
            print(f"NOTE the reply field held {held!r} after typing {text!r}", flush=True)
        raise AssertionError(f"Could not get {text!r} into the reply field in {base.TAP_ATTEMPTS} attempts; "
                             f"it held {held!r}")

    def started_by_manager(self):
        """Evidence that the manager's own ADB client made the connection, read from its debug
        logging. A release build has none, which leaves the server appearing after the tap as the
        only sign."""
        if self.release_build():
            return
        self.until("the manager's own ADB client did the starting",
                   lambda: "AdbClient" in self.adb("logcat", "-d", "--pid=" + self.pid(base.MANAGER),
                                                  "-s", "AdbClient:D", "*:S"))

    def no_server(self):
        """Absence, established by a reply rather than by a query that failed to produce one."""
        listing = self.shell("sh", "-c", "pidof porter_server || echo " + NO_PROCESS)
        assert listing in (NO_PROCESS, "") or listing.isdigit(), listing
        return listing == NO_PROCESS

    def holds_secure_settings(self):
        return f"{SECURE_SETTINGS}: granted=true" in self.shell("dumpsys", "package", base.MANAGER)

    def revoke_secure_settings(self):
        """Takes back setup's grant, so the server's attach is the only thing that can restore it.
        A pm that refuses raises with its reason; one that answers and changes nothing fails here."""
        # First, so that a dump this check cannot read is not taken for a revocation.
        assert self.holds_secure_settings(), f"the manager does not hold {SECURE_SETTINGS} to revoke"
        reply = self.shell("pm", "revoke", base.MANAGER, SECURE_SETTINGS)
        assert not self.holds_secure_settings(), f"pm revoke left {SECURE_SETTINGS} granted: {reply!r}"

    def wireless_debugging_on(self):
        return self.shell("settings", "get", "global", "adb_wifi_enabled") == "1"

    def switch_saved(self, key, enable):
        # Read, never written: the same file holds the manager's paired ADB key.
        prefs = self.shell("su", "0", "cat", f"{SETTINGS_DIR}/settings.xml")
        return switched_on(prefs, key) == enable

    def wireless_debugging_off_is(self, enable):
        return self.switch_saved(WIRELESS_OFF_KEY, enable)

    def set_wireless_debugging_off(self, enable):
        """Leaves the manager's switch in the asked-for state through its own screen, whatever it
        was before."""
        self.open_home()
        self.tap("Settings", desc="Settings")
        self.tap("Startup")
        if self.wireless_debugging_off_is(enable):
            return
        self.tap(WIRELESS_OFF_TITLE, scroll=True, screenshot="wireless-off-" + ("on" if enable else "off"))
        self.until(f"the app saved the switch {'on' if enable else 'off'}",
                   lambda: self.wireless_debugging_off_is(enable), timeout=60)

    def open_startup_settings(self):
        self.open_home()
        self.tap("Settings", desc="Settings")
        self.tap("Startup")

    def enable_adb_tcp_mode(self):
        """Turns the TCP switch on through its screen, which asks first; only Enable saves it."""
        self.open_startup_settings()
        assert self.switch_saved(ADB_TCP_MODE_KEY, False), "the TCP switch was already on"
        self.tap(ADB_TCP_MODE_TITLE, scroll=True)
        self.until("the dialog asking to keep ADB on TCP", lambda: self.locate(ADB_TCP_MODE_ASK))
        self.tap("Enable", screenshot="tcp-mode-enable")
        self.until("the app saved the TCP switch on", lambda: self.switch_saved(ADB_TCP_MODE_KEY, True),
                   timeout=60)

    def adb_tcp_mode_off(self):
        """Leaves the TCP switch off through its screen. For a port already closed: with one open,
        turning the switch off also asks whether to close it."""
        self.open_startup_settings()
        if self.switch_saved(ADB_TCP_MODE_KEY, False):
            return
        self.tap(ADB_TCP_MODE_TITLE, scroll=True, screenshot="tcp-mode-off")
        self.until("the app saved the TCP switch off", lambda: self.switch_saved(ADB_TCP_MODE_KEY, False),
                   timeout=60)

    def adb_tcp_port(self):
        """service.adb.tcp.port, or None for a read that got no reply. Unchecked, so a read made
        while adbd restarts is one that answered nothing rather than a failure."""
        reply = self.shell("sh", "-c", "echo port=$(getprop service.adb.tcp.port)", check=False)
        return reply[len("port="):] if reply.startswith("port=") else None

    def adbd_restarted(self, before, description, port_open, timeout):
        """Waits for an adbd other than [before] to report the TCP port open or closed, then for the
        host to have the device back, and returns the new adbd's pid. Every read until then is
        unchecked: a checked call in flight when adbd restarts fails with "closed" instead of
        answering. The new pid read through the host is what says the restart is over, not the
        port on its own."""
        def answered():
            port = self.adb_tcp_port()
            adbd = self.pid("adbd")
            reached = port == ADB_TCP_MODE_PORT if port_open else port in ("", "0")
            return adbd if reached and adbd and adbd != before else None
        adbd = self.until(description, answered, timeout=timeout)
        self.adb("wait-for-device")
        return adbd

    def start_on_boot_is(self, enable):
        listing = self.shell("sh", "-c", f"dumpsys package {base.MANAGER} | grep -A4 enabledComponents")
        return ("BootCompleteReceiver" in listing) == enable

    def toggle_start_on_boot(self, enable):
        """Leaves the setting in the asked-for state, whatever it was before."""
        self.open_home()
        self.tap("Settings", desc="Settings")
        self.tap("Startup")
        if self.start_on_boot_is(enable):
            return
        self.tap("Start on boot", screenshot="start-on-boot-" + ("on" if enable else "off"))
        # Below API 33 the switch opens a warning about wireless debugging first, and the
        # write only happens when it is confirmed. Both outcomes are watched for at once: the
        # dialog takes a moment to appear, so a single look would miss it and then wait out
        # the state check against a switch that is still asking.
        outcome = self.until(
            "the switch either asked or applied",
            lambda: ("asked" if self.locate("OK") else
                     "applied" if self.start_on_boot_is(enable) else None))
        if outcome == "asked":
            self.tap("OK")
        self.until(f"start on boot is {'on' if enable else 'off'}", lambda: self.start_on_boot_is(enable))
        # The component list changes before the write that makes it survive a restart has
        # finished. The preference is written after that call returns, so it is what says the
        # app is done rather than merely under way.
        wanted = f'name="start_on_boot" value="{str(enable).lower()}"'
        self.until("the app finished saving the setting",
                   lambda: wanted in self.shell(
                       "su", "0", "cat", f"/data/user_de/0/{base.MANAGER}/shared_prefs/settings.xml",
                       check=False),
                   timeout=60)

    def turn_on_wireless_debugging(self):
        """From Settings' Developer options or its Wireless debugging page, whichever is in front."""
        # The button lands on the Wireless debugging page itself where Settings allows it.
        landed = self.until("Settings opened", lambda: (
            "page" if self.locate("Use wireless debugging", SETTINGS) else
            "list" if self.locate("Wireless debugging", SETTINGS, scroll=True) else None))
        if landed == "list":
            self.tap("Wireless debugging", SETTINGS, scroll=True)
        if not self.wireless_debugging_on():
            self.tap("Use wireless debugging", SETTINGS)
            # Allowed this once only, so the network is not remembered past this case.
            self.tap("Allow", SYSTEMUI)
        self.until("wireless debugging is on", self.wireless_debugging_on)

    def write_automation_token(self):
        """Puts the token the automation broadcasts are checked against where the manager reads it."""
        # Only the token lives in these preferences. Written while the manager is stopped, so no
        # process holds a copy to write back over it; a running server outlives that stop.
        self.shell("am", "force-stop", base.MANAGER)
        write = (f"mkdir -p {SETTINGS_DIR} && printf %s {shlex.quote(AUTOMATION_SECRETS)}"
                 f" > {SETTINGS_DIR}/secrets.xml")
        if self.release_build():
            # run-as refuses a release build. Root writes as itself, so what it wrote is handed
            # the owner and label of the package's own directory.
            package = SETTINGS_DIR.rsplit("/", 1)[0]
            self.shell("su", "0", "sh", "-c",
                       f"{write} && chown $(stat -c %u:%g {package}) {SETTINGS_DIR} {SETTINGS_DIR}/secrets.xml"
                       f" && chcon $(stat -c %C {package}) {SETTINGS_DIR} {SETTINGS_DIR}/secrets.xml")
        else:
            self.shell("run-as", base.MANAGER, "sh", "-c", write)

    def automation_broadcast(self, action, auth):
        self.shell("am", "broadcast", "-a", f"{base.MANAGER}.{action}", "-p", base.MANAGER,
                   "--es", "auth", auth)

    def resumed(self):
        return resumed_components(self.shell("dumpsys", "activity", "activities", check=False))

    def served_after_wireless_off(self, server):
        """The server a start over wireless debugging left running, still the same process and still
        serving a client after wireless debugging went off under it."""
        time.sleep(WIRELESS_OFF_SETTLE)
        assert self.pid("porter_server") == server, "the server did not outlive wireless debugging going off"
        self.launch_probe(base.NATIVE)
        # The first client authorization of the run asks; any later one is already decided.
        self.allow_if_requested()
        self.authorized(base.NATIVE)
        assert self.pid("porter_server") == server, "the server was replaced while serving the probe"
        return {"server_pid": server}

    def restore(self, *aspects):
        if "adb-tcp-mode" in aspects:
            # A case that failed inside a restart leaves the host waiting for the device.
            self.adb("wait-for-device")
            self.shell("svc", "wifi", "enable")
            self.shell("svc", "data", "enable")
            if self.shell("getprop", "service.adb.tcp.port") not in ("", "0"):
                adbd = self.pid("adbd")
                # Unchecked: adbd restarts on it, and its reply may break off.
                self.adb("usb", check=False)
                self.adbd_restarted(adbd, "adbd is back on USB", port_open=False, timeout=TCP_CLOSE_TIMEOUT)
            # After the port closed, so that turning the switch off asks nothing. Ahead of the
            # wireless-debugging aspect, whose force-stop ends with the manager stopped.
            self.shell("cmd", "statusbar", "collapse")
            self.adb_tcp_mode_off()
        if "wireless-debugging-off" in aspects:
            # Ahead of the wireless-debugging aspect, whose force-stop ends with the manager stopped.
            self.shell("pm", "grant", base.MANAGER, SECURE_SETTINGS)
            self.shell("cmd", "statusbar", "collapse")
            self.set_wireless_debugging_off(False)
        if "wireless-debugging" in aspects:
            self.kill_server(check=False)
            self.until("no server is left", self.no_server)
            self.shell("settings", "put", "global", "adb_wifi_enabled", "0")
            self.shell("cmd", "statusbar", "collapse")
            # A network always allowed would let the manager's start worker turn wireless
            # debugging back on by itself, a way in for boot-without-adb.
            assert b"wifiAP" not in self.adb("exec-out", "su", "0", "cat", ADB_KEYSTORE, binary=True), \
                "a network stayed allowed for wireless debugging"
            # A fresh manager process, so the next case's look at the manager's own log sees
            # only what that case caused.
            self.shell("am", "force-stop", base.MANAGER)
        if "offline-boot" in aspects:
            self.shell("svc", "wifi", "enable")
            self.shell("svc", "data", "enable")
            self.toggle_start_on_boot(False)
            # Last, so that a start the networks coming back let through is killed with the rest.
            self.kill_server(check=False)
            self.until("no server is left", self.no_server)
        rest = tuple(aspect for aspect in aspects
                     if aspect not in ("adb-tcp-mode", "wireless-debugging", "wireless-debugging-off", "offline-boot"))
        if rest:
            super().restore(*rest)

    def run(self):
        self.case("setup", self.setup)

        def wireless_pairing():
            """Pairing through Porter's notification with the code the device shows, then starting
            over the paired connection: the way in for someone without a computer."""
            def notified(title):
                # Polled for many seconds, so one dump that fails is a look that answered nothing.
                try:
                    return any(title in record for record in self.manager_notifications())
                except RuntimeError as e:
                    print(f"NOTE {e}", flush=True)
                    return False

            self.shell("pm", "grant", base.MANAGER, "android.permission.NEARBY_WIFI_DEVICES", check=False)
            self.open_home()
            self.tap("Pairing", scroll=True, screenshot="home-pairing")
            self.until("Porter searches for the pairing service", lambda: notified("Searching for pairing service"))

            # What a user does once by tapping the build number, and the steps the tutorial names:
            # its own button into Developer options, then Wireless debugging and its pairing code.
            self.shell("settings", "put", "global", "development_settings_enabled", "1")
            self.tap("Developer options", scroll=True)
            self.turn_on_wireless_debugging()
            self.tap("Pair device with pairing code", SETTINGS, scroll=True, screenshot="pairing-code")
            code = self.until("the pairing code", lambda: next(
                (n.get("text") for n in self.ui().iter("node")
                 if n.get("package") == SETTINGS and re.fullmatch(r"\d{6}", n.get("text", ""))), None))

            # The dialog stays up while the code goes in through the notification, as it must.
            self.until("Porter found the pairing service", lambda: notified("Pairing service found"), timeout=60)
            self.tap_notification_action("Pairing service found", "Enter pairing code", screenshot="pairing-notification")
            self.type_into_reply(code)
            self.shell("input", "keyevent", "KEYCODE_ENTER")
            self.until("Porter reports the pairing", lambda: notified("Pairing successful"), timeout=60)

            # The success notification's own Start, over the connection just paired.
            self.tap_notification_action("Pairing successful", "Start", screenshot="pairing-start")
            pid = self.until("a server started over wireless debugging", lambda: self.pid("porter_server"),
                             timeout=120)
            self.started_by_manager()
            self.until("the server sent its binders", lambda: "sent binders" in self.server_log(pid))
            return {"server_pid": pid, "code": code}
        self.case("wireless-pairing", wireless_pairing, restore=("wireless-debugging",))

        def wireless_debugging_turned_off():
            self.until("the manager turned wireless debugging off",
                       lambda: self.shell("settings", "get", "global", "adb_wifi_enabled") == "0",
                       timeout=WIRELESS_OFF_TIMEOUT)

        def wireless_off_home_start():
            """Home's Start over wireless debugging with the turn-off switch on, by a manager that
            does not yet hold WRITE_SECURE_SETTINGS, as on its first start ever."""
            self.revoke_secure_settings()
            self.set_wireless_debugging_off(True)
            # The manager cannot turn it on itself without the permission, so the user does. A new,
            # cleared task, so Settings opens on Developer options rather than where it was left.
            self.shell("am", "start", "-W", "-f", "0x10008000",
                       "-a", "android.settings.APPLICATION_DEVELOPMENT_SETTINGS")
            self.turn_on_wireless_debugging()

            self.open_home()
            # The wireless-debugging card's own Start button. Asserting the card first means a
            # layout change fails here rather than silently tapping a different Start.
            assert self.locate("Start via Wireless debugging"), "the wireless start card is gone"
            self.tap("Start", screenshot="wireless-off-home-start")
            self.until("the starter screen opened", lambda: STARTER_RECORD in self.resumed(), timeout=60)
            manager = self.pid(base.MANAGER)
            pid = self.until("a server started over wireless debugging", lambda: self.pid("porter_server"),
                             timeout=120)
            self.started_by_manager()
            self.until("the server sent its binders", lambda: "sent binders" in self.server_log(pid))
            # Before anything opens Home: Home put in front by this side would hide a starter
            # screen that never closed.
            self.until("the starter screen closed by itself", lambda: (
                (resumed := self.resumed()) and base.HOME_RECORD in resumed and STARTER_RECORD not in resumed),
                timeout=STARTER_CLOSE_TIMEOUT)
            # A manager that crashed and came back would also put Home in front.
            assert self.pid(base.MANAGER) == manager, "the manager process was replaced while starting"

            wireless_debugging_turned_off()
            assert self.holds_secure_settings(), "the server's attach did not grant WRITE_SECURE_SETTINGS"
            return {**self.served_after_wireless_off(pid), "manager_pid": manager}
        self.case("wireless-off-home-start", wireless_off_home_start,
                  restore=("wireless-debugging-off", "wireless-debugging"))

        def wireless_off_background_start():
            """The automation START with the turn-off switch on: the worker turns wireless debugging
            on, starts over it, and turns it off again."""
            # Without it the receiver posts a permission error instead of queueing the start.
            assert self.holds_secure_settings(), f"the manager does not hold {SECURE_SETTINGS}"
            self.set_wireless_debugging_off(True)
            self.write_automation_token()
            # A force-stopped package receives no broadcast that names only its package.
            self.open_home()
            assert self.no_server(), "a server was already running before START"

            self.automation_broadcast("START", AUTOMATION_TOKEN)
            # Allowed this once only, so the network is not remembered past this case.
            self.until("the network prompt for wireless debugging",
                       lambda: self.locate("Allow", SYSTEMUI), timeout=NETWORK_PROMPT_TIMEOUT)
            self.tap("Allow", SYSTEMUI, screenshot="wireless-off-network-prompt")
            pid = self.until("START started a server", lambda: self.pid("porter_server"), timeout=120)
            self.until("the server sent its binders", lambda: "sent binders" in self.server_log(pid))
            wireless_debugging_turned_off()
            # START went through WorkManager, which runs unfinished work again later.
            self.until("the start work finished", lambda: not self.manager_jobs(), timeout=60)
            return self.served_after_wireless_off(pid)
        self.case("wireless-off-background-start", wireless_off_background_start,
                  restore=("wireless-debugging-off", "wireless-debugging"))

        def tcp_mode_start():
            """Keep ADB on TCP: a background start over wireless debugging that switches adbd to TCP
            first, a later start with no network at all, and closing the port from the switch."""
            assert self.shell("getprop", "service.adb.tcp.port") in ("", "0"), "ADB was already on TCP"
            assert self.no_server(), "a server was already running"
            # Without it the receiver posts a permission error instead of queueing the start.
            assert self.holds_secure_settings(), f"the manager does not hold {SECURE_SETTINGS}"
            self.set_wireless_debugging_off(True)
            self.enable_adb_tcp_mode()
            self.write_automation_token()
            # A force-stopped package receives no broadcast that names only its package.
            self.open_home()
            adbd = self.pid("adbd")
            assert adbd, "no adbd to watch restart"

            self.automation_broadcast("START", AUTOMATION_TOKEN)
            # Allowed this once only, so the network is not remembered past this case.
            self.until("the network prompt for wireless debugging",
                       lambda: self.locate("Allow", SYSTEMUI), timeout=NETWORK_PROMPT_TIMEOUT)
            self.tap("Allow", SYSTEMUI, screenshot="tcp-mode-network-prompt")
            switched = self.adbd_restarted(adbd, f"the start switched adbd to TCP port {ADB_TCP_MODE_PORT}",
                                           port_open=True, timeout=TCP_SWITCH_TIMEOUT)
            server = self.until("START started a server over TCP", lambda: self.pid("porter_server"), timeout=120)
            self.until("the server sent its binders", lambda: "sent binders" in self.server_log(server))
            wireless_debugging_turned_off()
            # START went through WorkManager, which runs unfinished work again later.
            self.until("the start work finished", lambda: not self.manager_jobs(), timeout=60)
            self.served_after_wireless_off(server)

            # The port is what the next start reads, so it needs no network to find adbd.
            self.kill_server()
            self.until("the server is gone", self.no_server)
            self.shell("svc", "wifi", "disable")
            self.shell("svc", "data", "disable")
            self.until("Wi-Fi and mobile data are off", self.networks_off)
            time.sleep(NETWORK_OFF_SETTLE)
            self.automation_broadcast("START", AUTOMATION_TOKEN)
            offline = self.until("START started a server without a network", lambda: self.pid("porter_server"),
                                 timeout=120)
            assert offline != server, "the killed server is still listed"
            self.until("the server sent its binders", lambda: "sent binders" in self.server_log(offline))
            assert self.networks_off(), ("Wi-Fi or mobile data came back on while the start ran; a fixture "
                                         "failure, not a Porter defect")
            self.until("the start work finished", lambda: not self.manager_jobs(), timeout=60)

            # Turning the switch off with the port open offers to close it.
            self.open_startup_settings()
            self.tap(ADB_TCP_MODE_TITLE, scroll=True)
            self.until("the dialog offering to close the port", lambda: self.locate(ADB_TCP_CLOSE_ASK))
            self.tap("Close now", screenshot="tcp-mode-close")
            closed = self.adbd_restarted(switched, "closing the port switched adbd back to USB",
                                         port_open=False, timeout=TCP_CLOSE_TIMEOUT)
            assert self.switch_saved(ADB_TCP_MODE_KEY, False), "turning the TCP switch off did not save it"
            assert self.no_server(), "a server outlived closing the port"
            return {"server_pid": server, "offline_server_pid": offline, "adbd_pids": [adbd, switched, closed]}
        self.case("tcp-mode-start", tcp_mode_start,
                  restore=("adb-tcp-mode", "wireless-debugging-off", "wireless-debugging"))

        def app_adb_start():
            """The manager's own wireless start, over loopback, with its own ADB key."""
            self.offer_tcp_adb()
            self.open_home()
            # The wireless-debugging card's own Start button. Asserting the card first means a
            # layout change fails here rather than silently tapping a different Start.
            assert self.locate("Start via Wireless debugging"), "the wireless start card is gone"
            self.tap("Start", screenshot="app-adb-start")
            pid = self.until("a server the app started", lambda: self.pid("porter_server"), timeout=120)
            self.started_by_manager()
            self.until("the server sent its binders", lambda: "sent binders" in self.server_log(pid))
            self.open_home()
            assert self.locate("Running via ADB", prefix=True), "the manager does not report an ADB start"

            self.launch_probe(base.NATIVE)
            self.tap("Allow all the time", base.MANAGER)
            self.authorized(base.NATIVE)
            return {"server_pid": pid}
        self.case("app-adb-start", app_adb_start)

        def automation_broadcasts():
            """The START and STOP intents the automation sheet tells users to send, token and all."""
            self.write_automation_token()
            # A force-stopped package receives no broadcast that names only its package, and a
            # device whose automation fires has the manager in its ordinary state.
            self.open_home()
            server = self.pid("porter_server")
            assert server, "app-adb-start left no server running"
            # A STOP that reaches a manager still waiting for its binder is dropped, not deferred.
            self.until("the relaunched manager is connected",
                       lambda: self.locate("Running via ADB", prefix=True))

            self.automation_broadcast("STOP", "not-the-token")
            # The refusal shows itself, which is what makes the server still running mean something.
            self.until("the wrong token is reported", lambda: any(
                "Invalid auth token" in record for record in self.manager_notifications()))
            assert self.pid("porter_server") == server, "a STOP with the wrong token stopped the server"

            self.automation_broadcast("STOP", AUTOMATION_TOKEN)
            self.until("STOP stopped the server", self.no_server)

            self.automation_broadcast("START", AUTOMATION_TOKEN)
            started = self.until("START started a server", lambda: self.pid("porter_server"), timeout=120)
            self.until("the new server sent its binders", lambda: "sent binders" in self.server_log(started))
            # START went through WorkManager, which runs unfinished work again after a reboot. Left
            # pending, it could start the server the next case's boot is meant to start by itself.
            self.until("the start work finished", lambda: not self.manager_jobs(), timeout=60)
            return {"stopped": server, "started": started}
        self.case("automation-broadcasts", automation_broadcasts)

        def relaunch_keeps_server():
            """Force-stops the manager and opens it again. From Android 15 the relaunch delivers
            BOOT_COMPLETED, to a process that has not yet been handed the running server's binder."""
            sdk = int(self.shell("getprop", "ro.build.version.sdk"))
            if sdk < UNSTOP_BOOT_SDK:
                print(f"NOTE Android API {sdk} sends no BOOT_COMPLETED on leaving the stopped state", flush=True)
                return {"sdk": sdk}
            server = self.pid("porter_server")
            assert server, "no server running to keep"
            # Unfinished start work comes back when the manager next starts after a force-stop.
            self.until("the manager's start work finished", lambda: not self.manager_jobs(), timeout=60)
            self.launch_probe(base.NATIVE, daemon=True)
            self.authorized(base.NATIVE)
            daemons = self.until("the probe's daemon service", lambda: self.service_pids(base.NATIVE))

            self.shell("am", "force-stop", base.MANAGER)
            self.clear_logcat()
            self.open_home()
            # The manager's own word that the delivery arrived and was turned down: a server that
            # merely survived could also have won a race against a start that was attempted.
            self.until("the manager turned down the repeated BOOT_COMPLETED",
                       lambda: BOOT_IGNORED in self.adb("logcat", "-d", "-s", "PorterManager:I", "*:S"))
            # A start that did go ahead replaces the server within a second.
            time.sleep(10)
            assert self.pid("porter_server") == server, "the relaunch replaced the running server"
            # A release build logs nothing at debug level, so there the absence would prove nothing.
            if not self.release_build():
                assert WORKER_STARTED not in self.adb("logcat", "-d", "-s", "WM-WorkerWrapper:D", "*:S"), \
                    "the relaunch ran the start worker"
            assert self.service_pids(base.NATIVE) == daemons, "the daemon service did not survive"
            return {"sdk": sdk, "server_pid": server}

        def force_stop_before_boot():
            """Start on boot turned on while a server runs, then a force-stop and a relaunch in that
            same boot. No boot broadcast has been handled yet, so the server the manager saw is
            what marks the boot as needing no start."""
            self.toggle_start_on_boot(True)
            result = relaunch_keeps_server()
            # Off again, so start-on-boot turns it on itself and the reboot there follows the write.
            self.toggle_start_on_boot(False)
            return result
        self.case("force-stop-before-boot", force_stop_before_boot)

        def start_on_boot():
            """Nothing on the host starts anything: the device has to do it by itself."""
            self.toggle_start_on_boot(True)
            # service.adb.tcp.port does not survive a reboot. This is the persistent form, which
            # models a device whose TCP adb is still there afterwards; finding a port over mDNS
            # instead is a different path and not what this case is about.
            self.shell("su", "0", "setprop", "persist.adb.tcp.port", TCP_PORT)
            before = self.pid("porter_server")

            # Straight into the reboot, deliberately. The setting has to be on disk by the time
            # the switch reports it is on; a case that idled here first would pass against an
            # implementation that only gets round to writing it eventually.
            self.reboot()
            pid = self.until("a server the device brought back on its own",
                             lambda: self.pid("porter_server"), timeout=BOOT_TIMEOUT)
            assert pid != before
            self.until("the server sent its binders", lambda: "sent binders" in self.server_log(pid))
            # The saved decision outlives the reboot too, so the client is not asked a second time.
            self.launch_probe(base.NATIVE)
            self.authorized(base.NATIVE)
            return {"server_pid": pid}
        self.case("start-on-boot", start_on_boot)

        def force_stop_after_boot():
            """A force-stop and a relaunch in the boot start-on-boot already served."""
            return relaunch_keeps_server()
        self.case("force-stop-after-boot", force_stop_after_boot)

        def start_on_boot_off():
            """The same device with the same way in, and the setting the only difference."""
            self.toggle_start_on_boot(False)
            self.kill_server()
            self.until("the server is gone", self.no_server)

            self.reboot()
            assert self.shell("getprop", "persist.adb.tcp.port") == TCP_PORT, "the way in went away too"
            time.sleep(NO_START_SETTLE)
            assert self.no_server(), "a server started with start on boot turned off"
            return {}
        self.case("start-on-boot-off", start_on_boot_off)

        def boot_without_adb():
            """Start on boot back on, and no way in: the app cannot, and says so."""
            self.toggle_start_on_boot(True)
            # Emptied rather than deleted: persistent properties live together in one file, so
            # there is nothing per-property to remove, and getInt reads an empty value as absent.
            self.shell("su", "0", "setprop", "persist.adb.tcp.port", "")
            self.reboot()
            assert self.shell("getprop", "persist.adb.tcp.port", check=False) == ""
            assert self.shell("getprop", "service.adb.tcp.port", check=False) == ""
            # That the work ran, not merely that it was enqueued: the starter posts its first
            # notification when it queues the work, so the notification alone says nothing about
            # an attempt. What the worker then reports is deliberately not asserted. With no port
            # to find it can settle on a retry within seconds or sit in "Starting Porter…"
            # indefinitely, depending on whether discovery times out or the authorization wait
            # takes over, and a case that picked one of those would pass on the environment rather
            # than on Porter.
            self.until("the manager's start worker ran",
                       lambda: WORKER_STARTED in self.adb("logcat", "-d", "-s", "WM-WorkerWrapper:D", "*:S"),
                       timeout=BOOT_TIMEOUT)
            assert self.manager_notifications(), "the user was told nothing while it tried"
            time.sleep(NO_START_SETTLE)
            assert self.no_server(), "a server started with no ADB port to start it through"
            self.screenshot("boot-without-adb")
            return {}
        self.case("boot-without-adb", boot_without_adb, debuggable=True)

        def boot_start_superseded():
            """A boot start left waiting for Wi-Fi, then a server the user started another way: that
            server is what the wait was for, so the waiting notification and its work have to go."""
            # The host's own start is what makes ADB the last launch mode, whichever way an earlier
            # case last started the server.
            self.open_home()
            self.start_service()
            # Recorded a moment after the server's binder reaches the manager; a server killed
            # before then leaves the previous mode in place.
            self.until("the manager recorded an ADB start",
                       lambda: 'name="mode" value="1"' in self.shell(
                           "su", "0", "cat", f"{SETTINGS_DIR}/settings.xml", check=False),
                       timeout=60)
            self.kill_server()
            self.until("the server is gone", self.no_server)

            self.toggle_start_on_boot(True)
            # No port and no network, so the boot start is queued behind an unmetered network that
            # never comes.
            self.shell("su", "0", "setprop", "persist.adb.tcp.port", "")
            self.shell("svc", "wifi", "disable")
            self.shell("svc", "data", "disable")
            self.until("Wi-Fi and mobile data are off", self.networks_off)
            time.sleep(NETWORK_OFF_SETTLE)
            self.reboot()
            assert self.shell("getprop", "persist.adb.tcp.port", check=False) == ""
            assert self.shell("getprop", "service.adb.tcp.port", check=False) == ""
            assert self.networks_off(), ("the device did not keep Wi-Fi and mobile data off across the "
                                         "reboot; a fixture failure, not a Porter defect")

            def waiting_for_wifi():
                # Polled across the boot, so one dump that fails is a look that answered nothing.
                try:
                    return (awaiting_wifi(self.manager_notification(BOOT_START_NOTIFICATION))
                            and bool(self.manager_jobs(check=True)))
                except RuntimeError as e:
                    print(f"NOTE {e}", flush=True)
                    return False
            self.until("the boot start is waiting for Wi-Fi", waiting_for_wifi, timeout=BOOT_TIMEOUT)
            # The notification and the job also exist for the moment a start that found a network
            # takes to begin running.
            time.sleep(AWAITING_WIFI_RECHECK)
            assert awaiting_wifi(self.manager_notification(BOOT_START_NOTIFICATION)), (
                "the boot start ran instead of waiting: the device found a network after all, a fixture "
                "failure, not a Porter defect")
            assert self.no_server(), "a server started with no network to start it through"

            # From the host as root, the way the issue's reporter started it.
            self.start_service(root=True)
            server = self.pid("porter_server")
            assert server, "the root start left no server running"

            left = []

            def left_behind():
                """What remains of the boot start. A query that failed is not an absence."""
                left.clear()
                try:
                    if self.manager_notification(BOOT_START_NOTIFICATION) is not None:
                        left.append(f"the notification {BOOT_START_NOTIFICATION}")
                except RuntimeError as e:
                    left.append(f"a notification dump that failed ({e})")
                try:
                    left.extend(f"the job {job!r}" for job in self.manager_jobs(check=True))
                except RuntimeError as e:
                    left.append(f"a job dump that failed ({e})")
                return left
            try:
                self.until("the running server ended the boot start", lambda: not left_behind(), timeout=60)
            except AssertionError:
                raise AssertionError("the running server left the boot start behind: " + "; ".join(left)) from None
            assert self.pid("porter_server") == server, "the root-started server was replaced"
            return {"server_pid": server}
        self.case("boot-start-superseded", boot_start_superseded, restore=("offline-boot",))


def parse_args(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", required=True)
    for name in ("manager", "native"):
        parser.add_argument("--" + name, type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    base.add_release_argument(parser)
    parser.add_argument("--case", action="append", dest="cases", choices=CASES, metavar="NAME",
                        help="run only the named case, repeatable, in declared order; "
                             "omit to run all of: " + ", ".join(c for c in CASES if c not in OPT_IN)
                             + "; " + ", ".join(OPT_IN) + " only when named")
    args = parser.parse_args(argv)
    if args.cases and "setup" not in args.cases:
        parser.error("--case setup is required: every other case needs the installs and the "
                     "grants it performs")
    if args.cases:
        needed = set(args.cases)
        while True:
            grown = needed.union(*(REQUIRES.get(name, ()) for name in needed))
            if grown == needed:
                break
            needed = grown
        missing = [name for name in CASES if name in needed and name not in args.cases]
        if missing:
            parser.error("--case " + " --case ".join(missing) + " is required: the selected cases "
                         "assert against a device those build")
    else:
        args.cases = [name for name in CASES if name not in OPT_IN]
    return args


if __name__ == "__main__":
    smoke = Boot(parse_args())
    try:
        smoke.run()
    finally:
        smoke.reports()
