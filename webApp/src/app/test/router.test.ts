// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { PageKind } from "braindance";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { MAX_CACHED_ENTRIES, Router } from "../router/router";
import { FakeRoutes } from "../testing/fakes";
import { nextPopState } from "../testing/render";

function start(path: string, base = "/", startPath: string | null = null): Router {
    window.history.replaceState(null, "", path);
    const router = new Router(new FakeRoutes(), window, base, startPath);
    router.start();
    return router;
}

function holder() {
    return { dispose: vi.fn() };
}

let router: Router | null = null;

beforeEach(() => {
    router?.dispose();
    router = null;
});

describe("Router at startup", () => {
    it("resolves the address through the route table and keys the entry", () => {
        router = start("/discover");
        const location = router.getLocation();
        expect(location.page?.kind).toBe(PageKind.Discover);
        expect(location.cause).toBe("start");
        expect(window.history.state).toMatchObject({ bd: location.key });
    });

    it("replaces a legacy or trailing-slash address with the page's own", () => {
        router = start("/game/42");
        expect(window.location.pathname).toBe("/games/42");
        expect(router.getLocation().page?.id).toBe(42);

        router.dispose();
        router = start("/popular/");
        expect(window.location.pathname).toBe("/popular");
    });

    it("keeps an unknown address and shows no page for it", () => {
        router = start("/nope?x=1");
        expect(router.getLocation().page).toBeNull();
        expect(window.location.pathname + window.location.search).toBe("/nope?x=1");
    });

    it("opens the sign-in page first after a sign-in return", () => {
        router = start("/", "/", "/sign-in");
        expect(window.location.pathname).toBe("/sign-in");
        expect(router.getLocation().page?.kind).toBe(PageKind.SignIn);
    });

    it("reads and writes addresses under the base path", () => {
        router = start("/sub/games/7", "/sub/");
        expect(router.getLocation().path).toBe("/games/7");
        expect(router.href("/discover")).toBe("/sub/discover");
        expect(router.href("/")).toBe("/sub/");

        router.dispose();
        router = start("/other/discover", "/sub/");
        expect(router.getLocation().page).toBeNull();
    });
});

describe("Router navigation", () => {
    it("pushes a new entry and asks the new page to take focus", () => {
        router = start("/");
        const length = window.history.length;
        router.navigate("/discover");

        expect(window.history.length).toBe(length + 1);
        expect(window.location.pathname).toBe("/discover");
        const location = router.getLocation();
        expect(location.cause).toBe("push");
        expect(location.from).toBe("/");
        expect(router.takeFocus(location.key)).toBe(true);
        expect(router.takeFocus(location.key)).toBe(false);
    });

    it("does not push the page that is already open", () => {
        router = start("/discover");
        const length = window.history.length;
        const key = router.getLocation().key;
        router.navigate("/discover");

        expect(window.history.length).toBe(length);
        expect(router.getLocation().key).toBe(key);
    });

    it("replaces the entry and disposes the replaced page's holders", () => {
        router = start("/");
        const home = holder();
        router.holder(router.getLocation().key, "home", () => home);
        const length = window.history.length;
        router.navigate("/discover", { replace: true });

        expect(window.history.length).toBe(length);
        expect(window.location.pathname).toBe("/discover");
        expect(home.dispose).toHaveBeenCalledTimes(1);
    });

    it("changes the address in place without a new holder", () => {
        router = start("/games/1");
        const key = router.getLocation().key;
        const create = vi.fn(holder);
        router.holder(key, "game", create);
        const length = window.history.length;
        router.replaceAddress("/games/2");

        expect(window.history.length).toBe(length);
        expect(window.location.pathname).toBe("/games/2");
        expect(router.getLocation().key).toBe(key);
        router.holder(key, "game", create);
        expect(create).toHaveBeenCalledTimes(1);
    });

    it("makes a holder once per entry however often the page renders", () => {
        router = start("/");
        const key = router.getLocation().key;
        const create = vi.fn(holder);
        const first = router.holder(key, "home", create);
        const second = router.holder(key, "home", create);
        expect(second).toBe(first);
        expect(create).toHaveBeenCalledTimes(1);
    });
});

describe("Router with the tabs of one page", () => {
    it("keeps the page and its holders on another tab, and scrolls and focuses unless the tab keeps its place", () => {
        router = start("/u/pixel_moth");
        const first = router.getLocation();
        const create = vi.fn(holder);
        const profile = router.holder(first.key, "user", create);
        const scrollTo = vi.spyOn(window, "scrollTo").mockImplementation(() => undefined);

        router.navigate("/u/Pixel_Moth/games", { keepPlace: true });
        const games = router.getLocation();
        expect(games.key).not.toBe(first.key);
        expect(games.pageKey).toBe(first.pageKey);
        expect(router.holder(games.key, "user", create)).toBe(profile);
        expect(scrollTo).not.toHaveBeenCalled();
        expect(router.takeFocus(games.key)).toBe(false);
        expect(router.takeScroll(games.key)).toBeNull();

        router.navigate("/u/pixel_moth/wishlist");
        const wishlist = router.getLocation();
        expect(wishlist.pageKey).toBe(first.pageKey);
        expect(scrollTo).toHaveBeenCalledWith(0, 0);
        expect(router.takeFocus(wishlist.key)).toBe(true);
        scrollTo.mockRestore();
    });

    it("gives another profile, a list, and any other page a page of their own, whatever the link asks", () => {
        router = start("/u/pixel_moth");
        for (const path of [
            "/u/quiet_owl",
            "/u/quiet_owl/lists/3f2a1c4e-8b7d-4e21-9a55-0c1d2e3f4a51",
            "/u/quiet_owl/lists/3f2a1c4e",
            "/discover",
            "/u/quiet_owl",
        ]) {
            const before = router.getLocation();
            router.navigate(path, { keepPlace: true });
            const now = router.getLocation();
            expect(now.pageKey, path).toBe(now.key);
            expect(now.pageKey, path).not.toBe(before.pageKey);
            expect(router.takeFocus(now.key), path).toBe(true);
        }
    });

    it("disposes the shared holder once, when the last of the tabs leaves the cache", () => {
        router = start("/");
        router.navigate("/u/pixel_moth");
        const profile = router.holder(router.getLocation().key, "user", holder);
        router.navigate("/u/pixel_moth/games", { keepPlace: true });
        for (let id = 1; id < MAX_CACHED_ENTRIES; id += 1) router.navigate(`/games/${id}`);
        expect(profile.dispose, "the Games tab still holds it").not.toHaveBeenCalled();
        router.navigate("/games/99");
        expect(profile.dispose).toHaveBeenCalledTimes(1);
    });
});

describe("Router with Back and Forward", () => {
    it("returns to a cached entry with its holder and scroll position, and creates nothing new", async () => {
        router = start("/");
        const homeKey = router.getLocation().key;
        const create = vi.fn(holder);
        const home = router.holder(homeKey, "home", create);
        Object.defineProperty(window, "scrollY", { configurable: true, value: 640 });
        router.navigate("/discover");
        Object.defineProperty(window, "scrollY", { configurable: true, value: 0 });

        const popped = nextPopState();
        window.history.back();
        await popped;

        const location = router.getLocation();
        expect(location.key).toBe(homeKey);
        expect(location.cause).toBe("pop");
        expect(router.holder(homeKey, "home", create)).toBe(home);
        expect(create).toHaveBeenCalledTimes(1);
        expect(home.dispose).not.toHaveBeenCalled();
        expect(router.takeScroll(homeKey)).toBe(640);
        expect(router.takeFocus(homeKey)).toBe(true);
    });

    it("keeps the first 8 characters of a list's ID as the address through Back and Forward, with the page, holder, and scroll", async () => {
        const short = "/u/pixel_moth/lists/4b1f3a2e";
        router = start(short);
        const shortKey = router.getLocation().key;
        const create = vi.fn(holder);
        const page = router.holder(shortKey, "user", create);
        Object.defineProperty(window, "scrollY", { configurable: true, value: 420 });
        router.navigate("/discover");
        Object.defineProperty(window, "scrollY", { configurable: true, value: 0 });

        const back = nextPopState();
        window.history.back();
        await back;
        expect(window.location.pathname).toBe(short);
        expect(router.getLocation().key).toBe(shortKey);
        expect(router.holder(shortKey, "user", create)).toBe(page);
        expect(create, "no second request for the list").toHaveBeenCalledTimes(1);
        expect(router.takeScroll(shortKey)).toBe(420);

        const forward = nextPopState();
        window.history.forward();
        await forward;
        expect(window.location.pathname).toBe("/discover");
        const again = nextPopState();
        window.history.back();
        await again;
        expect(window.location.pathname).toBe(short);
        expect(create).toHaveBeenCalledTimes(1);
        expect(page.dispose).not.toHaveBeenCalled();
    });

    it("never pushes while it handles Back: navigation then replaces", async () => {
        router = start("/");
        router.navigate("/discover");
        router.navigate("/popular");
        const length = window.history.length;
        const unsubscribe = router.subscribe(() => {
            if (router?.getLocation().path === "/discover") router.navigate("/news");
        });

        const popped = nextPopState();
        window.history.back();
        await popped;
        unsubscribe();

        expect(window.history.length).toBe(length);
        expect(window.location.pathname).toBe("/news");
        expect(router.getLocation().cause).toBe("replace");
    });

    it("drops the forward entries' holders when a new page is pushed after Back", async () => {
        router = start("/");
        router.navigate("/discover");
        const discover = holder();
        router.holder(router.getLocation().key, "discover", () => discover);

        const popped = nextPopState();
        window.history.back();
        await popped;
        router.navigate("/news");

        expect(discover.dispose).toHaveBeenCalledTimes(1);
    });

    it("keeps the holders of the last entries only", () => {
        router = start("/");
        const first = holder();
        router.holder(router.getLocation().key, "page", () => first);
        for (let id = 1; id <= MAX_CACHED_ENTRIES; id++) router.navigate(`/games/${id}`);

        expect(first.dispose).toHaveBeenCalledTimes(1);
        expect(router.cachedEntries).toBe(MAX_CACHED_ENTRIES);
    });

    it("closes an overlay with Back without leaving the page", async () => {
        router = start("/games/5");
        const key = router.getLocation().key;
        const length = window.history.length;
        router.openOverlay("media");
        expect(window.history.length).toBe(length + 1);
        expect(router.getLocation().overlay).toBe("media");

        const popped = nextPopState();
        window.history.back();
        await popped;

        expect(router.getLocation().overlay).toBeNull();
        expect(router.getLocation().key).toBe(key);
        expect(window.location.pathname).toBe("/games/5");
    });

    it("closes an overlay it opened by going back", async () => {
        router = start("/games/5");
        router.openOverlay("media");
        const popped = nextPopState();
        router.closeOverlay();
        await popped;

        expect(router.getLocation().overlay).toBeNull();
    });

    describe("with a dialog open", () => {
        /** Opens a dialog that closes as React's do: its [close] releases it. */
        function openDialog(on: Router) {
            const close = vi.fn(() => release());
            const release = on.holdDialog(close);
            return { close, release };
        }
        const settled = () => new Promise<void>((resolve) => queueMicrotask(resolve));

        it("closes the dialog on Back and stays on the page", async () => {
            router = start("/");
            // A push drops what earlier tests left ahead, so the length says what the dialog adds.
            router.navigate("/games/5");
            const { key } = router.getLocation();
            const length = window.history.length;
            const dialog = openDialog(router);
            await settled();
            expect(window.history.length).toBe(length + 1);

            window.history.back();
            await nextPopState();
            await settled();

            expect(dialog.close).toHaveBeenCalledOnce();
            expect(router.getLocation()).toMatchObject({ key, overlay: null });
            expect(window.location.pathname).toBe("/games/5");
        });

        it("leaves no entry behind when the dialog closes by itself", async () => {
            router = start("/discover");
            router.navigate("/games/5");
            const dialog = openDialog(router);
            await settled();
            dialog.release();
            await nextPopState();
            expect(dialog.close).not.toHaveBeenCalled();
            expect(router.getLocation()).toMatchObject({ path: "/games/5", overlay: null });

            window.history.back();
            await nextPopState();
            expect(router.getLocation().path).toBe("/discover");
        });

        it("keeps one entry for a dialog that takes another's place, and for one over another", async () => {
            router = start("/");
            router.navigate("/games/5");
            const length = window.history.length;
            const first = openDialog(router);
            await settled();
            first.release();
            const second = openDialog(router);
            const third = openDialog(router);
            await settled();
            expect(window.history.length).toBe(length + 1);

            window.history.back();
            await nextPopState();
            await settled();
            expect(third.close).toHaveBeenCalledOnce();
            expect(second.close, "Back closes the top one only").not.toHaveBeenCalled();

            window.history.back();
            await nextPopState();
            await settled();
            expect(second.close).toHaveBeenCalledOnce();
            expect(router.getLocation()).toMatchObject({ path: "/games/5", overlay: null });
        });

        it("goes back to the page, not to the dialog, from a page a dialog's link opened", async () => {
            router = start("/games/5");
            const dialog = openDialog(router);
            await settled();
            router.navigate("/discover");
            dialog.release();
            await settled();
            expect(router.getLocation()).toMatchObject({ path: "/discover", from: "/games/5", overlay: null });

            window.history.back();
            await nextPopState();
            expect(router.getLocation()).toMatchObject({ path: "/games/5", overlay: null });
        });

        it("replaces the page under the dialog, not the dialog's entry", async () => {
            router = start("/discover");
            router.navigate("/games/5");
            const dialog = openDialog(router);
            await settled();
            router.navigate("/library", { replace: true });
            dialog.release();
            await nextPopState();
            await settled();
            expect(router.getLocation().path).toBe("/library");

            window.history.back();
            await nextPopState();
            expect(router.getLocation().path).toBe("/discover");
        });

        it("opens a page asked for while the browser is still going back", async () => {
            router = start("/games/5");
            const dialog = openDialog(router);
            await settled();
            dialog.release();
            await settled();
            router.navigate("/discover");
            await nextPopState();
            await settled();
            expect(router.getLocation().path).toBe("/discover");
            expect(window.location.pathname).toBe("/discover");

            window.history.back();
            await nextPopState();
            expect(router.getLocation()).toMatchObject({ path: "/games/5", overlay: null });
        });

        it("gives a dialog opened while the browser is still going back an entry of its own", async () => {
            router = start("/games/5");
            const first = openDialog(router);
            await settled();
            first.release();
            await settled();
            const second = openDialog(router);
            await nextPopState();
            await settled();
            expect(second.close).not.toHaveBeenCalled();
            expect(router.getLocation().overlay).not.toBeNull();
        });

        it("steps back out of a closed dialog's entry on Forward", async () => {
            router = start("/games/5");
            openDialog(router);
            await settled();
            window.history.back();
            await nextPopState();
            window.history.forward();
            await nextPopState();
            await nextPopState();
            expect(router.getLocation()).toMatchObject({ path: "/games/5", overlay: null });
        });
    });

    it("adopts an entry it did not write for the page already open", async () => {
        router = start("/discover");
        const key = router.getLocation().key;
        window.history.pushState(null, "", "/discover#main");
        const popped = nextPopState();
        window.history.back();
        await popped;
        window.history.forward();
        await nextPopState();

        expect(router.getLocation().key).toBe(key);
        expect(window.history.state).toMatchObject({ bd: key });
    });
});
