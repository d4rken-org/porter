import importlib.util
import io
from pathlib import Path
import struct
import tempfile
import unittest
import zipfile


spec = importlib.util.spec_from_file_location("compare_unsigned", Path(__file__).with_name("compare-unsigned.py"))
compare = importlib.util.module_from_spec(spec)
spec.loader.exec_module(compare)


def archive(content=b"dex"):
    out = io.BytesIO()
    with zipfile.ZipFile(out, "w") as z:
        z.writestr(zipfile.ZipInfo("classes.dex", date_time=(1980, 1, 1, 0, 0, 0)), content)
    return out.getvalue()


def sign(apk):
    """Inserts a block laid out like a signer's: size, one ID-value pair, size again, magic."""
    pair = struct.pack("<QI", 4 + 32, 0x7109871A) + bytes(32)
    size = len(pair) + 24
    block = struct.pack("<Q", size) + pair + struct.pack("<Q", size) + compare.MAGIC
    offset = struct.unpack_from("<I", apk, len(apk) - 22 + 16)[0]
    signed = bytearray(apk[:offset] + block + apk[offset:])
    struct.pack_into("<I", signed, len(signed) - 22 + 16, offset + len(block))
    return bytes(signed)


class CompareUnsignedTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)

    def write(self, name, data):
        path = Path(self.directory.name, name)
        path.write_bytes(data)
        return str(path)

    def test_strip_restores_the_unsigned_archive(self):
        self.assertEqual(archive(), compare.strip(sign(archive())))

    def test_strip_rejects_an_unsigned_archive(self):
        with self.assertRaisesRegex(ValueError, "No APK Signing Block"):
            compare.strip(archive())

    def test_strip_rejects_disagreeing_size_fields(self):
        signed = bytearray(sign(archive()))
        start = struct.unpack_from("<I", archive(), len(archive()) - 22 + 16)[0]
        struct.pack_into("<Q", signed, start, 999)
        with self.assertRaisesRegex(ValueError, "size fields"):
            compare.strip(bytes(signed))

    def test_matching_build_passes(self):
        self.assertEqual(0, compare.main(self.write("s.apk", sign(archive())), self.write("u.apk", archive())))

    def test_different_build_fails(self):
        self.assertEqual(1, compare.main(self.write("s.apk", sign(archive())), self.write("u.apk", archive(b"other"))))


if __name__ == "__main__":
    unittest.main()
