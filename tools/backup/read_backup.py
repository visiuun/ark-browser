"""Opens an Ark backup (.arkbackup) and says what's in it. The format: docs/backup-format.md

    pip install cryptography
    python tools/backup/read_backup.py "Ark backup 2026-12-28.arkbackup"

Asks for the backup's password. Prints counts only; --json prints everything, saved passwords included.
"""
import getpass
import gzip
import hashlib
import json
import sys

from cryptography.exceptions import InvalidTag
from cryptography.hazmat.primitives.ciphers.aead import AESGCM


def read(data: bytes, password: str) -> dict:
    if len(data) <= 49 or data[:4] != b"ARKB":
        raise ValueError("This isn't an Ark backup file")
    if data[4] != 1:
        raise ValueError(f"Unknown backup version {data[4]}")
    salt, iv, sealed = data[5:21], data[21:33], data[33:]
    key = hashlib.pbkdf2_hmac("sha256", password.encode("utf-8"), salt, 210_000, 32)
    try:
        return json.loads(gzip.decompress(AESGCM(key).decrypt(iv, sealed, None)))
    except InvalidTag:
        raise ValueError("Wrong password, or the file is damaged") from None


def setting(backup: dict, name: str) -> list:
    """Pins, spaces and bookmarks are JSON inside a string setting."""
    return json.loads(backup.get("prefs", {}).get(name, {}).get("v") or "[]")


def main() -> None:
    args = [a for a in sys.argv[1:] if a != "--json"]
    if len(args) != 1:
        sys.exit(__doc__)
    with open(args[0], "rb") as f:
        data = f.read()
    try:
        backup = read(data, getpass.getpass("Backup password: "))
    except ValueError as e:
        sys.exit(str(e))
    if "--json" in sys.argv:
        print(json.dumps(backup, indent=2))
        return
    print("Made by Ark", backup.get("ark"))
    for name in ("pins", "spaces", "saved"):
        print(f"{name}: {len(setting(backup, name))}")
    for name, items in backup.get("vault", {}).items():
        print(f"{name}: {len(items)}")
    for p in backup.get("profiles", []):
        print(f"profile {p.get('id')}: {len(p.get('tabs', []))} tabs, {len(p.get('history', []))} history entries")


if __name__ == "__main__":
    main()
