package eu.darken.porter.release

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkSigningBlockTest {
    private val unsigned = zip { putNextEntry(ZipEntry("classes.dex")); write(ByteArray(300) { it.toByte() }) }

    @Test
    fun `strip returns the archive the block was inserted into`() {
        assertArrayEquals(unsigned, ApkSigningBlock.strip(insertBlock(unsigned, payload = 4000)))
    }

    @Test
    fun `strip rejects an archive without a block`() {
        assertRejected("No APK Signing Block", unsigned)
    }

    @Test
    fun `strip rejects an archive comment`() {
        assertRejected("archive comment", zip { setComment("x"); putNextEntry(ZipEntry("a")) })
    }

    @Test
    fun `strip rejects disagreeing size fields`() {
        val signed = insertBlock(unsigned)
        val start = centralDirectory(unsigned)
        signed.order().putLong(start, signed.order().getLong(start) + 8)
        assertRejected("size fields disagree", signed)
    }

    @Test
    fun `strip rejects a size that reaches before the archive`() {
        val signed = insertBlock(unsigned)
        signed.order().putLong(centralDirectory(signed) - 24, Long.MAX_VALUE)
        assertRejected("out of range", signed)
    }

    @Test
    fun `strip rejects a central directory that does not meet its end record`() {
        val signed = insertBlock(unsigned)
        signed.order().putInt(signed.size - 22 + 16, centralDirectory(signed) - 1)
        assertRejected("does not end at its end record", signed)
    }

    @Test
    fun `strip rejects a truncated archive`() {
        assertRejected("No end of central directory", insertBlock(unsigned).copyOfRange(0, 100))
        assertRejected("No end of central directory", ByteArray(10))
    }

    @Test
    fun `strip rejects ZIP64`() {
        val signed = insertBlock(unsigned)
        val eocd = signed.size - 22
        val locator = ByteArray(20).also { it.order().putInt(0, 0x07064b50) }
        val zip64 = signed.copyOfRange(0, eocd) + locator + signed.copyOfRange(eocd, signed.size)
        assertRejected("ZIP64", zip64)
    }

    @Test
    fun `a published companion without a valid signature is rejected`() {
        val error = assertThrows(IllegalArgumentException::class.java) {
            ReleaseSigning.reproducedCompanion(insertBlock(unsigned), unsigned)
        }
        assertTrue(error.message, error.message!!.contains("no valid signature"))
    }

    @Test
    fun `a published companion with different content is rejected`() {
        val other = zip { putNextEntry(ZipEntry("classes.dex")); write(ByteArray(300) { 1 }) }
        val error = assertThrows(IllegalArgumentException::class.java) {
            ReleaseSigning.reproducedCompanion(insertBlock(other), unsigned)
        }
        assertTrue(error.message, error.message!!.contains("does not reproduce"))
    }

    private fun assertRejected(reason: String, apk: ByteArray) {
        val error = assertThrows(IllegalArgumentException::class.java) { ApkSigningBlock.strip(apk) }
        assertTrue(error.message, error.message!!.contains(reason))
    }

    private fun zip(block: ZipOutputStream.() -> Unit): ByteArray =
        ByteArrayOutputStream().also { out -> ZipOutputStream(out).use { it.block() } }.toByteArray()

    private fun ByteArray.order(): ByteBuffer = ByteBuffer.wrap(this).order(ByteOrder.LITTLE_ENDIAN)

    private fun centralDirectory(apk: ByteArray) = apk.order().getInt(apk.size - 22 + 16)

    /** Lays out a block like a signer does: size, one ID-value pair, size again, magic. */
    private fun insertBlock(apk: ByteArray, payload: Int = 64): ByteArray {
        val pair = ByteBuffer.allocate(8 + 4 + payload).order(ByteOrder.LITTLE_ENDIAN)
            .putLong(4L + payload).putInt(0x7109871a).array()
        val size = pair.size + 24L
        val block = ByteBuffer.allocate((size + 8).toInt()).order(ByteOrder.LITTLE_ENDIAN)
            .putLong(size).put(pair).putLong(size).put("APK Sig Block 42".toByteArray()).array()
        val offset = centralDirectory(apk)
        val signed = apk.copyOfRange(0, offset) + block + apk.copyOfRange(offset, apk.size)
        signed.order().putInt(signed.size - 22 + 16, offset + block.size)
        return signed
    }
}
