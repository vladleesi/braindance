// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { RelatedGroupView } from "braindance";
import preview from "#storybook/preview";
import { Related } from "./GameSections";
import "./detail.css";
import "./gameHero.css";

const meta = preview.meta({ title: "Game page/Related" });

/** A group of related games in the category [category], each with its kind and year. */
function group(category: string, games: [title: string, kind: string, year: number][]): RelatedGroupView {
    return {
        category: { name: category },
        games: games.map(([title, kind, year], index) => ({
            id: index + 1,
            title,
            kind: { name: kind },
            year,
            cover: null,
            path: `/games/${index + 1}`,
        })),
    } as unknown as RelatedGroupView;
}

const expansions: [string, string, number][] = [
    ["Hearts of Stone", "EXPANSION", 2015],
    ["Blood and Wine", "EXPANSION", 2016],
];

/** Two kinds as option pills, the chosen one a ring, and more than four games behind Show all. */
export const TwoKinds = meta.story({
    render: () => (
        <Related
            groups={[
                group("Extras", [
                    ["New Quest: Scavenger Hunt: Wolf School Gear", "DLC", 2015],
                    ["New Quest: Fool's Gold", "DLC", 2015],
                    ["Alternative Look for Yennefer", "DLC", 2015],
                    ...expansions,
                ]),
                group("IncludedIn", [["The Witcher 3: Wild Hunt + Dark Souls III", "BUNDLE", 2018]]),
            ]}
        />
    ),
});

/** A game with one kind of related game has no pills. */
export const OneKind = meta.story({ render: () => <Related groups={[group("Extras", expansions)]} /> });
