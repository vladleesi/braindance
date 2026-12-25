#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Keep the Unicode tables of the client's refused-text rule generated from the Unicode Character Database.

`RefusedText.kt` refuses every `Default_Ignorable_Code_Point` and lets a variation selector follow an
`Extended_Pictographic` character. Both properties come from Unicode's own data files, pinned to one version and
checked by their SHA-256, and are kept in two steps so that CI needs no download:

    generate-refused-text.py --ucd DIR    read the pinned files in DIR, write the ranges file, then the Kotlin tables
    generate-refused-text.py              write the Kotlin tables from the ranges file
    generate-refused-text.py --check      exit 1 when the Kotlin tables differ from what the ranges file produces

The ranges file, `core/unicode/refused-text-ranges.txt`, lists each range as Unicode writes it (`00AD ; property`), so
a review can read it against the standard. The Kotlin tables hold the same ranges as a gap and a length each, which
keeps the web download small. Moving to a new Unicode version means downloading its two files, updating `UNICODE` and
`PINNED` below, running with `--ucd`, and checking that the backend moves to the same version: the client copies the
server's rule.

It runs on Python 3.9 or newer, as the repository's other generators do. It only reads the data files and never runs
anything from them.
"""

from __future__ import annotations

import argparse
import hashlib
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[2]
RANGES = ROOT / "core/unicode/refused-text-ranges.txt"
KOTLIN = ROOT / "core/src/commonMain/kotlin/dev/vladleesi/braindanceapp/data/text/RefusedText.kt"
UNICODE = "16.0.0"
# The files of Unicode 16.0.0 as unicode.org serves them under /Public/16.0.0/ucd/, by SHA-256.
PINNED = {
    "DerivedCoreProperties.txt": "39d35161f2954497f69e08bdb9e701493f476a3d30222de20028feda36c1dabd",
    "emoji-data.txt": "f1365a5173eee18e1f98b240cdc492e84a25f1ce7e0c9d1094eb29c41a22696a",
}
# Each Kotlin table, the property it holds, and the file that property comes from.
TABLES = (
    ("DEFAULT_IGNORABLE", "Default_Ignorable_Code_Point", "DerivedCoreProperties.txt"),
    ("PICTOGRAPHIC", "Extended_Pictographic", "emoji-data.txt"),
)
MAX_CODE_POINT = 0x10FFFF
# A data file far larger than Unicode's is not one of them.
MAX_DATA_BYTES = 8_000_000


class GenerateError(Exception):
    pass


def merge(ranges: list[tuple[int, int]]) -> list[tuple[int, int]]:
    """[ranges] in order, with ranges that touch or overlap joined into one."""
    merged: list[tuple[int, int]] = []
    for first, last in sorted(ranges):
        if merged and first <= merged[-1][1] + 1:
            merged[-1] = (merged[-1][0], max(merged[-1][1], last))
        else:
            merged.append((first, last))
    return merged


def parse_range(text: str, where: str) -> tuple[int, int]:
    match = re.fullmatch(r"([0-9A-F]{4,6})(?:\.\.([0-9A-F]{4,6}))?", text)
    if not match:
        raise GenerateError(f"{where}: not a code point or range: {text!r}")
    first = int(match.group(1), 16)
    last = int(match.group(2) or match.group(1), 16)
    if last < first or last > MAX_CODE_POINT:
        raise GenerateError(f"{where}: not a valid range: {text!r}")
    return first, last


def read_property_lines(text: str, where: str) -> dict[str, list[tuple[int, int]]]:
    """The ranges of every property in a file in Unicode's `range ; property # comment` form."""
    found: dict[str, list[tuple[int, int]]] = {}
    for number, raw in enumerate(text.splitlines(), start=1):
        line = raw.split("#", 1)[0].strip()
        if not line:
            continue
        fields = [field.strip() for field in line.split(";")]
        if len(fields) < 2 or not fields[1]:
            raise GenerateError(f"{where}:{number}: expected `range ; property`")
        found.setdefault(fields[1], []).append(parse_range(fields[0], f"{where}:{number}"))
    return found


def read_ucd(directory: Path) -> dict[str, list[tuple[int, int]]]:
    """The two properties from the pinned files in [directory]. A file that is not the pinned one is refused."""
    properties: dict[str, list[tuple[int, int]]] = {}
    for _, name, source in TABLES:
        path = directory / source
        if not path.is_file():
            raise GenerateError(f"{source}: not found in {directory}")
        if path.stat().st_size > MAX_DATA_BYTES:
            raise GenerateError(f"{source}: larger than any Unicode data file")
        data = path.read_bytes()
        digest = hashlib.sha256(data).hexdigest()
        if digest != PINNED[source]:
            raise GenerateError(f"{source}: SHA-256 {digest} is not the pinned Unicode {UNICODE} file")
        ranges = read_property_lines(data.decode("utf-8"), source).get(name)
        if not ranges:
            raise GenerateError(f"{source}: has no {name}")
        properties[name] = merge(ranges)
    return properties


def ranges_text(properties: dict[str, list[tuple[int, int]]]) -> str:
    lines = [
        "# SPDX-License-Identifier: Unicode-3.0",
        f"# Generated by .github/scripts/generate-refused-text.py from the Unicode Character Database {UNICODE}.",
        "# Do not edit: change the script's pinned version and run it with --ucd.",
        "# Copyright © Unicode, Inc. Used under the Unicode License v3, see LICENSES/Unicode-3.0.txt.",
    ]
    for _, name, source in TABLES:
        lines.append(f"# {name}: {source}, SHA-256 {PINNED[source]}")
    for _, name, _ in TABLES:
        lines.append("")
        for first, last in properties[name]:
            span = f"{first:04X}" if first == last else f"{first:04X}..{last:04X}"
            lines.append(f"{span} ; {name}")
    return "\n".join(lines) + "\n"


def read_ranges(text: str) -> dict[str, list[tuple[int, int]]]:
    found = read_property_lines(text, RANGES.name)
    properties = {}
    for _, name, _ in TABLES:
        if name not in found:
            raise GenerateError(f"{RANGES.name}: has no {name}")
        if merge(found[name]) != found[name]:
            raise GenerateError(f"{RANGES.name}: the {name} ranges are not in order and apart")
        properties[name] = found[name]
    unknown = sorted(set(found) - {name for _, name, _ in TABLES})
    if unknown:
        raise GenerateError(f"{RANGES.name}: unknown properties {', '.join(unknown)}")
    return properties


def encode(ranges: list[tuple[int, int]]) -> list[int]:
    """Each range as how far its first code point is past the last of the range before, and how many more it holds."""
    numbers, last = [], 0
    for first, end in ranges:
        numbers += [first - last, end - first]
        last = end
    return numbers


def kotlin_text(kotlin: str, properties: dict[str, list[tuple[int, int]]]) -> str:
    """[kotlin] with each table's numbers replaced by the ones [properties] give, in ktlint's layout."""
    for table, name, _ in TABLES:
        pattern = re.compile(
            rf"(    private val {table} =\n        intArrayOf\(\n)(?:            \d+,\n)+(        \))"
        )
        if len(pattern.findall(kotlin)) != 1:
            raise GenerateError(f"{KOTLIN.name}: expected one {table} table in the generated layout")
        numbers = "".join(f"            {number},\n" for number in encode(properties[name]))
        kotlin = pattern.sub(lambda match: match.group(1) + numbers + match.group(2), kotlin)
    return kotlin


def main(arguments: list[str]) -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--check", action="store_true", help="exit 1 when the Kotlin tables are out of date")
    mode.add_argument("--ucd", type=Path, metavar="DIR", help="the directory holding the pinned Unicode files")
    options = parser.parse_args(arguments)
    try:
        if options.ucd:
            RANGES.parent.mkdir(parents=True, exist_ok=True)
            RANGES.write_text(ranges_text(read_ucd(options.ucd)), encoding="utf-8")
        properties = read_ranges(RANGES.read_text(encoding="utf-8"))
        current = KOTLIN.read_text(encoding="utf-8")
        expected = kotlin_text(current, properties)
    except (GenerateError, OSError, UnicodeDecodeError) as error:
        print(f"generate-refused-text: {error}", file=sys.stderr)
        return 2
    if options.check:
        if expected != current:
            print(
                "generate-refused-text: out of date: RefusedText.kt. Run python3 -I "
                ".github/scripts/generate-refused-text.py and commit the result.",
                file=sys.stderr,
            )
            return 1
        print("generate-refused-text: the Kotlin tables match the ranges file.")
        return 0
    if expected != current:
        KOTLIN.write_text(expected, encoding="utf-8")
    return 0


if __name__ == "__main__":
    if sys.version_info < (3, 9):
        sys.exit("generate-refused-text: needs Python 3.9 or newer")
    sys.exit(main(sys.argv[1:]))
