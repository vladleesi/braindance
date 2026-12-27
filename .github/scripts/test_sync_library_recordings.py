#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Offline tests of sync-library-recordings.py on throwaway copies, never on the repository's own recordings."""

import importlib.util
import json
from pathlib import Path
import tempfile
import unittest


SCRIPT = Path(__file__).resolve().parent / "sync-library-recordings.py"
spec = importlib.util.spec_from_file_location("sync_library_recordings", SCRIPT)
tool = importlib.util.module_from_spec(spec)
spec.loader.exec_module(tool)


class RecordingsTest(unittest.TestCase):
    def setUp(self):
        self.folder = tempfile.TemporaryDirectory()
        self.addCleanup(self.folder.cleanup)
        base = Path(self.folder.name)
        self.root = base / "client"
        self.source = base / "backend"
        (self.root / "docs").mkdir(parents=True)
        self.source.mkdir()
        self.write_contract("1.3.0", "0.26.0")
        for name in tool.GROUPS:
            (self.source / f"{name}.json").write_text(json.dumps({"format": 1, "group": name}) + "\n")
        self.write_manifest(backend="0.26.0", contract="1.3.0")
        self.assertEqual([], tool.sync(self.root, self.source))
        self.copy = self.root / tool.RECORDINGS / tool.DIRECTORY

    def write_contract(self, version, minimum):
        info = {"version": version, "x-min-backend-version": minimum}
        (self.root / "docs/openapi.json").write_text(json.dumps({"info": info}))

    def write_manifest(self, backend, contract, format=1):
        manifest = {"format": format, "backend_version": backend, "contract_version": contract}
        (self.source / "manifest.json").write_text(json.dumps(manifest))

    def test_a_synced_copy_passes_with_and_without_its_source(self):
        self.assertEqual([], tool.check(self.root))
        self.assertEqual([], tool.check(self.root, self.source))

    def test_one_flipped_byte_fails_the_hash_comparison(self):
        target = self.copy / "feed.json"
        data = bytearray(target.read_bytes())
        data[3] ^= 0x01
        target.write_bytes(bytes(data))
        errors = tool.check(self.root)
        self.assertTrue(any(error.startswith("feed.json: its hash differs") for error in errors), errors)

    def test_a_file_the_lock_does_not_list_fails(self):
        (self.copy / "extra.json").write_text("{}")
        errors = tool.check(self.root)
        self.assertIn("extra.json: in library-sync but not in the lock", errors)

    def test_a_missing_file_fails(self):
        (self.copy / "overview.json").unlink()
        self.assertIn("overview.json: listed in the lock but missing", tool.check(self.root))

    def test_a_backend_older_than_the_contract_requires_fails(self):
        self.write_contract("1.3.0", "0.27.0")
        errors = tool.check(self.root)
        self.assertTrue(any("below the contract's minimum 0.27.0" in error for error in errors), errors)

    def test_a_contract_version_other_than_the_recorded_one_fails(self):
        self.write_contract("1.4.0", "0.26.0")
        errors = tool.check(self.root)
        self.assertTrue(any("recorded for contract '1.3.0'" in error for error in errors), errors)

    def test_a_format_the_script_does_not_read_fails(self):
        lock = self.root / tool.RECORDINGS / tool.LOCK_NAME
        content = json.loads(lock.read_text())
        content["format"] = 2
        lock.write_text(json.dumps(content))
        self.assertTrue(any("format 2" in error for error in tool.check(self.root)))

    def test_a_group_file_in_another_format_than_the_lock_fails(self):
        target = self.copy / "sync-list.json"
        target.write_text(json.dumps({"format": 2}))
        lock = self.root / tool.RECORDINGS / tool.LOCK_NAME
        content = json.loads(lock.read_text())
        content["files"]["sync-list.json"] = tool.sha256(target.read_bytes())
        lock.write_text(json.dumps(content))
        self.assertTrue(any("sync-list.json: format 2" in error for error in tool.check(self.root)))

    def test_a_copy_that_differs_from_its_source_fails_only_when_the_source_is_given(self):
        (self.source / "sync-item.json").write_text(json.dumps({"format": 1, "group": "changed"}))
        self.assertEqual([], tool.check(self.root))
        errors = tool.check(self.root, self.source)
        self.assertTrue(any(error.startswith("sync-item.json: differs from") for error in errors), errors)

    def test_syncing_a_source_with_a_missing_group_changes_nothing(self):
        before = (self.copy / "feed.json").read_bytes()
        (self.source / "feed.json").unlink()
        errors = tool.sync(self.root, self.source)
        self.assertTrue(any(error.startswith("feed.json: missing") for error in errors), errors)
        self.assertEqual(before, (self.copy / "feed.json").read_bytes())

    def test_a_source_in_a_format_the_script_does_not_read_is_refused(self):
        self.write_manifest(backend="0.26.0", contract="1.3.0", format=2)
        self.assertTrue(any("format 2" in error for error in tool.sync(self.root, self.source)))


if __name__ == "__main__":
    unittest.main()
