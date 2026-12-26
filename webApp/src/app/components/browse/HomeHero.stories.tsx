// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb, GameCard } from "braindance";
import type { ReactNode } from "react";
import preview from "#storybook/preview";
import { AppProvider } from "../../bridge/AppContext";
import { EntryProvider } from "../../router/RouterContext";
import { HomeHero } from "./HomeHero";
import type { HomeHeroModel } from "./heroModel";

/**
 * The few routes the hero opens. The theme stays with the story's own app, which the page around the hero reads. The
 * heading reads the router's entry, so the story gives it one.
 */
const heroApp = {
    routes: {
        discover: () => "/discover",
        releases: () => "/releases",
        events: () => "/events",
        list: () => "/giveaways",
        about: () => "/about",
    },
} as unknown as BraindanceWeb;

function HeroApp({ children }: { children: ReactNode }) {
    return (
        <AppProvider app={heroApp}>
            <EntryProvider entryKey={1}>{children}</EntryProvider>
        </AppProvider>
    );
}

/** A game with no cover, so the story shows the cover's plate instead of reaching IGDB. */
const game = (id: number, title: string) => ({ id, title, path: `/games/${id}`, image: null }) as unknown as GameCard;

/** The board's hero: two Popular covers, one Most anticipated, and today's counts. */
const hero = {
    covers: [
        { game: game(1, "Grand Theft Auto VI"), anticipated: false, rank: 1 },
        { game: game(2, "Phantom Blade Zero"), anticipated: false, rank: 2 },
        { game: game(3, "The Witcher IV"), anticipated: true, rank: 1 },
    ],
    outThisWeek: 10,
    freeGiveaways: 6,
    liveEvents: 1,
} satisfies HomeHeroModel;

const meta = preview.meta({
    title: "Home/Hero",
    component: HomeHero,
    args: { hero, phone: false },
    decorators: [(Story) => <HeroApp>{Story()}</HeroApp>],
});

/** A computer, as the WebHome board draws it. It follows the theme: white in the light theme. */
export const Desktop = meta.story({});

/**
 * A phone, as the WebMHome board draws it: covers on top without titles, two equal buttons, and short counts. Switch
 * the viewport to a phone to see its layout.
 */
export const Phone = meta.story({ args: { phone: true } });

/** A failed section leaves its count out. */
export const WithoutGiveaways = meta.story({ args: { hero: { ...hero, freeGiveaways: null } } });

/** Only one count is known, so the other two and their dividers are left out. */
export const OneCount = meta.story({ args: { hero: { ...hero, freeGiveaways: null, liveEvents: null } } });

/** No game has a cover, so the covers' block is left out and the text has the banner to itself. */
export const WithoutCovers = meta.story({ args: { hero: { ...hero, covers: [] } } });

/** A game far down Popular shows its real place, in three digits from 100. */
export const LongRanks = meta.story({
    args: {
        hero: {
            ...hero,
            covers: [
                { game: game(1, "Grand Theft Auto VI"), anticipated: false, rank: 7 },
                { game: game(2, "Phantom Blade Zero"), anticipated: false, rank: 42 },
                { game: game(3, "The Witcher IV"), anticipated: true, rank: 100 },
            ],
        },
    },
});

/** While Home's sections load: the words and the buttons, with room for the covers and the counts. */
export const Loading = meta.story({ args: { hero: null } });
