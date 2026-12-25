#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Tests of generate-refused-text.py on throwaway copies, never on the repository's own files."""

import hashlib
import importlib.util
from pathlib import Path
import tempfile
import unittest

SCRIPT = Path(__file__).resolve().parent / "generate-refused-text.py"


def load():
    spec = importlib.util.spec_from_file_location("generate_refused_text", SCRIPT)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


KOTLIN = """object RefusedText {
    private val DEFAULT_IGNORABLE =
        intArrayOf(
            1,
            0,
        )

    private val PICTOGRAPHIC =
        intArrayOf(
            1,
            0,
        )
}
"""

DERIVED = """# DerivedCoreProperties-test.txt
0041          ; Alphabetic # Lu  LATIN CAPITAL LETTER A
00AD          ; Default_Ignorable_Code_Point # Cf       SOFT HYPHEN
115F..1160    ; Default_Ignorable_Code_Point # Lo   [2] HANGUL CHOSEONG FILLER..HANGUL JUNGSEONG FILLER
1161          ; Default_Ignorable_Code_Point # (test) touches the range before
"""

EMOJI = """# emoji-data-test.txt
00A9          ; Extended_Pictographic# E0.6   [1] copyright sign
1F600..1F64F  ; Extended_Pictographic# E1.0  [80] faces
1F600         ; Emoji                # E1.0   [1] grinning face
"""


class GenerateRefusedTextTest(unittest.TestCase):
    def setUp(self):
        self.module = load()
        self.directory = Path(tempfile.mkdtemp())
        self.ucd = self.directory / "ucd"
        self.ucd.mkdir()
        (self.ucd / "DerivedCoreProperties.txt").write_text(DERIVED, encoding="utf-8")
        (self.ucd / "emoji-data.txt").write_text(EMOJI, encoding="utf-8")
        self.module.PINNED = {
            name: hashlib.sha256((self.ucd / name).read_bytes()).hexdigest()
            for name in ("DerivedCoreProperties.txt", "emoji-data.txt")
        }
        self.module.RANGES = self.directory / "refused-text-ranges.txt"
        self.module.KOTLIN = self.directory / "RefusedText.kt"
        self.module.KOTLIN.write_text(KOTLIN, encoding="utf-8")

    def test_the_ucd_gives_each_property_merged_in_order_and_ignores_the_others(self):
        properties = self.module.read_ucd(self.ucd)
        self.assertEqual([(0x00AD, 0x00AD), (0x115F, 0x1161)], properties["Default_Ignorable_Code_Point"])
        self.assertEqual([(0x00A9, 0x00A9), (0x1F600, 0x1F64F)], properties["Extended_Pictographic"])

    def test_a_file_that_is_not_the_pinned_one_is_refused(self):
        (self.ucd / "emoji-data.txt").write_text(EMOJI + "1F680 ; Extended_Pictographic\n", encoding="utf-8")
        with self.assertRaisesRegex(self.module.GenerateError, "not the pinned"):
            self.module.read_ucd(self.ucd)

    def test_the_tables_are_written_as_gaps_and_lengths_and_then_check_clean(self):
        self.assertEqual(0, self.module.main(["--ucd", str(self.ucd)]))
        kotlin = self.module.KOTLIN.read_text(encoding="utf-8")
        self.assertIn("            173,\n            0,\n            4274,\n            2,\n", kotlin)
        self.assertIn("            169,\n            0,\n            128343,\n            79,\n", kotlin)
        self.assertEqual(0, self.module.main(["--check"]))

    def test_check_fails_when_the_kotlin_tables_were_edited_by_hand(self):
        self.assertEqual(0, self.module.main(["--ucd", str(self.ucd)]))
        path = self.module.KOTLIN
        path.write_text(path.read_text(encoding="utf-8").replace("            173,\n", "            174,\n", 1))
        self.assertEqual(1, self.module.main(["--check"]))

    def test_check_fails_when_the_ranges_file_changed_and_the_kotlin_was_not_written(self):
        self.assertEqual(0, self.module.main(["--ucd", str(self.ucd)]))
        ranges = self.module.RANGES
        ranges.write_text(ranges.read_text(encoding="utf-8").replace("00AD ;", "00AE ;"), encoding="utf-8")
        self.assertEqual(1, self.module.main(["--check"]))

    def test_a_ranges_file_out_of_order_or_with_a_bad_range_is_refused(self):
        pictographic = "00A9 ; Extended_Pictographic\n"
        with self.assertRaisesRegex(self.module.GenerateError, "not in order"):
            self.module.read_ranges(
                "0300 ; Default_Ignorable_Code_Point\n00AD ; Default_Ignorable_Code_Point\n" + pictographic,
            )
        with self.assertRaisesRegex(self.module.GenerateError, "not a valid range"):
            self.module.read_ranges("0300..00AD ; Default_Ignorable_Code_Point\n" + pictographic)
        with self.assertRaisesRegex(self.module.GenerateError, "not a valid range"):
            self.module.read_ranges("110000 ; Default_Ignorable_Code_Point\n" + pictographic)

    def test_a_kotlin_file_without_the_generated_layout_is_refused_and_left_alone(self):
        changed = KOTLIN.replace("intArrayOf(\n            1,\n            0,\n        )", "intArrayOf(1, 0)", 1)
        self.module.KOTLIN.write_text(changed, encoding="utf-8")
        self.assertEqual(2, self.module.main(["--ucd", str(self.ucd)]))
        self.assertEqual(changed, self.module.KOTLIN.read_text(encoding="utf-8"))

    def test_the_encoding_decodes_back_to_the_same_ranges(self):
        ranges = [(0x00AD, 0x00AD), (0x115F, 0x1161), (0xE0000, 0xE0FFF)]
        numbers = self.module.encode(ranges)
        decoded, last = [], 0
        for index in range(0, len(numbers), 2):
            first = last + numbers[index]
            last = first + numbers[index + 1]
            decoded.append((first, last))
        self.assertEqual(ranges, decoded)


if __name__ == "__main__":
    unittest.main()
