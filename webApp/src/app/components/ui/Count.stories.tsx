// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { Count } from "./Count";

const meta = preview.meta({
    title: "UI/Count",
    component: Count,
});

/** A count beside a title: the number as a numeral, then its word, in one phrase. */
export const Games = meta.story({
    args: { number: "33", word: "games" },
});

/** One takes the singular. */
export const One = meta.story({
    args: { number: "1", word: "game" },
});

/** Kotlin formats the number, so a long one comes with its separator. */
export const Thousands = meta.story({
    args: { number: "12,480", word: "games" },
});

/** A search with more to load shows what it has found so far, with a plus. */
export const MoreToLoad = meta.story({
    args: { number: "100+", word: "games" },
});

/** The giveaways' count says what they are. */
export const Giveaways = meta.story({
    args: { number: "46", word: "free right now" },
});
