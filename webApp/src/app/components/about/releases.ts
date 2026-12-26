// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import changelogText from "../../../../../CHANGELOG.md?raw";
import { parseChangelog, type Release } from "./changelog";

/** The releases this build knows, newest first: every dated release in CHANGELOG.md. */
export const releases: readonly Release[] = parseChangelog(changelogText);

/** The newest release. The build fails when CHANGELOG.md has none, so there always is one. */
export const latestRelease: Release = releases[0] as Release;
