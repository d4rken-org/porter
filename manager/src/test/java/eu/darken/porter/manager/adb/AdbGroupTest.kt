package eu.darken.porter.manager.adb

import org.junit.Assert.assertEquals
import org.junit.Test

class AdbGroupTest {
    private fun parse(vararg lines: String) = parseAdbGroup(lines.joinToString("\n", postfix = "\n"))

    private fun known(shizuku: Boolean = false, vararg others: AdbProcess) = AdbGroup.Known(shizuku, others.toList())

    private val header = "porter-group:4198:555"
    private val adbd = "porter-group-proc:555:1:/apex/com.android.adbd/bin/adbd"
    private val end = "porter-group-end"

    /** Wraps [procs] in the header, adbd's own line and the end marker. */
    private fun group(vararg procs: String) = parse(header, *procs, adbd, end)

    @Test fun theCommandIsSentVerbatim() {
        // ¤ stands for $, so the text below reads as it reaches the shell.
        val shell = """a=¤(pidof adbd); echo "porter-group:¤¤:¤a"; for f in ¤(grep -l "/pid_¤a\¤" /proc/[0-9]*/cgroup 2>/dev/null); do p=¤{f#/proc/}; p=¤{p%/cgroup}; pp=; while read -r k v; do [ "¤k" = PPid: ] && pp=¤v; done 2>/dev/null </proc/¤p/status; n=¤(tr '\0' '\n' 2>/dev/null </proc/¤p/cmdline | head -n 1); echo "porter-group-proc:¤p:¤pp:¤n"; done; echo porter-group-end"""
        assertEquals("shell:" + shell.replace('¤', '$'), ADB_GROUP_CHECK_COMMAND)
    }

    @Test fun emulatorSample() = assertEquals(
        known(false, AdbProcess(3414, "sleep"), AdbProcess(3417, "sh"), AdbProcess(3419, "sleep")),
        parse(
            "porter-group:4198:555",
            "porter-group-proc:3414:1:sleep",
            "porter-group-proc:3417:1:sh",
            "porter-group-proc:3419:3417:sleep",
            "porter-group-proc:4198:555:/system/bin/sh",
            "porter-group-proc:4201::",
            "porter-group-proc:555:1:/apex/com.android.adbd/bin/adbd",
            "porter-group-end",
        ),
    )

    @Test fun carriageReturnsAndBlankLines() = assertEquals(
        known(false, AdbProcess(3414, "sleep")),
        parseAdbGroup("\r\n$header\r\n\r\nporter-group-proc:3414:1:sleep\r\n$adbd\r\n$end\r\n\r\n"),
    )

    @Test fun onlyAdbd() = assertEquals(known(), group())

    @Test fun shizukuIsFlaggedAndNotListed() = assertEquals(
        known(true, AdbProcess(3414, "sleep")),
        group("porter-group-proc:2001:1:shizuku_server", "porter-group-proc:3414:1:sleep"),
    )

    @Test fun shizukuByPath() = assertEquals(
        known(true),
        group("porter-group-proc:2001:1:/data/local/tmp/shizuku_server"),
    )

    @Test fun porterServerIsDropped() = assertEquals(known(), group("porter-group-proc:2100:1:porter_server"))

    @Test fun abbIsDropped() = assertEquals(known(), group("porter-group-proc:600:555:/system/bin/abb"))

    @Test fun adbdIsDropped() = assertEquals(known(), parse(header, "porter-group-proc:555:1:adbd", end))

    @Test fun theCheckShellIsDropped() = assertEquals(known(), group("porter-group-proc:4198:555:/system/bin/sh"))

    @Test fun childrenOfTheCheckShellAreDropped() = assertEquals(
        known(),
        group("porter-group-proc:4201:4198:grep", "porter-group-proc:4202:4198:tr"),
    )

    @Test fun aProcessGoneBeforeItWasReadIsDropped() = assertEquals(
        known(),
        group("porter-group-proc:4300::", "porter-group-proc:4301:1:"),
    )

    @Test fun aNameWithColonsSurvives() = assertEquals(
        known(false, AdbProcess(3500, "app:worker:1")),
        group("porter-group-proc:3500:1:app:worker:1"),
    )

    @Test fun theDisplayNameIsTheBasename() = assertEquals(
        known(false, AdbProcess(3500, "helper"), AdbProcess(3501, "app_process")),
        group("porter-group-proc:3500:1:/data/local/tmp/helper", "porter-group-proc:3501:3500:/system/bin/app_process"),
    )

    @Test fun anEmptyParentIsAccepted() = assertEquals(
        known(false, AdbProcess(3500, "helper")),
        group("porter-group-proc:3500::helper"),
    )

    @Test fun missingHeader() = assertEquals(AdbGroup.Unknown, parse(adbd, end))

    @Test fun nonNumericAdbd() = assertEquals(AdbGroup.Unknown, parse("porter-group:4198:", adbd, end))

    @Test fun severalAdbdPids() = assertEquals(AdbGroup.Unknown, parse("porter-group:4198:555 556", adbd, end))

    @Test fun nonNumericSelf() = assertEquals(AdbGroup.Unknown, parse("porter-group:x:555", adbd, end))

    @Test fun headerNotFirst() = assertEquals(AdbGroup.Unknown, parse(adbd, header, end))

    @Test fun headerTwice() = assertEquals(AdbGroup.Unknown, parse(header, header, adbd, end))

    @Test fun missingEnd() = assertEquals(AdbGroup.Unknown, parse(header, adbd))

    @Test fun endNotLast() = assertEquals(AdbGroup.Unknown, parse(header, adbd, end, "porter-group-proc:3414:1:sleep"))

    @Test fun anUnexpectedLineInBetween() = assertEquals(
        AdbGroup.Unknown,
        parse(header, "/system/bin/sh: grep: inaccessible or not found", adbd, end),
    )

    @Test fun aNonNumericPid() = assertEquals(AdbGroup.Unknown, group("porter-group-proc:x:1:sleep"))

    @Test fun aTruncatedProcLine() = assertEquals(AdbGroup.Unknown, group("porter-group-proc:3414:1"))

    @Test fun adbdNotListed() = assertEquals(
        AdbGroup.Unknown,
        parse(header, "porter-group-proc:3414:1:sleep", end),
    )

    @Test fun emptyOutput() = assertEquals(AdbGroup.Unknown, parseAdbGroup(""))
}
