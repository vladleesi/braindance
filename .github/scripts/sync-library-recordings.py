#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Keep the recordings of the library API's answers that the persistence tests replay, or check them offline.

The API's maintainers record what the library routes answer to the sync requests, as synthetic data. The persistence
tests replay those requests against their fake of the API and require the same answers. This script copies a recording
into the repository with a lock that names what produced it, and checks the copy without network access or the
recording's source.

    sync-library-recordings.py --source DIR           copy the recordings in DIR and rewrite the lock
    sync-library-recordings.py --check                exit 1 if the copy, its lock, or the contract disagree
    sync-library-recordings.py --check --source DIR   also compare the copy with the files in DIR

DIR holds the six group files and a manifest.json with the recording's format, the backend version that made it, and
the contract version it was recorded for.
"""

import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import sys


ROOT = Path(__file__).resolve().parents[2]
RECORDINGS = Path("persistence/src/commonTest/recordings")
GROUPS = ("sync-entry", "sync-list", "sync-item", "sync-batch", "feed", "overview")
FORMAT = 1
LOCK_NAME = "recordings.lock.json"
DIRECTORY = "library-sync"
CONTRACT = Path("docs/openapi.json")
VERSION = re.compile(r"^(\d+)\.(\d+)\.(\d+)$")


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def version_of(text):
    """The numbers of a release version such as 0.26.0, or None."""
    match = VERSION.match(text) if isinstance(text, str) else None
    return tuple(int(part) for part in match.groups()) if match else None


def read_json(path, errors):
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, json.JSONDecodeError) as error:
        errors.append(f"{path.name}: cannot be read as JSON ({error})")
        return None


def contract_numbers(root, errors):
    """The contract's info.version and info.x-min-backend-version."""
    contract = read_json(root / CONTRACT, errors)
    info = contract.get("info", {}) if isinstance(contract, dict) else {}
    return info.get("version"), info.get("x-min-backend-version")


def source_manifest(source, errors):
    manifest = read_json(source / "manifest.json", errors)
    if not isinstance(manifest, dict):
        errors.append("manifest.json: not an object")
        return None
    return manifest


def sync(root, source):
    """Copy the six group files from source and write the lock. Returns the errors, empty when it worked."""
    errors = []
    manifest = source_manifest(source, errors)
    missing = [name for name in GROUPS if not (source / f"{name}.json").is_file()]
    errors += [f"{name}.json: missing in {source}" for name in missing]
    if manifest is None or missing:
        return errors
    if manifest.get("format") != FORMAT:
        return [f"manifest.json: format {manifest.get('format')!r}, this script reads format {FORMAT}"]
    target = root / RECORDINGS / DIRECTORY
    target.mkdir(parents=True, exist_ok=True)
    for stale in target.glob("*.json"):
        stale.unlink()
    hashes = {}
    for name in GROUPS:
        shutil.copyfile(source / f"{name}.json", target / f"{name}.json")
        hashes[f"{name}.json"] = sha256((target / f"{name}.json").read_bytes())
    lock = {
        "format": FORMAT,
        "backend_version": manifest.get("backend_version"),
        "contract_version": manifest.get("contract_version"),
        "files": hashes,
    }
    (root / RECORDINGS / LOCK_NAME).write_text(json.dumps(lock, indent=2) + "\n", encoding="utf-8")
    return check(root, source)


def check(root, source=None):
    """Compare the copy with its lock, the lock with the contract, and with source when it is given."""
    errors = []
    lock = read_json(root / RECORDINGS / LOCK_NAME, errors)
    if not isinstance(lock, dict):
        return errors or [f"{LOCK_NAME}: not an object"]
    if lock.get("format") != FORMAT:
        errors.append(f"{LOCK_NAME}: format {lock.get('format')!r}, this script reads format {FORMAT}")
    files = lock.get("files")
    if not isinstance(files, dict):
        return errors + [f"{LOCK_NAME}: files is not an object"]
    if sorted(files) != sorted(f"{name}.json" for name in GROUPS):
        errors.append(f"{LOCK_NAME}: lists {sorted(files)}, expected one file for each of {list(GROUPS)}")
    directory = root / RECORDINGS / DIRECTORY
    for name, expected in sorted(files.items()):
        errors += check_file(directory / name, name, expected, lock.get("format"), source)
    on_disk = {path.name for path in directory.glob("*") if path.is_file()} if directory.is_dir() else set()
    errors += [f"{name}: in {DIRECTORY} but not in the lock" for name in sorted(on_disk - set(files))]
    errors += check_versions(root, lock)
    return errors


def check_file(path, name, expected, lock_format, source):
    if not path.is_file():
        return [f"{name}: listed in the lock but missing"]
    data = path.read_bytes()
    errors = []
    if sha256(data) != expected:
        errors.append(f"{name}: its hash differs from the lock, so the file was edited or the lock is stale")
    recorded = read_json(path, errors)
    if isinstance(recorded, dict) and recorded.get("format") != lock_format:
        errors.append(f"{name}: format {recorded.get('format')!r}, the lock says {lock_format!r}")
    if source is not None:
        original = source / name
        if not original.is_file() or original.read_bytes() != data:
            errors.append(f"{name}: differs from {original}")
    return errors


def check_versions(root, lock):
    errors = []
    contract, minimum = contract_numbers(root, errors)
    if lock.get("contract_version") != contract:
        errors.append(
            f"{LOCK_NAME}: recorded for contract {lock.get('contract_version')!r}, {CONTRACT} is {contract!r}"
        )
    recorded, floor = version_of(lock.get("backend_version")), version_of(minimum)
    if recorded is None:
        errors.append(f"{LOCK_NAME}: backend_version {lock.get('backend_version')!r} is not a release version")
    elif floor is None:
        errors.append(f"{CONTRACT}: x-min-backend-version {minimum!r} is not a release version")
    elif recorded < floor:
        errors.append(
            f"{LOCK_NAME}: recorded by backend {lock.get('backend_version')}, below the contract's minimum {minimum}"
        )
    return errors


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--source", type=Path, help="the directory the backend recorded into")
    parser.add_argument("--check", action="store_true", help="check the copy and its lock without changing anything")
    arguments = parser.parse_args(argv)
    if arguments.check:
        errors = check(ROOT, arguments.source)
    elif arguments.source is not None:
        errors = sync(ROOT, arguments.source)
    else:
        parser.error("give --source DIR to copy a recording, or --check")
    for error in errors:
        print(error, file=sys.stderr)
    if not errors:
        print("The library recordings are in step with their lock and the contract.")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
