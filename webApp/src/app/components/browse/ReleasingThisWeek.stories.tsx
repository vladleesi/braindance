// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type BraindanceWeb, ErrorKind, type GameCard, LoadStatus, type ReleaseDayView } from "braindance";
import type { ReactNode } from "react";
import preview from "#storybook/preview";
import { AppProvider } from "../../bridge/AppContext";
import { ReleasingThisWeek } from "./ReleasingThisWeek";

/** The routes the section opens: Releases for See all and the more tile, Most anticipated from the end note. */
const weekApp = {
    routes: {
        releases: () => "/releases",
        list: () => "/anticipated",
    },
} as unknown as BraindanceWeb;

function WeekApp({ children }: { children: ReactNode }) {
    return <AppProvider app={weekApp}>{children}</AppProvider>;
}

/** A game with no cover, so the story shows the cover's plate instead of reaching IGDB. */
const game = (id: number, title: string) => ({ id, title, path: `/games/${id}`, image: null }) as unknown as GameCard;

const WEEKDAYS = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"];

/** A day of the week from Friday, December 11, 2026, as Kotlin groups it. ReleaseDayView has no public constructor. */
function day(daysFromToday: number, titles: string[], more = 0): ReleaseDayView {
    return {
        date: `2026-12-${11 + daysFromToday}`,
        weekday: WEEKDAYS[(4 + daysFromToday) % 7],
        daysFromToday,
        games: titles.map((title, index) => game(daysFromToday * 10 + index + 1, title)),
        more,
        gameCount: titles.length + more,
    } as unknown as ReleaseDayView;
}

/** The board's week: two games today, then three later days, ten games in all. */
const week = [
    day(0, ["Path of Exile 2", "OctaRace"]),
    day(3, ["Silver Palace", "Kugle"]),
    day(4, ["Sandcastle", "Sanitarium Enhanced"]),
    day(5, ["Fakutori", "Cursed Words", "Log.in", "Replaced"]),
];

const meta = preview.meta({
    title: "Home/Releasing this week",
    component: ReleasingThisWeek,
    args: { status: LoadStatus.Ready, error: null, days: week, total: 10, onRetry: () => {} },
    decorators: [(Story) => <WeekApp>{Story()}</WeekApp>],
});

/** The WebReleaseWeek board: each day under its date, today tagged, and the note that ends the week. */
export const Week = meta.story({});

/** A busy day shows its first four games and a tile for the rest, which opens Releases. */
export const BusyDay = meta.story({
    args: {
        days: [day(0, ["Path of Exile 2", "OctaRace", "Kugle", "Fakutori"], 5), day(1, ["Silver Palace"])],
        total: 10,
    },
});

/** Placeholder days while the week loads, the same height as loaded days, so nothing moves when it arrives. */
export const Loading = meta.story({ args: { status: LoadStatus.Loading, days: [], total: null } });

/** No game releases this week. */
export const Empty = meta.story({ args: { status: LoadStatus.Empty, days: [], total: 0 } });

/** The week could not load, with a retry. */
export const Failed = meta.story({
    args: { status: LoadStatus.Failed, error: ErrorKind.Network, days: [], total: null },
});
