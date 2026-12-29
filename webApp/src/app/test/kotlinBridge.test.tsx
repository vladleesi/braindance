// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The bridge with the real Kotlin library, as the production build compiles it. The other tests replace the app with
// fakes, so only this file shows that the exported names, the Observable contract, and the values that cross into
// TypeScript behave as the components expect.
import { act, render, screen, waitFor } from "@testing-library/react";
import {
    type BraindanceWeb,
    LibraryAccountKind,
    LibrarySection,
    LoadStatus,
    PageKind,
    startBraindance,
    WebConfig,
} from "braindance";
import { useRef } from "react";
import { beforeAll, describe, expect, it } from "vitest";
import { useObservable } from "../bridge/useObservable";

// Without an API the app sends no request. The graph supports one start per page, so the file shares one app.
let app: BraindanceWeb;

beforeAll(() => {
    app = startBraindance(new WebConfig("", "", false, "0.39.0", null, false));
});

function SearchText({ source }: { source: BraindanceWeb["search"]["state"] }) {
    const view = useObservable(source);
    const renders = useRef(0);
    renders.current += 1;
    return (
        <p>
            <span data-testid="mode">{view.text}</span>
            <span data-testid="renders">{renders.current}</span>
        </p>
    );
}

describe("the Kotlin bridge", () => {
    it("starts from TypeScript and gives null, not undefined, for an absent value", () => {
        expect(app.build.version).toBe("0.39.0");
        expect(app.build.sourceCommit).toBeNull();
        expect(app.build.staging).toBe(false);
    });

    it("throws an Error that TypeScript can read when the configuration is invalid", () => {
        const invalid = new WebConfig("http://api.example.com", "", false, "0.39.0", null, false);
        expect(() => startBraindance(invalid)).toThrow(Error);
        expect(() => startBraindance(invalid)).toThrow(/API URL/);
    });

    it("gives a guest's session as null and false, with a label and an email and no name", () => {
        const view = app.session.state.get();

        expect(view.signedIn).toBe(false);
        expect(view.label).toBeNull();
        expect(view.email).toBeNull();
        expect(view.resolving).toBe(false);
        expect(view.signingOut).toBe(false);
        expect("label" in view).toBe(true);
        expect("email" in view).toBe(true);
        expect("name" in view).toBe(false);
    });

    it("ignores Sign out for a guest and keeps the same session instance", () => {
        const view = app.session.state.get();
        let calls = 0;
        const unsubscribe = app.session.state.subscribe(() => {
            calls += 1;
        });

        expect(() => app.session.signOut()).not.toThrow();

        expect(app.session.state.get()).toBe(view);
        expect(calls).toBe(0);
        unsubscribe();
    });

    // The search text is the facade's plainest state that changes without a request, so the Observable contract is
    // tried on it. The look preferences are TypeScript's, with their own tests.
    const typed = async (text: string) => {
        app.search.setText(text);
        await waitFor(() => expect(app.search.state.get().text).toBe(text));
    };

    it("keeps the same instance from get until the value changes", async () => {
        const state = app.search.state;
        await typed("zelda");
        const first = state.get();

        expect(state.get()).toBe(first);
        app.search.setText("zelda");
        expect(state.get()).toBe(first);
        await typed("hades");
        expect(state.get()).not.toBe(first);
        expect(state.get().text).toBe("hades");
    });

    it("calls a listener once per change, and an unsubscribe function TypeScript calls twice is harmless", async () => {
        await typed("a");
        let calls = 0;
        const unsubscribe = app.search.state.subscribe(() => {
            calls += 1;
        });
        expect(typeof unsubscribe).toBe("function");
        expect(calls).toBe(0);

        await typed("b");
        expect(calls).toBe(1);
        unsubscribe();
        unsubscribe();
        await typed("c");

        expect(calls).toBe(1);
    });

    it("renders through useObservable, follows each change, and skips a change that changes nothing", async () => {
        await typed("a");
        render(<SearchText source={app.search.state} />);
        expect(screen.getByTestId("mode").textContent).toBe("a");

        await act(() => typed("b"));
        expect(screen.getByTestId("mode").textContent).toBe("b");
        const renders = screen.getByTestId("renders").textContent;

        await act(() => typed("b"));
        expect(screen.getByTestId("renders").textContent).toBe(renders);
    });

    it("stops calling a component's listener once it unmounts", async () => {
        await typed("a");
        const real = app.search.state;
        let delivered = 0;
        // Counts the calls the real Kotlin subscription delivers to React's listener.
        const counted = {
            get: () => real.get(),
            subscribe: (listener: () => void) =>
                real.subscribe(() => {
                    delivered += 1;
                    listener();
                }),
        } as unknown as typeof real;
        const view = render(<SearchText source={counted} />);
        await act(() => typed("b"));
        expect(delivered).toBe(1);

        view.unmount();
        await typed("c");

        expect(delivered).toBe(1);
    });

    it("gives enums whose names match the strings the components compare", () => {
        expect(LoadStatus.Loading.name).toBe("Loading");
        expect(LoadStatus.Ready.name).toBe("Ready");
        expect(LibrarySection.Playing.name).toBe("Playing");
        expect(PageKind.LibraryList.name).toBe("LibraryList");
    });

    it("refuses an item ID that is not a whole positive number from TypeScript", () => {
        expect(() => app.openGame(1.5)).toThrow(Error);
        expect(() => app.openGame(0)).toThrow(Error);
    });

    it("lets a screen holder opened from TypeScript be disposed twice", () => {
        const home = app.openHome();
        expect(home.state.get()).toBeDefined();

        home.dispose();
        expect(() => home.dispose()).not.toThrow();
    });

    it("gives the library's addresses, and reads a list's address only for a canonical lowercase ID", () => {
        const id = "4b1f3a2e-0c5d-4e6f-8a7b-9c0d1e2f3a4b";
        expect(app.routes.librarySection(LibrarySection.Paused)).toBe("/library/paused");
        expect(app.routes.libraryList(id)).toBe(`/lists/${id}`);
        expect(app.routes.libraryList("nope")).toBe("/library");
        const page = app.routes.resolve(`/lists/${id}`);
        expect(page?.kind).toBe(PageKind.LibraryList);
        expect(page?.listId).toBe(id);
        expect(page?.section).toBeNull();
        expect(app.routes.resolve(`/lists/${id.toUpperCase()}`)).toBeNull();
        expect(app.routes.resolve("/library/wishlist")?.section).toBe(LibrarySection.Wishlist);
    });

    it("gives Settings its addresses, and reads the earlier Profile and Account addresses as the pages that replaced them", () => {
        expect(app.routes.settings()).toBe("/settings");
        expect(app.routes.settingsPart("Security")).toBe("/settings/security");
        expect(app.routes.settingsPart("Nope")).toBe("/settings");
        for (const [path, part, canonical] of [
            ["/settings", null, "/settings"],
            ["/settings/profile", "Profile", "/settings/profile"],
            ["/settings/appearance", "Appearance", "/settings/appearance"],
            ["/profile", null, "/settings"],
            ["/account", "Security", "/settings/security"],
        ] as const) {
            const page = app.routes.resolve(path);
            expect(page?.kind, path).toBe(PageKind.Settings);
            expect(page?.settings ?? null, path).toBe(part);
            expect(page ? app.routes.canonicalPath(page) : null, path).toBe(canonical);
        }
        for (const path of ["/settings/other", "/settings/Profile", "/settingsx", "/account/x"]) {
            expect(app.routes.resolve(path), path).toBeNull();
        }
    });

    it("shows a guest the library as signed out, with null for what is not there, and keeps the notice empty", () => {
        const screenHolder = app.openLibrary(LibrarySection.Playing);
        const view = screenHolder.state.get();
        expect(view.account).toBe(LibraryAccountKind.SignedOut);
        expect(view.overview).toBeNull();
        expect(view.results?.phase).toBe(LoadStatus.Loading);
        expect(screenHolder.state.get()).toBe(view);
        expect(app.libraryNotices.state.get()).toBeNull();
        expect(() => screenHolder.dispose()).not.toThrow();
        expect(() => screenHolder.dispose()).not.toThrow();
        // A disposed holder ignores its commands and never changes again.
        screenHolder.setSearch("zelda");
        expect(screenHolder.state.get()).toBe(view);
    });

    it("gives a list's page the count of account changes and a save that a guest never reaches", () => {
        const list = app.openLibraryList("00000000-0000-4000-8000-0000000000aa");
        const view = list.state.get();
        expect(typeof view.accountChanges).toBe("number");
        expect(view.header).toBeNull();
        expect(typeof list.save).toBe("function");
        expect(list.state.get()).toBe(view);
        list.dispose();
    });

    it("refuses a list address that is not a list ID with an Error TypeScript can read", () => {
        expect(() => app.openLibraryList("not-a-list")).toThrow(Error);
        expect(app.libraryRules.maxName).toBe(60);
        expect(app.libraryRules.maxDescription).toBe(300);
        expect(app.libraryRules.maxSearch).toBe(100);
        expect(app.toastRules.shownMillis).toBe(4000);
        expect(app.toastRules.shownWithActionMillis).toBe(6000);
    });
});
