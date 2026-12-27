// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** Joins the class names that are set. */
export function classes(...names: Array<string | false | null | undefined>): string {
    return names.filter(Boolean).join(" ");
}
