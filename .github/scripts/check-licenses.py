#!/usr/bin/env python3
# SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

"""Check source-tree licensing records without builds or network access."""

import hashlib
from pathlib import Path
import subprocess
import sys


ROOT = Path(__file__).resolve().parents[2]
ICON_DIR = Path("shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/style/icons")
LUCIDE_ICONS = {
    "IconBell.kt", "IconCalendarDays.kt", "IconChevronLeft.kt", "IconCompass.kt",
    "IconGithub.kt", "IconHouse.kt", "IconLibrary.kt", "IconNewspaper.kt", "IconPlus.kt", "IconRss.kt",
    "IconSearch.kt", "IconSlidersHorizontal.kt", "IconClose.kt", "IconHeart.kt", "IconCheck.kt",
    "IconWebsiteLinks.kt", "IconPencil.kt", "IconChevronRight.kt", "IconChevronDown.kt",
    "IconLock.kt", "IconTrophy.kt",
}
SIMPLE_ICONS = {
    "IconBlueskyLogo.kt", "IconDiscordLogo.kt", "IconRedditLogo.kt", "IconSocialLogos.kt",
    "IconThreadsLogo.kt",
}
# Copied from agent-guidelines, which THIRD_PARTY_NOTICES.md records.
MIT_SCRIPTS = {".github/scripts/check-commits.py"}
SOURCE_SUFFIXES = {".kt", ".kts", ".swift", ".py", ".sh", ".ts", ".tsx", ".js", ".mjs", ".cjs", ".css", ".html"}
# Each format's comment around the identifier. Every other suffix uses a line comment.
COMMENT_DELIMITERS = {".py": ("#", ""), ".sh": ("#", ""), ".css": ("/*", " */"), ".html": ("<!--", " -->")}
# The project's own notice, the Mozilla text that earlier versions keep, and the upstream copies linked in
# THIRD_PARTY_NOTICES.md.
LICENSE_HASHES = {
    "LICENSE": "f5a993f2e994380e7e781973b713c9d542f81fd80ff4760d0ac20b4cbb13e9f0",
    "LICENSES/Apache-2.0.txt": "cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30",
    "LICENSES/CC0-1.0.txt": "a2010f343487d3f7618affe54f789f5487602331c0a8d03f49e9a7c547cf0499",
    "LICENSES/Feather-MIT.txt": "308028e93fcf84972523cdf6e616f73168546b4953895f516d01287f16fe7bee",
    "LICENSES/Lucide-ISC.txt": "1e7290b35280a048667bbf0ebabac1c7fd52a75300e8b2946ac165715997f2bc",
    "LICENSES/MPL-2.0.txt": "3f3d9e0024b1921b067d6f7f88deb4a60cbe7a78e76c64e3f1d7fc3b779b9d04",
    "LICENSES/Poppins-OFL-1.1.txt": "8503c30a4d7e09c4c09015fee42f829f18acbe6330755e9930ba50ea44eaa157",
    "LICENSES/React-MIT.txt": "da6d3703ed11cbe42bd212c725957c98da23cbff1998c05fa4b3d976d1a58e93",
    "LICENSES/Sentry-MIT.txt": "15a6154fe3fff86a0970f6ef705631a6da541e10413ffeec535d3692e2aff995",
    "LICENSES/Unicode-3.0.txt": "e7a93b009565cfce55919a381437ac4db883e9da2126fa28b91d12732bc53d96",
    "LICENSES/desugar_jdk_libs-GPL-2.0-with-Classpath-exception.txt": (
        "4b9abebc4338048a7c2dc184e9f800deb349366bdf28eb23c2677a77b4c87726"
    ),
    "LICENSES/js-joda-BSD-3-Clause.txt": "3475a7cd7ad52f4b3b9fd63633273f8032070a70b94ec46fd4b96497baae1a4e",
    "webApp/src/app/fonts/OFL.txt": "8503c30a4d7e09c4c09015fee42f829f18acbe6330755e9930ba50ea44eaa157",
}


def main():
    errors = []
    for name, expected in LICENSE_HASHES.items():
        path = ROOT / name
        if not path.is_file() or hashlib.sha256(path.read_bytes()).hexdigest() != expected:
            errors.append(f"{name}: missing or differs from the recorded text")

    if not (ROOT / "THIRD_PARTY_NOTICES.md").is_file():
        errors.append("THIRD_PARTY_NOTICES.md: missing licensing documentation")
    if "[All rights reserved](LICENSE)" not in (ROOT / "README.md").read_text():
        errors.append("README.md: missing current license link")

    output = subprocess.check_output(
        ["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard"], cwd=ROOT,
    )
    checked = 0
    for name in sorted(set(output.decode().split("\0")) - {""}):
        path = Path(name)
        # A tracked file that is already deleted in the working tree has no header to check before the commit.
        if path.suffix not in SOURCE_SUFFIXES or not (ROOT / path).is_file():
            continue
        identifier = "LicenseRef-All-Rights-Reserved"
        if path.parent == ICON_DIR and path.name in LUCIDE_ICONS:
            identifier = "ISC AND MIT"
        elif path.parent == ICON_DIR and path.name in SIMPLE_ICONS:
            identifier = "CC0-1.0"
        elif name in MIT_SCRIPTS:
            identifier = "MIT"
        prefix, suffix = COMMENT_DELIMITERS.get(path.suffix, ("//", ""))
        lines = (ROOT / path).read_text().splitlines()
        # A script's interpreter line and a page's document type come first.
        first = lines[0] if lines else ""
        index = 1 if first.startswith("#!") or first.lower().startswith("<!doctype") else 0
        expected = f"{prefix} SPDX-License-Identifier: {identifier}{suffix}"
        if len(lines) <= index or lines[index] != expected:
            errors.append(f"{name}: expected {expected}")
        checked += 1

    for name, marker in (("gradlew", "# Licensed under the Apache License"),
                         ("gradlew.bat", "@rem Licensed under the Apache License")):
        if marker not in (ROOT / name).read_text():
            errors.append(f"{name}: missing upstream Apache notice")
    if errors:
        print("\n".join(errors), file=sys.stderr)
        return 1
    print(f"Licensing records verified for {checked} source files; ownership/dependency audit remains separate.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
