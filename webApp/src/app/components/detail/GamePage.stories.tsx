// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb, GamePage, GameScreen, VersionChip } from "braindance";
import { type ComponentProps, type ReactNode, useMemo, useState } from "react";
import preview from "#storybook/preview";
import { AppProvider, useApp } from "../../bridge/AppContext";
import { EntryProvider } from "../../router/RouterContext";
import { FakeObservable } from "../../testing/observable";
import { ShareButton } from "../browse/ShareButton";
import { ToastProvider } from "../shell/Toast";
import { classes } from "../ui/classes";
import { GameHero } from "./GameHero";
import { useHeroPicture } from "./useHeroPicture";
import "./detail.css";

const meta = preview.meta({
    title: "Game page/Hero",
    parameters: { layout: "fullscreen" },
});

/** What the hero reads from the app: the sign-in address and the library's name limit. */
const heroApp = {
    routes: { signIn: () => "/sign-in", home: () => "/" },
    libraryRules: { maxName: 60 },
} as unknown as BraindanceWeb;

type Library = "Unknown" | "SignedOut" | "Failed" | "NotInLibrary" | "OnWishlist" | "Playing";

const LISTS = [
    { id: "a", name: "Co-op nights", path: "/library/lists/a" },
    { id: "b", name: "Favorites", path: "/library/lists/b" },
    { id: "c", name: "Soulslikes", path: "/library/lists/c" },
    { id: "d", name: "Weekend picks", path: "/library/lists/d" },
];

/** A game page's screen as Kotlin has it, in the library state [library] and on the first [lists] lists. */
function screenFor(library: Library, lists: number): GameScreen {
    const kind =
        library === "Playing" ? { name: "InCollection" } : { name: library === "OnWishlist" ? "OnWishlist" : library };
    const view = {
        kind,
        status: library === "Playing" ? { name: "Playing" } : null,
    };
    const picker = {
        state: new FakeObservable({
            kind: { name: "Open" },
            standing: { name: library === "Playing" ? "InCollection" : library },
            status: library === "Playing" ? { name: "Playing" } : null,
            lists: LISTS.slice(0, 3).map((list, index) => ({
                id: list.id,
                name: list.name,
                count: 8 + index,
                countText: String(8 + index),
                ticked: index < 2,
            })),
            listsKnown: true,
            listsRead: true,
            listsFailed: false,
            canCreateList: true,
            maxLists: 50,
        }),
        open: () => {},
        close: () => {},
        retry: () => {},
        pickStatus: () => {},
        removeFromCollection: () => {},
        removeFromWishlist: () => {},
        toggleList: () => {},
        removeFromList: () => {},
        prefetch: () => {},
        createList: () => null,
    };
    const state = new FakeObservable(view);
    const savedLog = { verdict: "Loved", hours: "42", platform: "PlayStation 5" };
    return {
        state: new FakeObservable({ phase: { name: "Ready" }, switchingVersion: false }),
        library: state,
        log: {
            state: new FakeObservable({ kind: "Closed", savedCount: 0 }),
            line: new FakeObservable(library === "Playing" ? savedLog : null),
            open: () => {},
        },
        lists: new FakeObservable(LISTS.slice(0, lists)),
        picker,
        libraryGameId: 1,
        retryLibrary: () => {},
        // A press flips the pill as Kotlin does, so the stories show the pill that does not move.
        toggleWishlist: () => {
            const name = state.get().kind.name;
            if (name === "NotInLibrary" || name === "OnWishlist") {
                state.set({ kind: { name: name === "OnWishlist" ? "NotInLibrary" : "OnWishlist" }, status: null });
            }
        },
    } as unknown as GameScreen;
}

/** A drawn picture in place of key art and a cover, so the stories need no network. */
function drawn(width: number, height: number, from: string, to: string) {
    const svg =
        `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}" viewBox="0 0 ${width} ${height}">` +
        `<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${from}"/>` +
        `<stop offset="1" stop-color="${to}"/></linearGradient></defs><rect width="100%" height="100%" fill="url(#g)"/></svg>`;
    return { src: `data:image/svg+xml,${encodeURIComponent(svg)}`, variants: [] };
}

const keyArt = drawn(1600, 600, "#8a3b52", "#1f6f6a");
/** A small picture, which a 1440 px window enlarges 1.6 times and a 1920 px one would more than 2 times. */
const smallArt = drawn(889, 500, "#8a3b52", "#1f6f6a");
const coverArt = drawn(204, 272, "#c47b3b", "#3b4f8a");

/** The Phantom Blade Zero of the design boards, with [overrides] on top. */
function game(overrides: Partial<Record<keyof GamePage, unknown>> = {}): GamePage {
    return {
        id: 1,
        releaseId: 1,
        name: "Phantom Blade Zero",
        cover: coverArt,
        backdrop: keyArt,
        expectsBackdrop: false,
        releaseDate: "Oct 29, 2026",
        developer: "S-Game",
        platformNames: ["PC", "PlayStation 5"],
        genres: [
            { id: 1, name: "Role-playing (RPG)" },
            { id: 2, name: "Hack and slash/Beat 'em up" },
            { id: 3, name: "Adventure" },
        ],
        origin: null,
        versions: [],
        badges: [
            { kind: { name: "CriticScore" }, score: 83, status: null },
            { kind: { name: "UserScore" }, score: 89, status: null },
        ],
        ...overrides,
    } as unknown as GamePage;
}

function edition(id: number, label: string | null, kind: string, year: number | null, selected: boolean): VersionChip {
    return { id, label, kind: { name: kind }, year, selected, path: `/games/${id}` } as unknown as VersionChip;
}

/** Each edition's name, kind, and the year Kotlin gives for two of the same name, as `VersionSelector` does. */
const EDITIONS: [string | null, string, number | null][] = [
    [null, "GAME", null],
    ["Deluxe Edition", "EDITION", 2023],
    ["Deluxe Edition", "EDITION", 2024],
    ["The Final Draft", "UPDATE", null],
    ["Collector's Edition", "EDITION", null],
    ["Anniversary Update", "UPDATE", null],
    ["Game of the Year Edition", "EDITION", null],
];

/** What a page that opens does not know yet, with a picture on its way. */
const OPENING: Partial<Record<keyof GamePage, unknown>> = {
    backdrop: null,
    expectsBackdrop: true,
    releaseDate: null,
    developer: null,
    platformNames: [],
    genres: [],
    badges: [],
};

/** The hero as a page shows it, with the editions' fold done as Kotlin does it. */
function Hero({
    library = "NotInLibrary",
    lists = 0,
    editions = 0,
    selected = 0,
    waiting = false,
    overrides,
}: {
    library?: Library;
    lists?: number;
    editions?: number;
    selected?: number;
    /** The page opens: only what a card told is known. */
    waiting?: boolean;
    overrides?: Partial<Record<keyof GamePage, unknown>>;
}) {
    const [chosen, setChosen] = useState(selected);
    const chips = EDITIONS.slice(0, editions).map(([label, kind, year], index) =>
        edition(index, label, kind, year, index === chosen),
    );
    const fold = (phone: boolean): VersionChip[] => {
        const maxShown = phone ? 2 : 4;
        if (chips.length <= maxShown + 1) return chips;
        const first = chips.slice(0, maxShown);
        return chosen < maxShown ? first : [...first.slice(0, maxShown - 1), chips[chosen] as VersionChip];
    };
    const page = game({ versions: chips, ...(waiting ? OPENING : {}), ...overrides });
    return (
        <Providers>
            <HeroPage
                game={page}
                crumbs={[
                    { label: "Home", to: "/" },
                    { label: "Popular right now", to: "/popular" },
                    { label: page.name },
                ]}
                share={
                    <ShareButton
                        url="https://braindancegg.com/games/1"
                        title={page.name}
                        label={`Share ${page.name}`}
                        phoneIcon="shareNodes"
                    />
                }
                screen={screenFor(library, lists)}
                waiting={waiting}
                fold={fold}
                onSelectVersion={(chip) => setChosen(chip.id)}
            />
        </Providers>
    );
}

/** The page around the hero, which holds its sizes and its picture. */
function HeroPage(props: Omit<ComponentProps<typeof GameHero>, "picture">) {
    const picture = useHeroPicture(props.game.backdrop);
    return (
        <div
            className={classes(
                "bd-game-page",
                (picture.shown || props.game.expectsBackdrop) && "bd-game-page--picture",
            )}
            style={picture.style}
        >
            <GameHero {...props} picture={picture} />
        </div>
    );
}

function Providers({ children }: { children: ReactNode }) {
    // The story's own app carries the toolbar's theme, which the hero's app adds its routes and rules to.
    const outer = useApp();
    const app = useMemo(() => ({ ...outer, ...heroApp }) as BraindanceWeb, [outer]);
    return (
        <AppProvider app={app}>
            <ToastProvider>
                <EntryProvider entryKey={1}>{children}</EntryProvider>
            </ToastProvider>
        </AppProvider>
    );
}

/** Before a choice: the sliced Add to collection, Wishlist, Add to list, and Share on a computer. */
export const NotInLibrary = meta.story({ render: () => <Hero editions={2} /> });

/** One white button names the status, and the lists the game is on come under the row. */
export const Playing = meta.story({ render: () => <Hero library="Playing" lists={2} editions={2} /> });

/** On the wishlist: a pink heart and "On wishlist" in the same pill, and Add to collection is still the sliced one. */
export const OnWishlist = meta.story({ render: () => <Hero library="OnWishlist" editions={2} /> });

/** Signed out: the same pills lead to sign-in, with a line under them. */
export const SignedOut = meta.story({ render: () => <Hero library="SignedOut" editions={2} /> });

/** The account's answer is not here yet: two placeholders keep the row's size. */
export const Loading = meta.story({ render: () => <Hero library="Unknown" editions={2} /> });

/** The read failed: a pill that tries again. */
export const Failed = meta.story({ render: () => <Hero library="Failed" /> });

/** Four lists: the first two by name and "+2 more", which opens the rest in place. */
export const ManyLists = meta.story({ render: () => <Hero library="Playing" lists={4} editions={2} /> });

/** Seven editions fold behind "+3 more": four pills wide and two on a phone, the one in view among them. */
export const ManyEditions = meta.story({ render: () => <Hero editions={7} selected={5} /> });

/** Two editions never fold: "+1 more" would take the room the edition does. */
export const TwoEditions = meta.story({ render: () => <Hero editions={2} /> });

/** A long developer name, nine platforms and many editions: every list that grows, closed. */
export const Stress = meta.story({
    render: () => (
        <Hero
            library="Playing"
            lists={4}
            editions={7}
            overrides={{
                name: "Phantom Blade Zero: Sixty-Six Days, Complete Edition",
                developer: "Northwind Interactive Entertainment Studios Co., Ltd.",
                platformNames: [
                    "PC",
                    "PlayStation 5",
                    "Xbox Series X|S",
                    "PlayStation 4",
                    "Xbox One",
                    "Nintendo Switch 2",
                    "Nintendo Switch",
                    "macOS",
                    "Linux",
                ],
            }}
        />
    ),
});

/** A title of eighty characters wraps to three lines on a computer and shows its whole name on hover. */
export const LongTitle = meta.story({
    render: () => (
        <Hero
            overrides={{ name: "The Lord of the Rings: The Battle for Middle-earth II - The Rise of the Witch-king" }}
        />
    ),
});

/** A small picture fills the plate from edge to edge. In a window it is too small for, the hero shows none. */
export const SmallPicture = meta.story({
    render: () => <Hero library="OnWishlist" editions={2} overrides={{ backdrop: smallArt }} />,
});

/** Only one score shows, alone under the cover. */
export const OneScore = meta.story({
    render: () => (
        <Hero overrides={{ badges: [{ kind: { name: "UserScore" }, score: 89, status: null }] }} editions={2} />
    ),
});

/** No scores leaves no gap under the cover. */
export const NoScores = meta.story({ render: () => <Hero overrides={{ badges: [] }} editions={2} /> });

/** The page opens: the cover, the title and your row, with placeholders for the rest and room for the picture. */
export const Opening = meta.story({ render: () => <Hero waiting /> });

/** The page of a game known to have no picture opens without its room, so nothing moves up later. */
export const OpeningWithoutPicture = meta.story({
    render: () => <Hero waiting overrides={{ expectsBackdrop: false }} />,
});

/** The phone layout: Back and Share on the picture, the cover beside the title, the row under the cover. */
export const Phone = meta.story({
    globals: { viewport: { value: "mobile2", isRotated: false } },
    render: () => <Hero library="OnWishlist" lists={2} editions={2} />,
});

/** Early access over the title, a remake's origin under it, and a developer-less strap. */
export const EarlyAccessRemake = meta.story({
    render: () => (
        <Hero
            overrides={{
                name: "Rob Run",
                developer: null,
                badges: [
                    { kind: { name: "Status" }, status: { name: "EarlyAccess" }, score: null },
                    { kind: { name: "UserScore" }, score: 72, status: null },
                ],
                origin: {
                    relation: { name: "Of" },
                    kind: { name: "REMAKE" },
                    gameName: "Rob Run Classic",
                    path: "/games/2",
                },
            }}
        />
    ),
});

/** Without key art the hero closes up, and without a cover its space holds a plate. */
export const NoPictureNoCover = meta.story({
    render: () => <Hero library="Playing" lists={2} editions={2} overrides={{ backdrop: null, cover: null }} />,
});

/** A cover without key art: the hero closes up and the cover keeps its place. */
export const NoPicture = meta.story({
    render: () => <Hero library="Playing" lists={2} editions={2} overrides={{ backdrop: null }} />,
});
