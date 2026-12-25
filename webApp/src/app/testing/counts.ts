// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * The count beside a title, found by the whole phrase it reads. Its numeral and its word are two elements of one
 * inline phrase, which `getByText` cannot match, so the phrase is compared with the count's `textContent`.
 */
export function getCount(phrase: string, root: ParentNode = document): HTMLElement {
    const counts = [...root.querySelectorAll<HTMLElement>(".bd-count")];
    const found = counts.find((count) => count.textContent === phrase);
    if (!found)
        throw new Error(
            `no count reads "${phrase}", the counts read ${JSON.stringify(counts.map((c) => c.textContent))}`,
        );
    return found;
}
