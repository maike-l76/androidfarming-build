#!/usr/bin/env python3
"""Print the SHA-1 of the first signing certificate in an APK (v2/v3 signing block).

Usage: python3 docs/verify_apk_sig.py path/to/app.apk
Expected for the release key: 1F:EC:2B:86:83:C4:E6:4F:E4:8C:5E:E4:BC:90:1B:1E:2C:0E:1D:3B
"""
import hashlib
import struct
import sys

PAIR_ID_V2 = 0x7109871A
MAGIC = b"APK Sig Block 42"


def signing_cert_sha1(path):
    d = open(path, "rb").read()
    eocd = d.rfind(b"PK\x05\x06")
    cd_off = struct.unpack("<I", d[eocd + 16:eocd + 20])[0]
    if d[cd_off - 16:cd_off] != MAGIC:
        raise SystemExit("no APK Signing Block found")
    size = struct.unpack("<Q", d[cd_off - 24:cd_off - 16])[0]
    pos = cd_off - size - 8 + 8
    end = cd_off - 24
    while pos < end:
        ln = struct.unpack("<Q", d[pos:pos + 8])[0]
        pid = struct.unpack("<I", d[pos + 8:pos + 12])[0]
        if pid == PAIR_ID_V2:
            v = d[pos + 12:pos + 8 + ln]
            signer_len = struct.unpack("<I", v[4:8])[0]
            signer = v[8:8 + signer_len]
            sd_len = struct.unpack("<I", signer[0:4])[0]
            sd = signer[4:4 + sd_len]
            dig_len = struct.unpack("<I", sd[0:4])[0]
            p2 = 4 + dig_len
            c_len = struct.unpack("<I", sd[p2 + 4:p2 + 8])[0]
            cert = sd[p2 + 8:p2 + 8 + c_len]
            return ":".join("%02X" % b for b in hashlib.sha1(cert).digest())
        pos += 8 + ln
    raise SystemExit("no v2 signing block found")


if __name__ == "__main__":
    print(signing_cert_sha1(sys.argv[1]))
