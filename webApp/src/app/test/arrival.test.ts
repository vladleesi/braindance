// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { type Arrival, readArrival as read } from "../analytics/arrival";

const OWN = ["https://app.example.test", "https://api.example.test"];

/** The codes our own links use. A new one is added here and in `arrival.ts` and `docs/analytics.md` together. */
const CODES: Record<string, string[]> = {
    utm_source: [
        "youtube",
        "discord",
        "reddit",
        "x",
        "bluesky",
        "threads",
        "github",
        "habr",
        "devto",
        "medium",
        "hackernews",
        "producthunt",
        "press_kit",
        "newsletter",
        "email",
        "support",
        "sticker",
        "card",
        "android_app",
        "ios_app",
    ],
    utm_medium: ["video", "social", "email", "referral", "offline", "app"],
    utm_campaign: ["launch", "evergreen", "release_0_41", "video_anticipated_2027", "article_building_braindance"],
    utm_content: [
        "description",
        "pinned_comment",
        "qr",
        "end_screen",
        "channel",
        "announcement",
        "welcome",
        "pinned",
        "post",
        "comment",
        "sidebar",
        "bio",
        "readme",
        "release_notes",
        "about",
        "body",
        "footer",
        "author_bio",
        "button",
        "signature",
    ],
};

const NO_ARRIVAL: Arrival = { campaign: "", referrer: "" };
const readArrival = (search: string, referrer: string, ownOrigins: string[]) => read({ search, referrer, ownOrigins });

describe("What a visit arrived with", () => {
    it("keeps the four campaign names that carry one of our codes, in a fixed order", () => {
        const search =
            "?utm_content=description&utm_campaign=launch&utm_medium=video&utm_source=youtube&gclid=abc&email=a%40b.example";
        expect(readArrival(search, "", OWN).campaign).toBe(
            "utm_source=youtube&utm_medium=video&utm_campaign=launch&utm_content=description",
        );
    });

    it("lets every code of every name through, and no other", () => {
        for (const [name, codes] of Object.entries(CODES)) {
            for (const code of codes) {
                expect(readArrival(`?${name}=${code}`, "", OWN).campaign, `${name}=${code}`).toBe(`${name}=${code}`);
            }
        }
    });

    it("counts every link that is posted today with all four of its words", () => {
        const posted = [
            "utm_source=youtube&utm_medium=video&utm_campaign=launch&utm_content=description",
            "utm_source=youtube&utm_medium=video&utm_campaign=launch&utm_content=pinned_comment",
            "utm_source=youtube&utm_medium=video&utm_campaign=launch&utm_content=qr",
            "utm_source=youtube&utm_medium=video&utm_campaign=evergreen&utm_content=channel",
            "utm_source=discord&utm_medium=social&utm_campaign=evergreen&utm_content=welcome",
            "utm_source=discord&utm_medium=social&utm_campaign=release_0_41&utm_content=announcement",
            "utm_source=reddit&utm_medium=social&utm_campaign=evergreen&utm_content=sidebar",
            "utm_source=reddit&utm_medium=social&utm_campaign=launch&utm_content=post",
            "utm_source=x&utm_medium=social&utm_campaign=evergreen&utm_content=bio",
            "utm_source=x&utm_medium=social&utm_campaign=launch&utm_content=post",
            "utm_source=bluesky&utm_medium=social&utm_campaign=evergreen&utm_content=bio",
            "utm_source=threads&utm_medium=social&utm_campaign=evergreen&utm_content=bio",
            "utm_source=github&utm_medium=referral&utm_campaign=evergreen&utm_content=readme",
            "utm_source=support&utm_medium=email&utm_campaign=evergreen&utm_content=signature",
            "utm_source=sticker&utm_medium=offline&utm_campaign=evergreen&utm_content=qr",
        ];
        for (const campaign of posted) expect(readArrival(`?${campaign}`, "", OWN).campaign).toBe(campaign);
    });

    it("drops a name, a number, an email address or anything else that is not one of our codes", () => {
        const everyCode = Object.values(CODES).flat();
        const strangers = [
            "Example Person",
            "Example+Person",
            "2025550139",
            "a@b.example",
            "a/b",
            "a&b=c",
            "<script>",
            "caf%C3%A9",
            "",
            "constructor",
            "__proto__",
            "toString",
            "hasOwnProperty",
            "x".repeat(101),
            "youtube.com",
            "youtube,discord",
        ];
        for (const name of Object.keys(CODES)) {
            for (const value of strangers) {
                const arrival = readArrival(`?${name}=${encodeURIComponent(value)}`, "", OWN);
                expect(arrival.campaign, `${name}=${value}`).toBe("");
            }
            for (const code of everyCode.filter((code) => !CODES[name]?.includes(code))) {
                expect(
                    readArrival(`?${name}=${code}`, "", OWN).campaign,
                    `${name}=${code} is another name's code`,
                ).toBe("");
            }
        }
        expect(readArrival("?utm_source=y&gclid=1&fbclid=2&q=zelda&complete=1&auth_error=x", "", OWN).campaign).toBe(
            "",
        );
        expect(readArrival("?UTM_SOURCE=youtube&Utm_Medium=video", "", OWN).campaign).toBe("");
    });

    it("matches a code exactly: no capitals, no padding, no extra characters", () => {
        for (const [name, codes] of Object.entries(CODES)) {
            for (const code of codes) {
                const near = [
                    code.toUpperCase(),
                    `${code[0]?.toUpperCase()}${code.slice(1)}`,
                    `${code} `,
                    ` ${code}`,
                    `${code}x`,
                ];
                for (const value of near.filter((value) => value !== code)) {
                    expect(
                        readArrival(`?${name}=${encodeURIComponent(value)}`, "", OWN).campaign,
                        `${name}=[${value}]`,
                    ).toBe("");
                }
            }
        }
        expect(readArrival("?utm_source=%20youtube", "", OWN).campaign).toBe("");
        expect(readArrival("?utm_source=you+tube", "", OWN).campaign).toBe("");
    });

    it("drops one name at a time, so a good code beside a bad one still counts", () => {
        expect(
            readArrival("?utm_source=Example+Person&utm_medium=video&utm_campaign=2025550139", "", OWN).campaign,
        ).toBe("utm_medium=video");
        expect(
            readArrival("?utm_source=youtube&utm_medium=a%40b.example&utm_content=pinned_comment", "", OWN).campaign,
        ).toBe("utm_source=youtube&utm_content=pinned_comment");
    });

    it("never reads utm_term, whatever it holds", () => {
        for (const value of ["launch", "youtube", "video", "description", "Example Person", "2025550139", ""]) {
            expect(readArrival(`?utm_term=${encodeURIComponent(value)}`, "", OWN).campaign, value).toBe("");
        }
        expect(readArrival("?utm_source=youtube&utm_term=launch", "", OWN).campaign).toBe("utm_source=youtube");
    });

    it("takes the first of a repeated name, and nothing from a fragment", () => {
        expect(readArrival("?utm_source=youtube&utm_source=discord", "", OWN).campaign).toBe("utm_source=youtube");
        expect(readArrival("?utm_source=Example+Person&utm_source=youtube", "", OWN).campaign).toBe("");
        expect(readArrival("#utm_source=youtube", "", OWN).campaign).toBe("");
        expect(readArrival("", "", OWN)).toEqual(NO_ARRIVAL);
    });

    it("cuts the referrer to its origin", () => {
        expect(readArrival("", "https://www.youtube.com/watch?v=abc&list=x#t", OWN).referrer).toBe(
            "https://www.youtube.com",
        );
        expect(readArrival("", "http://example.org:8080/a/b?c=d", OWN).referrer).toBe("http://example.org:8080");
    });

    it("has no referrer for ourselves, the sign-in sites, or anything that is not a web address", () => {
        for (const referrer of [
            "https://app.example.test/library?x=1",
            "https://api.example.test/v1/auth/google/callback?code=secret",
            "https://accounts.google.com/o/oauth2/v2/auth?client_id=x",
            "https://appleid.apple.com/auth/authorize",
            "android-app://com.google.android.youtube",
            ["java", "script:alert(1)"].join(""),
            "data:text/html,x",
            "not an address",
            "",
        ]) {
            expect(readArrival("", referrer, OWN).referrer, referrer).toBe("");
        }
    });
});
