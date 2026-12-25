// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { describe, expect, it } from "vitest";
import { NO_LANDING, readLanding } from "../analytics/landing";

const OWN = ["https://app.example.test", "https://api.example.test"];

describe("What a visit arrived with", () => {
    it("keeps the five campaign names with an allowed value, in a fixed order", () => {
        const search =
            "?utm_term=t&utm_content=c&utm_campaign=launch&utm_medium=video&utm_source=youtube&gclid=abc&email=a%40b.example";
        expect(readLanding(search, "", OWN).campaign).toBe(
            "utm_source=youtube&utm_medium=video&utm_campaign=launch&utm_content=c&utm_term=t",
        );
    });

    it("drops a value that could be an email address or is too long, and every other name", () => {
        const long = "x".repeat(101);
        for (const value of ["a@b.example", "", "a/b", "a&b=c", "<script>", "a#b", "caf%C3%A9", long]) {
            const landing = readLanding(`?utm_source=${encodeURIComponent(value)}`, "", OWN);
            expect(landing.campaign, value).toBe("");
        }
        expect(readLanding("?utm_source=y&gclid=1&fbclid=2&q=zelda&complete=1&auth_error=x", "", OWN).campaign).toBe(
            "utm_source=y",
        );
        expect(readLanding(`?utm_source=${"x".repeat(100)}`, "", OWN).campaign).toBe(`utm_source=${"x".repeat(100)}`);
        expect(readLanding("?utm_source=you+tube%20video&utm_medium=a.b_c~d-e", "", OWN).campaign).toBe(
            "utm_source=you+tube+video&utm_medium=a.b_c%7Ed-e",
        );
    });

    it("takes the first of a repeated name, and nothing from a fragment", () => {
        expect(readLanding("?utm_source=one&utm_source=two", "", OWN).campaign).toBe("utm_source=one");
        expect(readLanding("#utm_source=hidden", "", OWN).campaign).toBe("");
        expect(readLanding("", "", OWN)).toEqual(NO_LANDING);
    });

    it("cuts the referrer to its origin", () => {
        expect(readLanding("", "https://www.youtube.com/watch?v=abc&list=x#t", OWN).referrer).toBe(
            "https://www.youtube.com",
        );
        expect(readLanding("", "http://example.org:8080/a/b?c=d", OWN).referrer).toBe("http://example.org:8080");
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
            expect(readLanding("", referrer, OWN).referrer, referrer).toBe("");
        }
    });
});
