// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** Deletes the two cookies Google Analytics sets for [measurementId], and no other. It never reads a cookie. */
export function removeGoogleCookies(measurementId: string): void {
    for (const name of ["_ga", `_ga_${measurementId.slice("G-".length)}`]) {
        // biome-ignore lint/suspicious/noDocumentCookie: some browsers we support have no Cookie Store API.
        document.cookie = `${name}=; Max-Age=0; Path=/`;
    }
}
