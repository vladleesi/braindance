// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, cleanup, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { ErrorKind, LibrarySortKey, LoadStatus, MoreKind, UserListPhase, UserPhase } from "braindance";
import { describe, expect, it } from "vitest";
import { shareStrings } from "../components/browse/share";
import { userStrings } from "../components/profile/userStrings";
import { strings } from "../strings";
import { getCount } from "../testing/counts";
import { fakeApp, sessionView } from "../testing/fakes";
import { media } from "../testing/media";
import { USER_LIST_ID, userCard, userListCard, userListResults, userResults, userView } from "../testing/profileFakes";
import { nextPopState, renderApp } from "../testing/render";

function main() {
    return within(screen.getByRole("main"));
}

async function open(path: string, view = userView(), signedIn = false) {
    const fake = fakeApp();
    if (signedIn) fake.session.set(sessionView({ signedIn: true, label: "Yellow Comet" }));
    fake.profileSeed.user = view;
    await renderApp(path, fake);
    return fake;
}

describe("A public profile", () => {
    it("shows the name as the one heading, the username and join month, the bio, and the tabs with their counts", async () => {
        await open("/u/pixel_moth");
        expect(screen.getAllByRole("heading", { level: 1 })).toHaveLength(1);
        expect(screen.getByRole("heading", { level: 1, name: "Pixel Moth" })).toBeTruthy();
        expect(main().getByText(/@pixel_moth/)).toBeTruthy();
        expect(main().getByText(new RegExp(userStrings.joined("March 2026")))).toBeTruthy();
        expect(main().getByText(/good parry/)).toBeTruthy();
        const tabs = within(screen.getByRole("navigation", { name: userStrings.tabsNav }));
        expect(tabs.getByRole("link", { name: /Overview/ }).getAttribute("aria-current")).toBe("page");
        expect(tabs.getByRole("link", { name: /Games\s*128/ }).getAttribute("href")).toBe("/u/pixel_moth/games");
        expect(tabs.getByRole("link", { name: /Wishlist\s*24/ }).getAttribute("href")).toBe("/u/pixel_moth/wishlist");
        expect(tabs.getByRole("link", { name: /Lists\s*3/ }).getAttribute("href")).toBe("/u/pixel_moth/lists");
        await waitFor(() =>
            expect(document.title).toBe(`${userStrings.pageTitle("Pixel Moth")}${strings.titleSuffix}`),
        );
    });

    it("gives the Lists section a See all on a computer and none on a phone, as WebUser and WebMUser draw it", async () => {
        await open("/u/pixel_moth");
        expect(main().getByRole("link", { name: strings.seeAllOf(userStrings.sections.lists) })).toBeTruthy();
        cleanup();
        media.desktop = false;
        await open("/u/pixel_moth");
        expect(main().getByRole("heading", { level: 2, name: userStrings.sections.lists })).toBeTruthy();
        expect(main().queryByRole("link", { name: strings.seeAllOf(userStrings.sections.lists) })).toBeNull();
        media.desktop = true;
    });

    it("leaves out the tab and the section of a part the owner keeps off", async () => {
        await open(
            "/u/pixel_moth",
            userView({
                gamesCountText: null,
                wishlistCountText: null,
                playing: [],
                completed: [],
                wishlist: [],
            }),
        );
        const tabs = within(screen.getByRole("navigation", { name: userStrings.tabsNav }));
        expect(tabs.queryByRole("link", { name: /Games/ })).toBeNull();
        expect(tabs.queryByRole("link", { name: /Wishlist/ })).toBeNull();
        expect(main().queryByText(userStrings.sections.playing)).toBeNull();
        expect(main().getByRole("heading", { level: 2, name: userStrings.sections.lists })).toBeTruthy();
    });

    it("says so when a public profile shares nothing yet, instead of an empty page", async () => {
        await open("/u/pixel_moth", userView({ playing: [], completed: [], wishlist: [], lists: [] }));
        expect(main().getByText(userStrings.emptyOverview)).toBeTruthy();
        expect(main().queryByRole("heading", { level: 2, name: userStrings.sections.lists })).toBeNull();
    });

    it("draws a name and a bio that carry markup as text, and makes no element from them", async () => {
        const hostile = '<img src=x onerror="document.title=1"><b>bold</b>';
        await open("/u/pixel_moth", userView({ name: hostile, bio: hostile }));
        expect(screen.getByRole("heading", { level: 1 }).textContent).toBe(hostile);
        expect(main().getAllByText(hostile).length).toBeGreaterThan(0);
        expect(document.querySelector("main img[src='x']")).toBeNull();
        expect(document.querySelector("main b")).toBeNull();
    });

    it("gives someone else's profile Share and More with Report, an email to support that holds the profile's link", async () => {
        await open("/u/pixel_moth");
        expect(main().queryByRole("link", { name: userStrings.editProfile })).toBeNull();
        await userEvent.click(main().getByRole("button", { name: userStrings.moreLabel("Pixel Moth") }));
        const report = main().getByRole("link", { name: userStrings.report });
        const href = report.getAttribute("href") ?? "";
        expect(href.startsWith("mailto:support@example.com?subject=")).toBe(true);
        expect(decodeURIComponent(href)).toContain("https://app.example/u/pixel_moth");
    });

    it("gives the owner Edit profile and the Public tag, and no More", async () => {
        await open("/u/pixel_moth", userView({ isOwn: true }), true);
        expect(main().getByRole("link", { name: userStrings.editProfile }).getAttribute("href")).toBe(
            "/settings/profile",
        );
        expect(main().getByText(userStrings.ownerTags.public)).toBeTruthy();
        expect(main().queryByRole("button", { name: /^More/ })).toBeNull();
    });

    it("tells the owner of a private profile so, with the way to Settings, and shows the Private tag", async () => {
        await open(
            "/u/pixel_moth",
            userView({ phase: UserPhase.OwnPrivate, isOwn: true, joinedText: null, bio: null }),
            true,
        );
        expect(main().getByRole("heading", { level: 2, name: userStrings.privateTitle })).toBeTruthy();
        expect(main().getByRole("link", { name: userStrings.openSettings }).getAttribute("href")).toBe(
            "/settings/profile",
        );
        expect(main().getByText(userStrings.ownerTags.private)).toBeTruthy();
    });

    it("answers a page that is not available with one message that names nothing", async () => {
        await open(
            "/u/someone_private",
            userView({ phase: UserPhase.NotAvailable, name: null, handle: "someone_private" }),
        );
        expect(screen.getByRole("heading", { level: 1, name: userStrings.notAvailableTitle })).toBeTruthy();
        expect(document.body.textContent).not.toContain("someone_private");
        expect(main().getByRole("link", { name: userStrings.goHome }).getAttribute("href")).toBe("/");
        await waitFor(() => expect(document.title).toBe(`${userStrings.notAvailableTitle}${strings.titleSuffix}`));
    });

    it("never puts the asked-for handle in an attribute, a title or a link of a page that is not available", async () => {
        await open(
            "/u/someone_private",
            userView({ phase: UserPhase.NotAvailable, name: null, handle: "someone_private" }),
        );
        for (const element of document.querySelectorAll("*")) {
            for (const attribute of element.getAttributeNames()) {
                expect(element.getAttribute(attribute), `${element.tagName} ${attribute}`).not.toContain(
                    "someone_private",
                );
            }
        }
        expect(document.title).not.toContain("someone_private");
    });

    it("says why a read failed and reads again on Try again", async () => {
        const fake = await open("/u/pixel_moth", userView({ phase: UserPhase.Failed, error: ErrorKind.RateLimited }));
        expect(main().getByText(strings.errors.RateLimited)).toBeTruthy();
        await userEvent.click(main().getByRole("button", { name: strings.tryAgain }));
        expect(fake.users[0]?.retry).toHaveBeenCalled();
    });

    it("holds the profile's place with placeholders while it is read", async () => {
        await open("/u/pixel_moth", userView({ phase: UserPhase.Loading }));
        expect(main().getByRole("status").textContent).toBe(userStrings.loading);
        expect(main().queryByRole("navigation", { name: userStrings.tabsNav })).toBeNull();
    });

    it("asks for the profile the address names, once", async () => {
        const fake = await open("/u/Pixel_Moth/games");
        expect(fake.app.openUser).toHaveBeenCalledTimes(1);
        expect(fake.users[0]?.handle).toBe("Pixel_Moth");
        expect(fake.users[0]?.part.name).toBe("Games");
    });
});

describe("The Games, Wishlist, and Lists tabs", () => {
    it("change only what is under them: the header, the tabs, and the focus stay, and nothing opens again", async () => {
        const fake = await open("/u/pixel_moth");
        const heading = screen.getByRole("heading", { level: 1 });
        const nav = screen.getByRole("navigation", { name: userStrings.tabsNav });
        const games = within(nav).getByRole("link", { name: /Games/ });

        await userEvent.click(games);
        await waitFor(() => expect(games.getAttribute("aria-current")).toBe("page"));
        expect(window.location.pathname).toBe("/u/pixel_moth/games");
        expect(main().getByRole("list", { name: userStrings.gamesHeading })).toBeTruthy();
        expect(screen.getByRole("heading", { level: 1 })).toBe(heading);
        expect(screen.getByRole("navigation", { name: userStrings.tabsNav })).toBe(nav);
        expect(document.activeElement).toBe(games);
        expect(document.title).toBe(`${userStrings.pageTitle("Pixel Moth")}${strings.titleSuffix}`);
        expect(fake.app.openUser).toHaveBeenCalledTimes(1);
        expect(fake.users[0]?.show.mock.lastCall?.map((value) => value?.name ?? value)).toEqual(["Games", false]);

        const popped = nextPopState();
        act(() => window.history.back());
        await popped;
        await waitFor(() => expect(games.getAttribute("aria-current")).toBeNull());
        expect(fake.users[0]?.show.mock.lastCall?.map((value) => value?.name ?? value)).toEqual(["Overview", true]);
        expect(fake.users[0]?.dispose).not.toHaveBeenCalled();
    });

    it("filters by status with radios, and leaves the page to Kotlin to reload", async () => {
        const fake = await open(
            "/u/pixel_moth/games",
            userView({
                statuses: [
                    { status: null, count: 3, countText: "3" },
                    { status: { name: "Playing" }, count: 1, countText: "1" },
                ],
            }),
        );
        const group = main().getByRole("radiogroup", { name: userStrings.statuses });
        await userEvent.click(within(group).getByRole("radio", { name: /Playing/ }));
        expect(fake.users[0]?.setStatus).toHaveBeenCalledWith({ name: "Playing" });
        // Kotlin answers with the chosen chip, which is now the one that is checked.
        act(() =>
            fake.users[0]?.state.set(
                userView({
                    status: { name: "Playing" },
                    statuses: [
                        { status: null, count: 3, countText: "3" },
                        { status: { name: "Playing" }, count: 1, countText: "1" },
                    ],
                }),
            ),
        );
        expect((within(group).getByRole("radio", { name: /Playing/ }) as HTMLInputElement).checked).toBe(true);
        await userEvent.click(within(group).getByRole("radio", { name: /All/ }));
        expect(fake.users[0]?.setStatus).toHaveBeenLastCalledWith(null);
    });

    it("shows Showing N of M, and Load more asks Kotlin for the next page", async () => {
        const fake = await open(
            "/u/pixel_moth/games",
            userView({
                results: userResults([userCard(1), userCard(2)], {
                    total: 128,
                    totalText: "128",
                    more: MoreKind.Available,
                }),
            }),
        );
        expect(main().getByText("Showing 2 of 128")).toBeTruthy();
        await userEvent.click(main().getByRole("button", { name: "Load more" }));
        expect(fake.users[0]?.loadMore).toHaveBeenCalled();
    });

    it("says so when a status or the wishlist has no games, and offers Try again when a read failed", async () => {
        await open("/u/pixel_moth/wishlist", userView({ wishlistResults: userResults([]) }));
        expect(main().getByText(userStrings.emptyWishlist)).toBeTruthy();
        cleanup();
        const fake = await open(
            "/u/pixel_moth/games",
            userView({ results: userResults([], { phase: LoadStatus.Failed, error: ErrorKind.Server }) }),
        );
        await userEvent.click(main().getByRole("button", { name: strings.tryAgain }));
        expect(fake.users[0]?.retry).toHaveBeenCalled();
    });

    it("says where a game stands only on the Games tab, never on the wishlist or a list", async () => {
        const standing = userCard(1, { status: { name: "Playing" }, releaseText: "2025" });
        await open("/u/pixel_moth/wishlist", userView({ wishlistResults: userResults([standing]) }));
        expect(main().queryByText(strings.libraryNotice.status.Playing)).toBeNull();
        cleanup();
        await open("/u/pixel_moth/games", userView({ results: userResults([standing]) }));
        expect(main().getByText(strings.libraryNotice.status.Playing)).toBeTruthy();
    });

    it("sorts the wishlist with no status chips", async () => {
        const fake = await open("/u/pixel_moth/wishlist", userView({ wishlistResults: userResults([userCard(1)]) }));
        expect(main().queryByRole("radiogroup")).toBeNull();
        await userEvent.click(main().getByRole("button", { name: /Sort/ }));
        await userEvent.click(screen.getByRole("option", { name: userStrings.sortName }));
        expect(fake.users[0]?.setSort).toHaveBeenCalledWith(LibrarySortKey.Name);
    });

    it("lists each public list as a link that opens as a page of its own", async () => {
        await open("/u/pixel_moth/lists");
        expect(
            main()
                .getByRole("link", { name: /Detective stories/ })
                .getAttribute("href"),
        ).toBe(`/u/pixel_moth/lists/${USER_LIST_ID}`);
    });

    it("draws a list's covers with the library's stack, not a copy of it", async () => {
        await open("/u/pixel_moth/lists");
        const card = main().getByRole("link", { name: /Detective stories/ });
        expect(card.querySelector(".bd-lib-stack")).not.toBeNull();
        expect(card.querySelector("[class*='bd-user-list__stack'], [class*='bd-user-list__cover']")).toBeNull();
    });
});

const listShown = userView({
    listPhase: UserListPhase.Shown,
    listName: "Detective stories",
    listCount: 9,
    listCountText: "9",
    listUpdatedText: "Dec 12, 2026",
    listResults: userListResults([userListCard(USER_LIST_ID, "Detective stories")]),
});

describe("One list inside a profile", () => {
    const shown = userView({
        listPhase: UserListPhase.Shown,
        listName: "Detective stories",
        listDescription: "Slow burns and sharp writing.",
        listCount: 9,
        listCountText: "9",
        listUpdatedText: "Dec 12, 2026",
        listResults: userListResults([userListCard(USER_LIST_ID, "Detective stories")]),
    });

    it("is a page of its own on a computer: a trail from the owner, the title with its count, Share, the owner row, the games, and the footnote", async () => {
        await open(`/u/pixel_moth/lists/${USER_LIST_ID}`, shown);
        const trail = screen.getByRole("navigation", { name: strings.breadcrumb });
        expect(within(trail).getByRole("link", { name: "Pixel Moth" }).getAttribute("href")).toBe("/u/pixel_moth");
        expect(within(trail).getByText("Detective stories")).toBeTruthy();
        const title = screen.getAllByRole("heading", { level: 1 });
        expect(title).toHaveLength(1);
        expect(title[0]?.textContent).toBe("Detective stories");
        expect(getCount("9 games")).toBeTruthy();
        expect(main().getByText("Slow burns and sharp writing.")).toBeTruthy();
        expect(main().getByText(userStrings.listBy, { exact: false })).toBeTruthy();
        // The trail and the owner row both link to the profile.
        const owners = screen.getAllByRole("link", { name: "Pixel Moth" });
        expect(owners).toHaveLength(2);
        expect(owners.map((link) => link.getAttribute("href"))).toEqual(["/u/pixel_moth", "/u/pixel_moth"]);
        expect(main().getByText(userStrings.updatedOn("Dec 12, 2026"), { exact: false })).toBeTruthy();
        // WebListUser draws Share at the right of the title, and no profile header, tabs, back link, or Sort.
        expect(main().getByRole("button", { name: shareStrings.shareThis("Detective stories") })).toBeTruthy();
        expect(screen.queryByRole("navigation", { name: userStrings.tabsNav })).toBeNull();
        expect(main().queryByRole("button", { name: /Sort/ })).toBeNull();
        expect(main().queryByText(userStrings.listsHeading)).toBeNull();
        expect(main().getByText(userStrings.readOnly("Pixel Moth"))).toBeTruthy();
    });

    it("opens a list by the first 8 characters of its ID, keeps that address, and leaves Back and Forward to the router", async () => {
        const short = USER_LIST_ID.slice(0, 8);
        const fake = await open(`/u/pixel_moth/lists/${short}`, shown);
        expect(window.location.pathname).toBe(`/u/pixel_moth/lists/${short}`);
        expect(screen.getByRole("heading", { level: 1, name: "Detective stories" })).toBeTruthy();
        expect(fake.app.openUser).toHaveBeenCalledTimes(1);
        expect(fake.users[0]?.listId).toBe(short);

        const trail = screen.getByRole("navigation", { name: strings.breadcrumb });
        await userEvent.click(within(trail).getByRole("link", { name: "Pixel Moth" }));
        await waitFor(() => expect(window.location.pathname).toBe("/u/pixel_moth"));

        const popped = nextPopState();
        act(() => window.history.back());
        await popped;
        await waitFor(() => expect(window.location.pathname).toBe(`/u/pixel_moth/lists/${short}`));
        expect(screen.getByRole("heading", { level: 1, name: "Detective stories" })).toBeTruthy();
        expect(fake.users[0]?.dispose).not.toHaveBeenCalled();
    });

    it("says a list is not available the same way for a private list and for one that never was", async () => {
        await open(`/u/pixel_moth/lists/${USER_LIST_ID}`, userView({ listPhase: UserListPhase.NotAvailable }));
        expect(main().getByText(userStrings.listNotAvailable)).toBeTruthy();
    });
});

describe("A public profile on a phone", () => {
    it("has Back, Share, and More in its own bar, over the bottom bar with no tab marked", async () => {
        media.desktop = false;
        await open("/u/pixel_moth");
        expect(screen.getByRole("link", { name: strings.back })).toBeTruthy();
        expect(screen.getByRole("button", { name: userStrings.shareLabel("Pixel Moth") })).toBeTruthy();
        expect(screen.getByRole("button", { name: userStrings.moreLabel("Pixel Moth") })).toBeTruthy();
        const bar = screen.getByRole("navigation", { name: strings.mainNavigation });
        expect(bar.querySelector("[aria-current]")).toBeNull();
    });

    // The Shared parts board draws "Public" as the tag's word alone. The eye icon the pill had on a computer is gone.
    it("draws the owner's Public tag as an outline tag with the word alone, on a phone and on a computer", async () => {
        for (const desktop of [false, true]) {
            media.desktop = desktop;
            await open("/u/pixel_moth", userView({ isOwn: true }), true);
            const tag = main().getByText(userStrings.ownerTags.public).closest(".bd-tag");
            expect(tag?.classList.contains("bd-tag--outline")).toBe(true);
            expect(tag?.querySelector("svg")).toBeNull();
            cleanup();
        }
    });

    it("puts the owner's Edit profile in the toolbar as a round pencil before Share, and not under the bio", async () => {
        media.desktop = false;
        await open("/u/pixel_moth", userView({ isOwn: true }), true);
        const edit = screen.getByRole("link", { name: userStrings.editProfile });
        expect(edit.getAttribute("href")).toBe("/settings/profile");
        expect(edit.closest(".bd-user__bar-actions")).toBeTruthy();
        expect(edit.classList.contains("bd-icon-button")).toBe(true);
        expect(edit.textContent).toBe("");
        const share = screen.getByRole("button", { name: userStrings.shareLabel("Pixel Moth") });
        expect(edit.compareDocumentPosition(share) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
        expect(screen.getAllByRole("link", { name: userStrings.editProfile })).toHaveLength(1);
    });

    it("keeps Share in the toolbar on someone else's list, sharing the list, and not beside Sort", async () => {
        media.desktop = false;
        await open(`/u/pixel_moth/lists/${USER_LIST_ID}`, listShown);
        const shares = screen.getAllByRole("button", { name: /^Share/ });
        expect(shares).toHaveLength(1);
        expect(shares[0]?.closest(".bd-page-bar")).toBeTruthy();
        expect(shares[0]?.getAttribute("aria-label")).toBe(shareStrings.shareThis("Detective stories"));
        expect(screen.getByRole("heading", { level: 1, name: "Detective stories" })).toBeTruthy();
        // The owner row says the count too, and the bottom bar stays.
        expect(main().getByText(`9 games`, { exact: false })).toBeTruthy();
        expect(screen.getByRole("navigation", { name: strings.mainNavigation })).toBeTruthy();
    });
});
