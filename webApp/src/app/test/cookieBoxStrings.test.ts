// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { type BraindanceWeb, startBraindance, WebConfig } from "braindance";
import { beforeAll, describe, expect, it } from "vitest";
import { COOKIE_LIFE_MONTHS, COOKIE_LIFE_SECONDS } from "../analytics/cookieLife";
import { cookieBoxStrings as words } from "../components/cookies/cookieBoxStrings";
import { strings } from "../strings";

const resources = resolve(import.meta.dirname, "../../jsMain/resources");
const text = (file: string) =>
    readFileSync(resolve(resources, file), "utf8")
        .replace(/<[^>]*>/g, "")
        .replace(/\s+/g, " ");
const privacy = text("privacy/index.html");
const services = text("privacy/services/index.html");

let app: BraindanceWeb;
beforeAll(() => {
    app = startBraindance(new WebConfig("", "", false, "0.41.0", null, false));
});

describe("The words of the cookie box, the code and the privacy policy", () => {
    it("say the same cookie life, and the code sets that life in seconds", () => {
        expect(COOKIE_LIFE_MONTHS).toBe(13);
        expect(`${words.storesAfter}`).toContain(`Kept up to ${COOKIE_LIFE_MONTHS} months.`);
        expect(privacy).toContain(`last up to ${COOKIE_LIFE_MONTHS} months`);
        expect(privacy).toContain("durante un máximo de 13 meses");
        const days = COOKIE_LIFE_SECONDS / 86_400;
        expect(Number.isInteger(days)).toBe(true);
        expect(days, "within 13 calendar months").toBeGreaterThanOrEqual(COOKIE_LIFE_MONTHS * 30);
        expect(days).toBeLessThanOrEqual(COOKIE_LIFE_MONTHS * 31);
        expect(days, "a browser keeps a cookie at most 400 days").toBeLessThanOrEqual(400);
    });

    it("say when the question comes again, as the shared rule has it", () => {
        const { denyLastsMonths: no, allowLastsMonths: yes } = app.analytics;
        expect(privacy).toContain(`asks again ${no} months after No thanks and ${yes} months after Allow analytics`);
        expect(privacy).toContain(`a los ${no} meses de un «No thanks» y a los ${yes} de un «Allow analytics»`);
    });

    it("use the one name for the box, the footer link, Settings' row, and the policy", () => {
        expect(strings.cookieSettings).toBe("Cookie settings");
        expect(words.strapSettings).toBe(strings.cookieSettings);
        expect(words.changeAnyTime).toContain(strings.cookieSettings);
        expect(privacy).toContain(`under ${strings.cookieSettings}`);
    });

    it("name the buttons the policy says delete the cookies and stop the counting", () => {
        for (const label of [words.noThanks, words.turnOff, words.undo, words.allow]) {
            expect(privacy, label).toContain(label);
        }
    });

    it("list Google Analytics and Sentry on the services page, and the stored answer in the policy", () => {
        expect(services).toContain("Google Analytics counts visits to the web app for people who allow it");
        expect(services).toContain("Sentry receives error reports from the web app");
        expect(privacy).toContain("whether you let Braindance count your visits and the day you chose");
        expect(privacy).toContain("Counting visits on the web");
        expect(privacy).toContain("Error reports on the web");
    });

    it("keep the lines that must stay true next to what the code sends and stores", () => {
        // The events the shared code sends are sign-ins, searches by result count, added games and lists, finished
        // imports, what is shared or made public, and the links that leave the site.
        expect(words.showsText).toBe(
            "Pages opened, searches, sign-ins, games and lists added, how big an import was and where it came from, " +
                "what you share or make public, links you open, the link or video that brought you, your country " +
                "and kind of device, and whether you come back.",
        );
        expect(words.doesNotText).toContain("Send the words you search for");
        expect(words.doesNotText).toContain("link visits to your account");
        expect(words.doesNotText).toContain("show ads");
        expect(words.settingsText).toContain("theme, grid or list view");
        expect(words.signInText).toBe("A secure cookie that scripts cannot read, if you have an account.");
    });
});
