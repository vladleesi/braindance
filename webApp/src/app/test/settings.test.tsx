// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, cleanup, fireEvent, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import {
    ErrorKind,
    FormFieldKey,
    FormProblemKey,
    FormSaveKind,
    ProfileSettingsPhase,
    type ProfileSettingsView,
    ProfileSwitchKey,
    SwitchMessageKey,
} from "braindance";
import { describe, expect, it } from "vitest";
import { settingsStrings } from "../components/settings/settingsStrings";
import { strings } from "../strings";
import { type FakeApp, fakeApp, sessionView } from "../testing/fakes";
import { media } from "../testing/media";
import { profileSettingsView, switchView } from "../testing/profileFakes";
import { renderApp } from "../testing/render";

const ada = { signedIn: true, label: "Ada" };

function signedIn(overrides: Parameters<typeof sessionView>[0] = {}): FakeApp {
    const fake = fakeApp();
    fake.session.set(sessionView({ ...ada, ...overrides }));
    return fake;
}

function main() {
    return within(screen.getByRole("main"));
}

function nav() {
    return within(screen.getByRole("navigation", { name: settingsStrings.sections }));
}

describe("Settings addresses on a computer", () => {
    it("opens Public profile for /settings and for /profile, the address rewritten in place", async () => {
        for (const path of ["/settings", "/profile"]) {
            await renderApp(path, signedIn());
            expect(window.location.pathname).toBe("/settings");
            expect(screen.getByRole("heading", { level: 1, name: strings.pages.Settings })).toBeTruthy();
            expect(main().getByRole("heading", { level: 2, name: settingsStrings.publicProfile })).toBeTruthy();
            expect(nav().getByRole("link", { name: settingsStrings.publicProfile }).getAttribute("aria-current")).toBe(
                "page",
            );
            await waitFor(() => expect(document.title).toBe(`${settingsStrings.publicProfile}${strings.titleSuffix}`));
            cleanup();
        }
    });

    it("opens Sign-in and security for /settings/security and for /account", async () => {
        for (const path of ["/settings/security", "/account"]) {
            await renderApp(path, signedIn());
            expect(window.location.pathname).toBe("/settings/security");
            expect(await main().findByRole("heading", { level: 2, name: settingsStrings.security })).toBeTruthy();
            expect(nav().getByRole("link", { name: settingsStrings.security }).getAttribute("aria-current")).toBe(
                "page",
            );
            cleanup();
        }
    });

    it("rewrites /account and /profile in place of their history entry, so Back never reaches them", async () => {
        for (const [path, now] of [
            ["/account?x=1", "/settings/security?x=1"],
            ["/profile", "/settings"],
        ] as const) {
            const before = window.history.length;
            await renderApp(path, signedIn());
            expect(window.location.pathname + window.location.search).toBe(now);
            expect(window.history.length, path).toBe(before);
            cleanup();
        }
    });

    it("opens Appearance for /settings/appearance, with the three themes as radios", async () => {
        const fake = signedIn();
        await renderApp("/settings/appearance", fake);
        const group = main().getByRole("radiogroup", { name: settingsStrings.appearance });
        expect(within(group).getAllByRole("radio")).toHaveLength(3);
        expect(group.querySelectorAll(".bd-theme-card.is-checked")).toHaveLength(1);

        await userEvent.click(within(group).getByRole("radio", { name: strings.themeLight }));

        expect(fake.choose).toHaveBeenCalledTimes(1);
        expect(group.querySelector(".bd-theme-card.is-checked")?.textContent).toBe(strings.themeLight);
    });

    it("holds Appearance's heading and theme cards in one close section, unlike the other parts", async () => {
        const fake = signedIn();
        await renderApp("/settings/appearance", fake);
        const section = main().getByRole("radiogroup", { name: settingsStrings.appearance }).closest("section");
        expect(section?.className).toBe("bd-settings__section");
        expect(section?.querySelector("h2")?.textContent).toBe(settingsStrings.appearance);
        cleanup();

        await renderApp("/settings/profile", fake);
        expect(screen.getByRole("main").querySelector(".bd-settings__section")).toBeNull();
    });

    it("has one h1 on every part, and lists the three parts in the side column", async () => {
        for (const path of ["/settings/profile", "/settings/appearance"]) {
            await renderApp(path, signedIn());
            expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
            expect(
                nav()
                    .getAllByRole("link")
                    .map((link) => link.textContent),
            ).toEqual([settingsStrings.publicProfile, settingsStrings.security, settingsStrings.appearance]);
            cleanup();
        }
    });
});

describe("Settings for a guest", () => {
    it("shows only Appearance, under the invitation to sign in, for /settings and /settings/appearance", async () => {
        for (const path of ["/settings", "/settings/appearance"]) {
            await renderApp(path);
            expect(
                nav()
                    .getAllByRole("link")
                    .map((link) => link.textContent),
            ).toEqual([settingsStrings.appearance]);
            expect(main().getByRole("heading", { level: 2, name: strings.guest })).toBeTruthy();
            expect(main().getByText(settingsStrings.guestDescription)).toBeTruthy();
            expect(main().getByRole("link", { name: strings.signIn }).getAttribute("href")).toBe("/sign-in");
            expect(main().getByRole("radiogroup", { name: settingsStrings.appearance })).toBeTruthy();
            cleanup();
        }
    });

    it.each(["/settings/profile", "/settings/security", "/profile", "/account"])(
        "sends %s to /settings in place of that address, and shows nothing of an account",
        async (path) => {
            const before = window.history.length;
            await renderApp(path);
            await waitFor(() => expect(window.location.pathname).toBe("/settings"));
            expect(window.history.length).toBe(before);
            expect(main().getByRole("radiogroup", { name: settingsStrings.appearance })).toBeTruthy();
            expect(main().queryByText(settingsStrings.publicProfile)).toBeNull();
            expect(main().queryByText(settingsStrings.security)).toBeNull();
        },
    );
});

describe("Public profile", () => {
    async function open(seed: Partial<Record<keyof ProfileSettingsView, unknown>> = {}) {
        const fake = signedIn();
        fake.profileSeed.view = profileSettingsView(seed);
        await renderApp("/settings/profile", fake);
        return fake;
    }
    const field = (label: string) => main().getByLabelText(label) as HTMLInputElement;

    it("shows what is saved, the photo note, and the switches as Kotlin says", async () => {
        await open({
            displayName: "Yellow Comet",
            handle: "yellowcomet",
            bio: "Long RPGs",
            publicProfile: switchView(true),
        });
        expect(field(settingsStrings.profile.displayName).value).toBe("Yellow Comet");
        expect(field(settingsStrings.profile.username).value).toBe("yellowcomet");
        expect(main().getByText(settingsStrings.profile.photoSoon)).toBeTruthy();
        expect(
            main().getByRole("switch", { name: settingsStrings.profile.publicProfile }).getAttribute("aria-checked"),
        ).toBe("true");
        expect(
            main().getByRole("switch", { name: settingsStrings.profile.showGames }).getAttribute("aria-checked"),
        ).toBe("false");
    });

    it("names every switch and ties it to what it does", async () => {
        await open();
        for (const name of [
            settingsStrings.profile.publicProfile,
            settingsStrings.profile.showGames,
            settingsStrings.profile.showWishlist,
        ]) {
            const control = main().getByRole("switch", { name });
            const described = (control.getAttribute("aria-describedby") ?? "").split(" ")[0] ?? "";
            expect(document.getElementById(described)?.textContent).toBeTruthy();
        }
        expect(
            main()
                .getByRole("link", { name: new RegExp(settingsStrings.profile.manageInLibrary) })
                .getAttribute("href"),
        ).toBe("/library/lists");
    });

    it("counts each field against Kotlin's limit and never cuts what is typed", async () => {
        await open();
        const name = field(settingsStrings.profile.displayName);
        const bio = main().getByLabelText(settingsStrings.profile.bio) as HTMLTextAreaElement;
        const handle = field(settingsStrings.profile.username);
        // The backend counts after NFC, so the name and the bio have no maxlength: it could cut text it accepts.
        expect([name.maxLength, bio.maxLength, handle.maxLength]).toEqual([-1, -1, 30]);
        expect(main().getByText("0 / 40")).toBeTruthy();

        await userEvent.type(name, "Yellow Comet");
        await userEvent.type(bio, "Long RPGs");
        await userEvent.type(handle, "yellowcomet");

        expect(main().getByText("12 / 40")).toBeTruthy();
        expect(main().getByText("9 / 160")).toBeTruthy();
        expect(main().getByText(`Your link: ${window.location.host}/u/yellowcomet`)).toBeTruthy();
    });

    it("counts a name and a bio as the backend does, after normalization and folding blank lines", async () => {
        await open();
        const name = field(settingsStrings.profile.displayName);
        const bio = main().getByLabelText(settingsStrings.profile.bio) as HTMLTextAreaElement;
        // 21 letters each typed as e and a combining accent: 42 as typed, 21 to the backend.
        fireEvent.change(name, { target: { value: "e\u0301".repeat(21) } });
        expect((name as HTMLInputElement).value).toHaveLength(42);
        expect(main().getByText("21 / 40")).toBeTruthy();
        // 158 letters and a run of blank lines the backend folds to one blank line: 160 to it, 2000 as typed.
        fireEvent.change(bio, { target: { value: `${"a".repeat(79)}${"\n".repeat(1999)}${"b".repeat(79)}` } });
        expect(bio.value.length).toBeGreaterThan(2000);
        expect(main().getByText("160 / 160")).toBeTruthy();
    });

    it("sends what the form holds to Kotlin on Save, and Discard goes back to what is saved without a request", async () => {
        const fake = await open({ displayName: "Yellow", handle: "yellowcomet" });
        const name = field(settingsStrings.profile.displayName);
        await userEvent.type(name, " Comet");

        await userEvent.click(main().getByRole("button", { name: settingsStrings.profile.save }));
        expect(fake.profileSettings[0]?.save).toHaveBeenCalledWith("Yellow Comet", "yellowcomet", "");

        await userEvent.click(main().getByRole("button", { name: settingsStrings.profile.discard }));
        expect(name.value).toBe("Yellow");
        expect(fake.profileSettings[0]?.save).toHaveBeenCalledTimes(1);
    });

    it("links to the profile others see, as View profile on a computer and View on a phone, once there is a username", async () => {
        await open({ handle: "yellowcomet" });
        const link = main().getByRole("link", { name: settingsStrings.viewProfile });
        expect(link.getAttribute("href")).toBe("/u/yellowcomet");
        expect(link.textContent).toBe(settingsStrings.viewProfile);
        cleanup();

        media.desktop = false;
        await open({ handle: "yellowcomet" });
        const short = screen.getByRole("link", { name: settingsStrings.viewProfile });
        expect(short.textContent).toBe(settingsStrings.view);
        expect(short.getAttribute("href")).toBe("/u/yellowcomet");
        cleanup();

        media.desktop = true;
        await open({ handle: "" });
        expect(screen.queryByRole("link", { name: settingsStrings.viewProfile })).toBeNull();
    });

    it("starts the form over when another account is read, so a Save never sends what was typed for the one before", async () => {
        const fake = await open({ displayName: "Ann", handle: "ann_plays", bio: "Ann's bio" });
        await userEvent.type(field(settingsStrings.profile.displayName), " Typed");
        expect(field(settingsStrings.profile.displayName).value).toBe("Ann Typed");

        act(() =>
            fake.profileSettings[0]?.state.set(
                profileSettingsView({ displayName: "Bob", handle: "bob_plays", bio: "", account: 1 }),
            ),
        );

        await waitFor(() => expect(field(settingsStrings.profile.displayName).value).toBe("Bob"));
        expect(field(settingsStrings.profile.username).value).toBe("bob_plays");
        expect(field(settingsStrings.profile.bio).value).toBe("");
        await userEvent.click(main().getByRole("button", { name: settingsStrings.profile.save }));
        const sent = fake.profileSettings[0]?.save.mock.calls ?? [];
        expect(JSON.stringify(sent)).not.toContain("Ann");
    });

    it("is read-only and says Saving while it saves, and says Saved once", async () => {
        const fake = await open({ handle: "yellowcomet" });
        const screen0 = fake.profileSettings[0];
        act(() => screen0?.state.set(profileSettingsView({ handle: "yellowcomet", save: FormSaveKind.Saving })));
        expect(field(settingsStrings.profile.displayName).readOnly).toBe(true);
        expect(main().getByRole("button", { name: settingsStrings.profile.saving })).toBeTruthy();

        act(() =>
            screen0?.state.set(
                profileSettingsView({
                    handle: "yellowcomet",
                    displayName: "Comet",
                    save: FormSaveKind.Saved,
                    saveCount: 1,
                }),
            ),
        );
        await waitFor(() => expect(field(settingsStrings.profile.displayName).value).toBe("Comet"));
        expect(main().getByRole("status", { hidden: true }).textContent).toContain(settingsStrings.profile.saved);
    });

    it("shows a refused username under it and moves focus there, keeping what was typed", async () => {
        const fake = await open({ handle: "yellowcomet" });
        const handle = field(settingsStrings.profile.username);
        await userEvent.clear(handle);
        await userEvent.type(handle, "taken_name");
        // Focus is elsewhere when the refusal arrives, so it is the page that moves it.
        await userEvent.click(field(settingsStrings.profile.displayName));
        expect(document.activeElement).not.toBe(handle);
        act(() =>
            fake.profileSettings[0]?.state.set(
                profileSettingsView({
                    handle: "yellowcomet",
                    save: FormSaveKind.Failed,
                    problem: { problem: FormProblemKey.UsernameTaken, field: FormFieldKey.Username },
                }),
            ),
        );
        await waitFor(() => expect(document.activeElement).toBe(handle));
        expect(main().getByText(settingsStrings.profile.problems.UsernameTaken)).toBeTruthy();
        expect(handle.value).toBe("taken_name");
        expect(handle.getAttribute("aria-invalid")).toBe("true");
    });

    it("asks Kotlin to flip a switch, and shows a refusal under it with focus on Username", async () => {
        const fake = await open();
        await userEvent.click(main().getByRole("switch", { name: settingsStrings.profile.showWishlist }));
        expect(fake.profileSettings[0]?.setSwitch).toHaveBeenCalledWith(ProfileSwitchKey.Wishlist, true);

        act(() =>
            fake.profileSettings[0]?.state.set(
                profileSettingsView({
                    publicProfile: switchView(false, { message: SwitchMessageKey.UsernameRequired }),
                }),
            ),
        );
        expect(await main().findByText(settingsStrings.profile.switchMessages.UsernameRequired)).toBeTruthy();
        await waitFor(() => expect(document.activeElement).toBe(field(settingsStrings.profile.username)));
    });

    it("offers Try again when the settings could not be read, and shows nothing of a profile meanwhile", async () => {
        const fake = await open({ phase: ProfileSettingsPhase.Failed, error: ErrorKind.Network });
        await userEvent.click(main().getByRole("button", { name: strings.tryAgain }));
        expect(fake.profileSettings[0]?.retry).toHaveBeenCalled();
        expect(main().queryByLabelText(settingsStrings.profile.displayName)).toBeNull();
    });
});

describe("Settings when the account ends", () => {
    it("drops what was typed into Public profile at once, and the next account finds the form empty", async () => {
        const fake = signedIn();
        await renderApp("/settings/profile", fake);
        await userEvent.type(main().getByLabelText(settingsStrings.profile.displayName), "Ada Lovelace");
        await userEvent.type(main().getByLabelText(settingsStrings.profile.bio), "Only for Ada");

        act(() => fake.session.set(sessionView()));

        await waitFor(() => expect(window.location.pathname).toBe("/settings"));
        expect(document.body.textContent).not.toContain("Ada Lovelace");
        expect(document.body.textContent).not.toContain("Only for Ada");
        expect(main().queryByLabelText(settingsStrings.profile.displayName)).toBeNull();

        // Another account's Settings starts with an empty form, since nothing was kept.
        cleanup();
        await renderApp("/settings/profile", signedIn({ label: "Grace" }));
        expect((main().getByLabelText(settingsStrings.profile.displayName) as HTMLInputElement).value).toBe("");
        expect((main().getByLabelText(settingsStrings.profile.bio) as HTMLTextAreaElement).value).toBe("");
    });
});

describe("Settings on a phone", () => {
    it("opens the list of parts for /settings and /settings/appearance, with Back, and keeps the bottom bar", async () => {
        media.desktop = false;
        for (const path of ["/settings", "/settings/appearance"]) {
            await renderApp(path, signedIn());
            expect(screen.getByRole("heading", { level: 1, name: strings.pages.Settings })).toBeTruthy();
            expect(screen.getByRole("link", { name: strings.back })).toBeTruthy();
            expect(screen.getByRole("navigation", { name: strings.mainNavigation })).toBeTruthy();
            expect(
                main()
                    .getByRole("link", { name: new RegExp(settingsStrings.publicProfile) })
                    .getAttribute("href"),
            ).toBe("/settings/profile");
            expect(
                main()
                    .getByRole("link", { name: new RegExp(settingsStrings.security) })
                    .getAttribute("href"),
            ).toBe("/settings/security");
            cleanup();
        }
    });

    it("opens a part as a page of its own, titled by the part, with the bottom bar and no tab marked", async () => {
        media.desktop = false;
        await renderApp("/settings/profile", signedIn());

        expect(screen.getByRole("heading", { level: 1, name: settingsStrings.publicProfile })).toBeTruthy();
        const bar = screen.getByRole("navigation", { name: strings.mainNavigation });
        expect(bar.querySelector("[aria-current]")).toBeNull();
        expect(screen.queryByRole("navigation", { name: settingsStrings.sections })).toBeNull();
    });

    it("tags What's new as New until this version's notes are opened, and again after an update", async () => {
        media.desktop = false;
        const fake = signedIn();
        await renderApp("/settings", fake);
        const row = () => main().getByRole("link", { name: new RegExp(strings.whatsNew) });
        expect(row().querySelector(".bd-tag--yellow")?.textContent).toBe(strings.newTag);
        expect(row().textContent).toContain(`, ${strings.newRelease}`);
        // The tag stands after the version and before the arrow, as WebMSettings draws it.
        expect(row().querySelector(".bd-settings__link-detail")?.textContent).toBe(fake.app.build.version);
        act(() => fake.changelogSeen.set(fake.app.build.version));
        expect(row().querySelector(".bd-tag--yellow")).toBeNull();
        act(() => fake.changelogSeen.set("0.38.0"));
        expect(row().querySelector(".bd-tag--yellow")).not.toBeNull();
    });

    it("shows the person and the way to their profile, the parts, the theme, About, Community, Sign out, and the version", async () => {
        media.desktop = false;
        const fake = signedIn();
        await renderApp("/settings", fake);

        const account = main().getByRole("link", { name: new RegExp(settingsStrings.viewYourProfile) });
        expect(account.getAttribute("href")).toBe("/settings/profile");
        expect(account.textContent).toContain("Ada");
        expect(account.querySelector(".bd-settings__avatar")?.textContent).toBe("A");
        expect(main().getByRole("radiogroup", { name: strings.theme })).toBeTruthy();
        expect(main().getByRole("link", { name: strings.aboutBraindance }).getAttribute("href")).toBe("/about");
        expect(
            main()
                .getByRole("link", { name: new RegExp(strings.whatsNew) })
                .getAttribute("href"),
        ).toBe("/changelog");
        expect(main().getByRole("link", { name: strings.roadmap }).getAttribute("href")).toBe("/roadmap");
        for (const [name, href] of [
            [strings.contactSupport, fake.app.links.supportMail],
            [strings.privacyPolicy, fake.app.links.privacyPolicy],
            [strings.termsOfUse, fake.app.links.terms],
            [strings.licenses, fake.app.links.licenses],
            [strings.youtube, fake.app.links.youtube],
            [strings.discord, fake.app.links.discord],
        ] as const) {
            expect(
                main()
                    .getByRole("link", { name: new RegExp(name) })
                    .getAttribute("href"),
            ).toBe(href);
        }
        expect(main().getByText(`${strings.version("0.39.0")} · ${strings.inDevelopment}`)).toBeTruthy();
        expect(screen.queryByRole("contentinfo")).toBeNull();
        expect(main().getByRole("button", { name: strings.signOut })).toBeTruthy();
    });

    it("signs out through Kotlin once, shows busy, and moves focus to Sign in after", async () => {
        media.desktop = false;
        const fake = signedIn();
        await renderApp("/settings", fake);

        await userEvent.dblClick(main().getByRole("button", { name: strings.signOut }));
        expect(fake.signOut).toHaveBeenCalledTimes(1);
        act(() => fake.session.set(sessionView({ ...ada, signingOut: true })));
        expect(main().getByRole("button", { name: strings.signOut }).getAttribute("aria-busy")).toBe("true");

        act(() => fake.session.set(sessionView()));

        const link = main().getByRole("link", { name: strings.signIn });
        expect(document.activeElement).toBe(link);
        expect(window.location.pathname).toBe("/settings");
        expect(main().queryByRole("button", { name: strings.signOut })).toBeNull();
    });

    it("leaves the focus alone when someone else ends the session", async () => {
        media.desktop = false;
        const fake = signedIn();
        await renderApp("/settings", fake);

        act(() => fake.session.set(sessionView()));

        expect(document.activeElement).not.toBe(main().getByRole("link", { name: strings.signIn }));
    });

    it("shows a guest the invitation first and only the theme of the parts, with About and Community", async () => {
        media.desktop = false;
        await renderApp("/settings");

        expect(main().getByRole("heading", { level: 2, name: strings.guest })).toBeTruthy();
        expect(main().queryByText(settingsStrings.publicProfile)).toBeNull();
        expect(main().queryByRole("button", { name: strings.signOut })).toBeNull();
        expect(main().getByRole("link", { name: strings.aboutBraindance })).toBeTruthy();
        expect(main().getByRole("radiogroup", { name: strings.theme })).toBeTruthy();
    });

    it("keeps the data credits out of Settings, since the footer holds them on a computer", async () => {
        await renderApp("/settings/appearance", signedIn());
        expect(
            within(screen.getByRole("contentinfo")).getByRole("link", { name: new RegExp(strings.igdb) }),
        ).toBeTruthy();
    });
});

describe("The footer and the phone's Settings link", () => {
    it("has no theme switch, since Settings and the account menu hold it", async () => {
        await renderApp("/");
        expect(within(screen.getByRole("contentinfo")).queryByRole("radiogroup")).toBeNull();
    });

    it("opens Settings from the phone's top bar", async () => {
        media.desktop = false;
        await renderApp("/");
        expect(screen.getByRole("link", { name: strings.settings }).getAttribute("href")).toBe("/settings");
    });
});
