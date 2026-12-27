// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it, vi } from "vitest";
import { isWebAppLink, openShareSheet, type ShareSheetResult, shareTargets } from "../components/browse/share";

const ORIGIN = "https://app.example.com";

/** The share addresses carry the link and its text encoded, and only for links to the web app. */
describe("Sharing", () => {
    it("gives each target the encoded link and text", () => {
        const targets = shareTargets("https://app.example.com/games/42?a=1&b=2", "Tom & Jerry on Braindance", ORIGIN);
        const link = "https%3A%2F%2Fapp.example.com%2Fgames%2F42%3Fa%3D1%26b%3D2";
        expect(targets.map((target) => [target.kind, target.url])).toEqual([
            ["Email", `mailto:?subject=Tom%20%26%20Jerry%20on%20Braindance&body=${link}`],
            ["X", `https://x.com/intent/post?text=Tom%20%26%20Jerry%20on%20Braindance&url=${link}`],
            ["Bluesky", `https://bsky.app/intent/compose?text=Tom%20%26%20Jerry%20on%20Braindance%20${link}`],
            ["Reddit", `https://www.reddit.com/submit?url=${link}&title=Tom%20%26%20Jerry%20on%20Braindance`],
        ]);
    });

    it("escapes the quotes, brackets, and stars that encodeURIComponent leaves, as the Kotlin encoder did", () => {
        const [email] = shareTargets("https://app.example.com/games/1", "It's (a) *test*!", ORIGIN);
        expect(email?.url).toBe(
            "mailto:?subject=It%27s%20%28a%29%20%2Atest%2A%21&body=https%3A%2F%2Fapp.example.com%2Fgames%2F1",
        );
    });

    it("has no targets for a link outside the web app, or without an origin", () => {
        for (const url of [
            "https://evil.example/games/42",
            "https://app.example.com.evil.example/games/42",
            "https://app.example.com",
            ["java", "script:alert(1)"].join(""),
            "",
        ]) {
            expect(shareTargets(url, "Text", ORIGIN), url).toEqual([]);
            expect(isWebAppLink(url, ORIGIN), url).toBe(false);
        }
        expect(shareTargets("/games/42", "Text", "")).toEqual([]);
    });

    it("never opens the sheet for a link outside the web app", () => {
        const share = vi.fn(() => Promise.resolve());
        const results: ShareSheetResult[] = [];
        openShareSheet("https://evil.example/games/42", "Text", (result) => results.push(result), ORIGIN, share);
        expect(results).toEqual(["unavailable"]);
        expect(share).not.toHaveBeenCalled();
    });

    it("is unavailable at once when the browser has no sheet, so the page offers its own ways", () => {
        const results: ShareSheetResult[] = [];
        openShareSheet("https://app.example.com/games/42", "Text", (result) => results.push(result), ORIGIN, undefined);
        expect(results).toEqual(["unavailable"]);
    });

    it("hands the link and its text to the sheet and reports what happened", async () => {
        const answer = async (settle: () => Promise<void>) => {
            const share = vi.fn(settle);
            const results: ShareSheetResult[] = [];
            openShareSheet(
                "https://app.example.com/games/42",
                "Zelda on Braindance",
                (r) => results.push(r),
                ORIGIN,
                share,
            );
            await new Promise((resolve) => setTimeout(resolve));
            expect(share).toHaveBeenCalledWith({
                title: "Zelda on Braindance",
                url: "https://app.example.com/games/42",
            });
            return results;
        };
        expect(await answer(() => Promise.resolve())).toEqual(["shared"]);
        expect(await answer(() => Promise.reject(new DOMException("closed", "AbortError")))).toEqual(["cancelled"]);
        expect(await answer(() => Promise.reject(new DOMException("no gesture", "NotAllowedError")))).toEqual([
            "unavailable",
        ]);
    });

    it("is unavailable when the sheet throws at once, as outside a user gesture", () => {
        const results: ShareSheetResult[] = [];
        const share = () => {
            throw new TypeError("not allowed");
        };
        openShareSheet("https://app.example.com/games/42", "Text", (result) => results.push(result), ORIGIN, share);
        expect(results).toEqual(["unavailable"]);
    });
});
