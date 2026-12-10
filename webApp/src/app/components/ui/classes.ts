// SPDX-License-Identifier: MPL-2.0

/** Joins the class names that are set. */
export function classes(...names: Array<string | false | null | undefined>): string {
    return names.filter(Boolean).join(" ");
}
