# TEMPORARY dependency report: prints the lines of Gradle --debug output whose level is not in the
# space-separated variable hide, and test events (category TestEventLogger) at any level, since
# Gradle logs those at DEBUG under --debug. A line without the timestamp and level prefix continues
# the line before it (a stack trace, a multi-line message) and is printed when that line was.
BEGIN {
  n = split(hide, levels, " ")
  for (i = 1; i <= n; i++) hidden["[" levels[i] "]"] = 1
  show = 1
}
$1 ~ /^[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]T[0-9]/ && $2 ~ /^\[[A-Z]+\]$/ {
  show = !($2 in hidden) || $3 == "[TestEventLogger]" || $3 == "[org.gradle.api.internal.tasks.testing.logging.TestEventLogger]"
}
show {
  print
  fflush()
}
