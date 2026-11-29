#!/usr/bin/env python3
"""One-time owner-side migration. Never prints key material or passwords.

Run from the private repository before rewriting its history, with Git, gh,
and Python installed. The backup directory must be on an encrypted volume.
"""
import argparse
import base64
import os
from pathlib import Path
import subprocess

REPO = "alan140503-hub/G-Widgets"
BASE = "0ee438d2961726e15857d689f1efb7488fe7504b"


def git(*args):
    return subprocess.check_output(["git", *args])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--backup-dir", type=Path, required=True,
                        help="New directory OUTSIDE the repo on an encrypted volume")
    args = parser.parse_args()
    root = Path(git("rev-parse", "--show-toplevel").decode().strip()).resolve()
    backup = args.backup_dir.expanduser().resolve()
    if backup == root or root in backup.parents:
        raise SystemExit("Backup must be outside the Git working tree.")
    if backup.exists():
        raise SystemExit("Choose a new backup directory; existing backup will not be overwritten.")
    subprocess.run(["gh", "auth", "status", "--hostname", "github.com"], check=True)
    # Read the original binary straight from Git; no shell redirection or terminal output.
    key = git("show", BASE + ":app/debug.keystore")
    props = git("show", BASE + ":app/debug-signing.properties")
    values = {}
    for raw in props.decode("latin-1").splitlines():
        line = raw.strip()
        if not line or line.startswith(("#", "!")):
            continue
        name, sep, value = line.partition("=")
        if not sep or "\\" in value:
            raise SystemExit("Unexpected properties format. Stop and inspect locally.")
        values[name.strip()] = value.strip()
    required = ("storePassword", "keyAlias", "keyPassword")
    if not key or any(not values.get(name) for name in required):
        raise SystemExit("Signing material is incomplete. No upload attempted.")
    if input("Confirm the new backup directory is on an encrypted volume [yes/no]: ").strip().lower() != "yes":
        raise SystemExit("Cancelled without uploading anything.")
    os.umask(0o077)
    backup.mkdir(mode=0o700, parents=True, exist_ok=False)
    for name, data in (("debug.keystore", key), ("debug-signing.properties", props)):
        with (backup / name).open("xb") as file:
            file.write(data)
        if (backup / name).read_bytes() != data:
            raise SystemExit("Backup verification failed. No upload attempted.")
    print("Original signing files backed up and verified locally.")
    secrets = {
        "GW_KEYSTORE_BASE64": base64.b64encode(key),
        "GW_STORE_PASSWORD": values["storePassword"].encode(),
        "GW_KEY_ALIAS": values["keyAlias"].encode(),
        "GW_KEY_PASSWORD": values["keyPassword"].encode(),
    }
    for name, value in secrets.items():
        # stdin avoids putting secret contents in command arguments or shell history.
        subprocess.run(["gh", "secret", "set", name, "--repo", REPO],
                       input=value, check=True, stdout=subprocess.DEVNULL,
                       stderr=subprocess.DEVNULL)
        print("Configured:", name)
    print("Migration secrets uploaded. Keep your encrypted backup. Run the signed CI check next.")


if __name__ == "__main__":
    main()
