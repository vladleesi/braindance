// SPDX-License-Identifier: MPL-2.0

// The bridge with the real Kotlin library, as the production build compiles it. The other tests replace the app with
// fakes, so only this file shows that the exported names, the Observable contract, and the values that cross into
// TypeScript behave as the components expect.
import { act, render, screen } from "@testing-library/react";
import {
    type BraindanceWeb,
    LibraryAccountKind,
    LibrarySection,
    LibraryViewKind,
    LoadStatus,
    PageKind,
    startBraindance,
    ThemeKind,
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

function ThemeName({ source }: { source: BraindanceWeb["theme"]["state"] }) {
    const view = useObservable(source);
    const renders = useRef(0);
    renders.current += 1;
    return (
        <p>
            <span data-testid="mode">{view.mode.name}</span>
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

    it("gives a guest's session as null and false, with a label and no name", () => {
        const view = app.session.state.get();

        expect(view.signedIn).toBe(false);
        expect(view.label).toBeNull();
        expect(view.initial).toBeNull();
        expect(view.resolving).toBe(false);
        expect(view.signingOut).toBe(false);
        expect("label" in view).toBe(true);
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

    it("keeps the same instance from get until the value changes", () => {
        const state = app.theme.state;
        app.theme.choose(ThemeKind.Light);
        const light = state.get();

        expect(state.get()).toBe(light);
        app.theme.choose(ThemeKind.Light);
        expect(state.get()).toBe(light);
        app.theme.choose(ThemeKind.Dark);
        expect(state.get()).not.toBe(light);
        expect(state.get().mode).toBe(ThemeKind.Dark);
    });

    it("calls a listener once per change, and an unsubscribe function TypeScript calls twice is harmless", () => {
        app.theme.choose(ThemeKind.Light);
        let calls = 0;
        const unsubscribe = app.theme.state.subscribe(() => {
            calls += 1;
        });
        expect(typeof unsubscribe).toBe("function");
        expect(calls).toBe(0);

        app.theme.choose(ThemeKind.Dark);
        expect(calls).toBe(1);
        unsubscribe();
        unsubscribe();
        app.theme.choose(ThemeKind.System);

        expect(calls).toBe(1);
    });

    it("renders through useObservable, follows each change, and skips a choice that changes nothing", () => {
        app.theme.choose(ThemeKind.Light);
        render(<ThemeName source={app.theme.state} />);
        expect(screen.getByTestId("mode").textContent).toBe("Light");

        act(() => app.theme.choose(ThemeKind.Dark));
        expect(screen.getByTestId("mode").textContent).toBe("Dark");
        const renders = screen.getByTestId("renders").textContent;

        act(() => app.theme.choose(ThemeKind.Dark));
        expect(screen.getByTestId("renders").textContent).toBe(renders);
    });

    it("stops calling a component's listener once it unmounts", () => {
        app.theme.choose(ThemeKind.Light);
        const real = app.theme.state;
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
        const view = render(<ThemeName source={counted} />);
        act(() => app.theme.choose(ThemeKind.Dark));
        expect(delivered).toBe(1);

        view.unmount();
        app.theme.choose(ThemeKind.System);

        expect(delivered).toBe(1);
    });

    it("gives enums whose names match the strings the components compare", () => {
        expect(ThemeKind.Light.name).toBe("Light");
        expect(ThemeKind.System.name).toBe("System");
        expect(ThemeKind.Dark.name).toBe("Dark");
        app.theme.choose(ThemeKind.System);
        expect(app.theme.state.get().lightOverride).toBeNull();
    });

    it("gives a JavaScript array where Kotlin exports an Array", () => {
        const week = app.releaseWeek();

        expect(Array.isArray(week.days)).toBe(true);
        expect(week.days).toHaveLength(7);
        expect(typeof week.days[0]?.dayOfMonth).toBe("number");
        expect(week.days.filter((day) => day.today)).toHaveLength(1);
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

    it("remembers the grid or list choice, keeping the instance until it changes and telling a listener once", () => {
        const state = app.libraryView.state;
        app.libraryView.choose(LibraryViewKind.Grid);
        const grid = state.get();
        let calls = 0;
        const unsubscribe = state.subscribe(() => {
            calls += 1;
        });
        expect(calls).toBe(0);
        app.libraryView.choose(LibraryViewKind.Grid);
        expect(state.get()).toBe(grid);
        expect(calls).toBe(0);
        app.libraryView.choose(LibraryViewKind.List);
        expect(state.get()).toBe(LibraryViewKind.List);
        expect(calls).toBe(1);
        unsubscribe();
        app.libraryView.choose(LibraryViewKind.Grid);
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

    it("refuses a list address that is not a list ID with an Error TypeScript can read", () => {
        expect(() => app.openLibraryList("not-a-list")).toThrow(Error);
        expect(app.libraryRules.maxName).toBe(60);
        expect(app.libraryRules.maxDescription).toBe(300);
        expect(app.libraryRules.maxSearch).toBe(100);
    });
});
