package eu.darken.porter.release

import com.android.apksig.ApkVerifier
import com.android.apksig.util.DataSources
import java.nio.ByteBuffer
import java.nio.ByteOrder

object ReleaseSigning {
    /** Builds release APKs unsigned, so they can be compared with a published, signed download. */
    const val UNSIGNED = "porter.unsignedRelease"

    /** The published companion APK an unsigned FOSS release embeds once this source reproduces it. */
    const val PUBLISHED_COMPAT = "porter.compatSignatureFrom"

    /**
     * Returns [published] if it carries a valid v2/v3 signature over exactly [unsigned], the
     * companion built from this source, and throws otherwise.
     */
    fun reproducedCompanion(published: ByteArray, unsigned: ByteArray): ByteArray {
        require(ApkSigningBlock.strip(published).contentEquals(unsigned)) {
            "The companion built from this source does not reproduce the published companion APK"
        }
        val errors = try {
            val result = ApkVerifier.Builder(DataSources.asDataSource(ByteBuffer.wrap(published))).build().verify()
            if (result.isVerified) null else result.allErrors.toString()
        } catch (e: Exception) {
            e.toString()
        }
        require(errors == null) { "The published companion APK has no valid signature: $errors" }
        return published
    }
}

/** The APK Signing Block that v2+ signing inserts between the entries and the central directory. */
object ApkSigningBlock {
    private const val EOCD_SIZE = 22
    private const val EOCD_SIGNATURE = 0x06054b50
    private const val ZIP64_LOCATOR_SIGNATURE = 0x07064b50
    private val MAGIC = "APK Sig Block 42".toByteArray(Charsets.US_ASCII)

    /** Returns the APK [signed] was signed from: its bytes without the block, central directory moved back. */
    fun strip(signed: ByteArray): ByteArray {
        val buffer = ByteBuffer.wrap(signed).order(ByteOrder.LITTLE_ENDIAN)
        val eocd = signed.size - EOCD_SIZE
        require(eocd >= 0 && buffer.getInt(eocd) == EOCD_SIGNATURE && buffer.getShort(eocd + 20).toInt() == 0) {
            "No end of central directory record without an archive comment"
        }
        require(eocd < 20 || buffer.getInt(eocd - 20) != ZIP64_LOCATOR_SIGNATURE) { "ZIP64 archives are not supported" }
        val centralDirectorySize = buffer.getInt(eocd + 12).toUInt().toLong()
        val centralDirectory = buffer.getInt(eocd + 16).toUInt().toLong()
        require(centralDirectory + centralDirectorySize == eocd.toLong()) { "The central directory does not end at its end record" }
        require(centralDirectory >= 32 && MAGIC.contentEquals(signed.copyOfRange(centralDirectory.toInt() - 16, centralDirectory.toInt()))) {
            "No APK Signing Block before the central directory"
        }
        // Both size fields count the block without the leading one: pairs, trailing size and magic.
        val size = buffer.getLong(centralDirectory.toInt() - 24)
        require(size >= 24 && size <= centralDirectory - 8) { "APK Signing Block size $size is out of range" }
        val start = (centralDirectory - 8 - size).toInt()
        require(buffer.getLong(start) == size) { "APK Signing Block size fields disagree" }
        val unsigned = signed.copyOfRange(0, start) + signed.copyOfRange(centralDirectory.toInt(), signed.size)
        ByteBuffer.wrap(unsigned).order(ByteOrder.LITTLE_ENDIAN).putInt(unsigned.size - EOCD_SIZE + 16, start)
        return unsigned
    }
}
