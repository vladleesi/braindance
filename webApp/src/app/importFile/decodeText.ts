// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { Problem } from "./messages";

/** What files of other kinds start with: a ZIP, which every new Office file is, a PDF, and an old Office file. */
const OTHER_KINDS = [
    [0x50, 0x4b, 0x03, 0x04],
    [0x50, 0x4b, 0x05, 0x06],
    [0x25, 0x50, 0x44, 0x46],
    [0xd0, 0xcf, 0x11, 0xe0],
];

const startsWith = (bytes: Uint8Array, start: number[]) => start.every((byte, at) => bytes[at] === byte);

function decode(bytes: Uint8Array): string | null {
    const marked = startsWith(bytes, [0xff, 0xfe])
        ? "utf-16le"
        : startsWith(bytes, [0xfe, 0xff])
          ? "utf-16be"
          : startsWith(bytes, [0xef, 0xbb, 0xbf])
            ? "utf-8"
            : null;
    try {
        return new TextDecoder(marked ?? "utf-8", { fatal: true }).decode(bytes);
    } catch {
        // A file with a mark says what it is, so a broken one is not read as something else.
        return marked ? null : new TextDecoder("windows-1252").decode(bytes);
    }
}

/**
 * The text of a file by what it holds, whatever its name says: by its mark, then as strict UTF-8, then as
 * Windows-1252. A problem when it is another kind of file, has nothing in it, or cannot be decoded.
 */
export function decodeText(bytes: Uint8Array): { text: string } | { problem: Problem } {
    if (OTHER_KINDS.some((start) => startsWith(bytes, start))) return { problem: { code: "type" } };
    const utf16 = startsWith(bytes, [0xff, 0xfe]) || startsWith(bytes, [0xfe, 0xff]);
    if (!utf16 && bytes.includes(0)) return { problem: { code: "type" } };
    const text = decode(bytes);
    if (text === null) return { problem: { code: "unreadable" } };
    const first = text.search(/\S/);
    if (first < 0) return { problem: { code: "empty" } };
    // A web page or an XML file.
    if (text[first] === "<") return { problem: { code: "type" } };
    return { text };
}
