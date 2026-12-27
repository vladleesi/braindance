// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";

const root = resolve(import.meta.dirname, "../../../..");
const resources = resolve(root, "webApp/src/jsMain/resources");
const raw = (file: string) => readFileSync(file, "utf8");
const words = (file: string) =>
    raw(file)
        .replace(/<[^>]*>/g, "")
        .replace(/\s+/g, " ");
const ids = (page: string) => [...page.matchAll(/\sid="([^"]+)"/g)].map((match) => match[1]);

const termsHtml = raw(resolve(resources, "terms/index.html"));
const privacyHtml = raw(resolve(resources, "privacy/index.html"));
const terms = words(resolve(resources, "terms/index.html"));
const privacy = words(resolve(resources, "privacy/index.html"));
const services = words(resolve(resources, "privacy/services/index.html"));

/** The commits that mark where each license of the repository starts and ends. LICENSE and the README say the same. */
const LICENSE_COMMITS = [
    "85016ff468d5d0fe912fd020b59815de069efd07",
    "de511481b69c583ba1513c4a40a0f84c25df5d19",
    "89f512ba7609043e6e426d4ce798c9af9bd3ec93",
    "2691a48c2c74efb26ee3ef3f3b6fb832074c41bb",
    "56df76993638a9e78d83aae4afeff59fd1684ba3",
];

describe("The Terms of Use", () => {
    it("describe the library, the lists and sharing that exist, not tracking in development", () => {
        expect(terms).toContain("With an account you can also keep a library and lists, and share them if you choose.");
        expect(terms).toContain(
            "Con una cuenta también puedes tener una biblioteca y listas, y compartirlas si quieres.",
        );
        expect(terms).not.toMatch(/in development|en desarrollo/);
    });

    it("say what sharing means, in both languages, and how to report or ask for a review", () => {
        for (const sentence of [
            "Your library, lists and profile are private until you choose to share them.",
            "You allow Braindance to store it, and to show it to other people while you share it.",
            "I may hide or remove content, or restrict an account",
            "email support@braindancegg.com with the link and the reason.",
            "These sharing rules apply now to accounts created after they were posted, and from January 9, 2027 to earlier accounts.",
            "Tu biblioteca, tus listas y tu perfil son privados hasta que decidas compartirlos.",
            "Permites que Braindance lo guarde y que lo muestre a otras personas mientras lo compartas.",
            "Puedo ocultar o retirar contenido, o restringir una cuenta",
            "escríbeme a support@braindancegg.com con el enlace y el motivo.",
            "desde el 9 de enero de 2027 a las anteriores.",
        ]) {
            expect(terms, sentence).toContain(sentence);
        }
        expect(termsHtml).toContain("<h2>What you share</h2>");
    });

    it("keep the licenses of older versions without saying which ones", () => {
        expect(terms).toContain("Older versions keep the licenses they were published with.");
        expect(terms).toContain("Las versiones anteriores conservan las licencias con las que se publicaron.");
        expect(terms).not.toMatch(/0\.40\.1|Mozilla Public License/);
        expect(terms).toContain("You keep your rights under applicable consumer law.");
        expect(terms).toContain("Conservas tus derechos como consumidor.");
    });
});

describe("The privacy policy", () => {
    it("names both ways to delete an account, in both languages, and links the section that handles requests", () => {
        expect(privacy).toContain("There are two ways to delete your account.");
        expect(privacy).toContain(
            "In the app or on the web, open Settings, then Sign-in and security, and choose Delete account.",
        );
        expect(privacy).toContain("signing in again in that time cancels the deletion.");
        expect(privacy).toContain("signing in does not cancel your request. An erased account cannot be brought back.");
        expect(privacy).toContain("that starts a new, empty account.");
        expect(privacy).toContain("Puedes borrar tu cuenta de dos formas.");
        expect(privacy).toContain("entrar no cancela la solicitud y una cuenta borrada no se puede recuperar.");
        expect(privacyHtml).toContain('<a href="#privacy-rights">Contact and privacy rights</a>');
        expect(ids(privacyHtml)).toContain("privacy-rights");
    });

    it("keep every anchor the pages link to, and no id twice", () => {
        for (const page of [termsHtml, privacyHtml]) {
            const own = ids(page);
            expect(new Set(own).size, "an id is used twice").toBe(own.length);
            for (const [, anchor] of page.matchAll(/href="#([^"]+)"/g)) {
                expect(own, `#${anchor}`).toContain(anchor);
            }
        }
        expect(ids(privacyHtml)).toEqual(expect.arrayContaining(["delete-account", "aviso", "cookie-settings"]));
        expect(termsHtml).toContain('href="/privacy/#aviso"');
    });

    it("say how long a username stays held, for a rename and for an erased account", () => {
        expect(privacy).toContain(
            "A username you change stays reserved for you for 30 days, so nobody else can take it.",
        );
        expect(privacy).toContain(
            "After an account is erased, nobody can take its username for 30 days, the same person included.",
        );
    });

    it("link Google's page on how it uses data from sites that use its services", () => {
        expect(privacyHtml).toContain('<a href="https://policies.google.com/technologies/partner-sites">');
    });

    it("say that About shows the picture of the channel's newest video, and that it reaches Google like a trailer's", () => {
        expect(privacy).toContain(
            "Braindance uses YouTube API Services for trailers. The About page also shows the picture of the newest video on Braindance’s YouTube channel. Loading a thumbnail sends Google your IP address and the image URL.",
        );
        expect(services).toContain(
            "YouTube delivers trailer thumbnails and videos, and the picture of the newest Braindance video on the About page. These requests include your IP address.",
        );
    });
});

describe("The license, as the repository states it", () => {
    const license = readFileSync(resolve(root, "LICENSE"), "utf8").replace(/\s+/g, " ");
    const readme = readFileSync(resolve(root, "README.md"), "utf8").replace(/\s+/g, " ");

    it("names the same five commits in LICENSE and in the README", () => {
        for (const commit of LICENSE_COMMITS) {
            expect(license, `LICENSE ${commit}`).toContain(commit);
            expect(readme, `README ${commit}`).toContain(commit);
        }
        expect(readme).toContain("[All rights reserved](LICENSE)");
    });

    it("says that older versions keep their own licenses on every page that mentions them", () => {
        const about = readFileSync(resolve(root, "webApp/src/app/pages/AboutPage.tsx"), "utf8").replace(/\s+/g, " ");
        expect(about).toContain("Older versions keep the licenses they were published with.");
        expect(about).not.toContain("0.40.1");
    });
});
