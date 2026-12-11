#!/usr/bin/env python3
"""Check that an unsigned build is the signed APK without its APK Signing Block, byte for byte."""
import hashlib
import struct
import sys
import zipfile

MAGIC = b"APK Sig Block 42"


def strip(signed):
    eocd = len(signed) - 22
    if eocd < 0 or signed[eocd:eocd + 4] != b"PK\x05\x06" or signed[-2:] != b"\0\0":
        raise ValueError("No end of central directory record without an archive comment")
    size, offset = struct.unpack_from("<II", signed, eocd + 12)
    if offset + size != eocd or offset < 32 or signed[offset - 16:offset] != MAGIC:
        raise ValueError("No APK Signing Block before the central directory")
    block = struct.unpack_from("<Q", signed, offset - 24)[0]
    start = offset - 8 - block
    if block < 24 or start < 0 or struct.unpack_from("<Q", signed, start)[0] != block:
        raise ValueError("Inconsistent APK Signing Block size fields")
    unsigned = bytearray(signed[:start] + signed[offset:])
    struct.pack_into("<I", unsigned, len(unsigned) - 22 + 16, start)
    return bytes(unsigned)


def differing_entries(a, b):
    with zipfile.ZipFile(a) as first, zipfile.ZipFile(b) as second:
        left = {i.filename: i.CRC for i in first.infolist()}
        right = {i.filename: i.CRC for i in second.infolist()}
    return sorted(name for name in left.keys() | right.keys() if left.get(name) != right.get(name))


def main(signed_path, unsigned_path):
    with open(signed_path, "rb") as f:
        signed = f.read()
    with open(unsigned_path, "rb") as f:
        unsigned = f.read()
    if strip(signed) == unsigned:
        print(hashlib.sha256(unsigned).hexdigest(), "unsigned build reproduces", signed_path)
        return 0
    print(f"{unsigned_path} does not reproduce {signed_path}. Differing entries:", file=sys.stderr)
    for name in differing_entries(signed_path, unsigned_path) or ["(none: the archives differ in layout)"]:
        print("  " + name, file=sys.stderr)
    return 1


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(f"usage: {sys.argv[0]} <signed.apk> <unsigned.apk>")
    sys.exit(main(sys.argv[1], sys.argv[2]))
