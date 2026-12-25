// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb, GameCard } from "braindance";
import type { ReactNode } from "react";
import preview from "#storybook/preview";
import { AppProvider } from "../../bridge/AppContext";
import { HomeHero } from "./HomeHero";
import type { HomeHeroModel } from "./heroModel";

/**
 * The few routes and links the hero opens. The theme stays with the story's own app, which the page around the hero
 * reads.
 */
const heroApp = {
    routes: {
        discover: () => "/discover",
        releases: () => "/releases",
        events: () => "/events",
        list: () => "/giveaways",
    },
    links: { about: "https://braindancegg.com/" },
} as unknown as BraindanceWeb;

function HeroApp({ children }: { children: ReactNode }) {
    return <AppProvider app={heroApp}>{children}</AppProvider>;
}

/** A game with no cover, so the story shows the cover's plate instead of reaching IGDB. */
const game = (id: number, title: string) => ({ id, title, path: `/games/${id}`, image: null }) as unknown as GameCard;

/** The board's hero: two Popular covers, one Most anticipated, and today's counts. */
const hero = {
    covers: [
        { game: game(1, "Grand Theft Auto VI"), anticipated: false },
        { game: game(2, "Phantom Blade Zero"), anticipated: false },
        { game: game(3, "The Witcher IV"), anticipated: true },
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

/** While Home's sections load: one placeholder in the hero's size, as the loading board has it. */
export const Loading = meta.story({ args: { hero: null } });
