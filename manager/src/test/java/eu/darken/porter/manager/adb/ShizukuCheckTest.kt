package eu.darken.porter.manager.adb

import org.junit.Assert.assertEquals
import org.junit.Test

class ShizukuCheckTest {
    private fun parse(output: String) = parseShizukuCheck(output)
    private val marker = SHIZUKU_CHECK_MARKER

    @Test fun onePid() = assertEquals(ShizukuServer.RUNNING, parse("1234\n$marker:0\n"))

    @Test fun severalPids() = assertEquals(ShizukuServer.RUNNING, parse("1234 5678\n$marker:0\n"))

    @Test fun carriageReturns() = assertEquals(ShizukuServer.RUNNING, parse("1234\r\n$marker:0\r\n"))

    @Test fun noPid() = assertEquals(ShizukuServer.ABSENT, parse("$marker:1\n"))

    @Test fun noPidWithoutNewline() = assertEquals(ShizukuServer.ABSENT, parse("$marker:1"))

    @Test fun emptyOutput() = assertEquals(ShizukuServer.UNKNOWN, parse(""))

    @Test fun missingMarker() = assertEquals(ShizukuServer.UNKNOWN, parse("1234\n"))

    @Test fun successWithoutPid() = assertEquals(ShizukuServer.UNKNOWN, parse("$marker:0\n"))

    @Test fun failureWithOutput() = assertEquals(ShizukuServer.UNKNOWN, parse("1234\n$marker:1\n"))

    @Test fun pidofMissing() =
        assertEquals(ShizukuServer.UNKNOWN, parse("/system/bin/sh: pidof: inaccessible or not found\n$marker:127\n"))

    @Test fun nonNumericOutput() = assertEquals(ShizukuServer.UNKNOWN, parse("usage: pidof\n$marker:0\n"))

    @Test fun malformedStatus() = assertEquals(ShizukuServer.UNKNOWN, parse("$marker:x\n"))

    @Test fun markerNotLast() = assertEquals(ShizukuServer.UNKNOWN, parse("$marker:1\n1234\n"))

    @Test fun markerTwice() = assertEquals(ShizukuServer.UNKNOWN, parse("$marker:1\n$marker:1\n"))
}
