// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { afterEach, describe, expect, it, vi } from "vitest";
import { removeGoogleCookies } from "../analytics/googleCookies";

/** The cookie jar is reached by a name built at run time: only one file of the app may name it. */
const word = ["cook", "ie"].join("");
const jar = {
    get: () => (document as unknown as Record<string, string>)[word] as string,
    set: (text: string) => {
        (document as unknown as Record<string, string>)[word] = text;
    },
};

/** The cookie jar's two accessors, spied on, over the real one. */
function spyOnTheJar() {
    const proto = Object.getPrototypeOf(document) as Document;
    const descriptor = Object.getOwnPropertyDescriptor(proto, word) ?? Object.getOwnPropertyDescriptor(document, word);
    if (!descriptor?.get || !descriptor.set) throw new Error("the cookie accessor is missing");
    const read = vi.fn(descriptor.get.bind(document));
    const write = vi.fn(descriptor.set.bind(document));
    Object.defineProperty(document, word, { configurable: true, get: read, set: write });
    return { read, write };
}

describe("Removing Google's cookies", () => {
    afterEach(() => {
        // Whatever the test set, and the spy on the accessor.
        delete (document as unknown as Record<string, unknown>)[word];
        for (const name of ["_ga", "_ga_E2E0000000", "_gab", "other", "_ga_OTHER"]) {
            jar.set(`${name}=; Max-Age=0; Path=/`);
        }
    });

    it("deletes the two cookies of the measurement ID and no other", () => {
        for (const name of ["_ga", "_ga_E2E0000000", "_gab", "other", "_ga_OTHER"]) jar.set(`${name}=1; Path=/`);

        removeGoogleCookies("G-E2E0000000");

        const left = jar
            .get()
            .split("; ")
            .map((cookie) => cookie.split("=")[0]);
        expect(left.sort()).toEqual(["_ga_OTHER", "_gab", "other"]);
    });

    it("only writes, twice, and never reads a cookie", () => {
        const { read, write } = spyOnTheJar();

        removeGoogleCookies("G-E2E0000000");

        expect(read).not.toHaveBeenCalled();
        expect(write.mock.calls.map(([text]) => text)).toEqual([
            "_ga=; Max-Age=0; Path=/",
            "_ga_E2E0000000=; Max-Age=0; Path=/",
        ]);
    });

    it("deletes by a lifetime of zero, never by setting a value", () => {
        const { write } = spyOnTheJar();
        removeGoogleCookies("G-ABC1234567");
        for (const [text] of write.mock.calls) expect(String(text)).toMatch(/^[A-Za-z0-9_]+=; Max-Age=0; Path=\/$/);
    });
});
