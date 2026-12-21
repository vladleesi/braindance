// SPDX-License-Identifier: MPL-2.0

import type { GameKindKey, VersionChip } from "braindance";
import { useState } from "react";
import preview from "#storybook/preview";
import { strings } from "../../strings";
import { HeroFacts } from "./DetailParts";
import { Platforms } from "./GameHero";
import { Versions } from "./GameSections";
import "./detail.css";

const meta = preview.meta({
    title: "Game page/Editions and platforms",
    component: Versions,
});

/** Versions as the Kotlin facade gives them: the base game and its editions, with [selected] chosen. */
function versions(labels: string[], selected: number): VersionChip[] {
    return labels.map((label, index) => ({
        id: index,
        label: index === 0 ? null : label,
        kind: { name: index === 0 ? "GAME" : "EDITION" } as unknown as GameKindKey,
        selected: index === selected,
        path: `/games/${index}`,
    })) as unknown as VersionChip[];
}

/**
 * The fold the apps share, from Kotlin's foldedChoices: a phone shows the chosen one, a wider window six with the
 * chosen one among them, and all of them when at most one would be hidden. Repeated here only to feed the story.
 */
function fold(chips: VersionChip[], phone: boolean): VersionChip[] {
    const shown = phone ? 1 : 6;
    if (chips.length <= shown + 1) return chips;
    const selected = chips.findIndex((chip) => chip.selected);
    const first = chips.slice(0, shown);
    return selected < shown ? first : [...first.slice(0, shown - 1), chips[selected] as VersionChip];
}

function EditionsRow({ labels }: { labels: string[] }) {
    const [selected, setSelected] = useState(0);
    const chips = versions(labels, selected);
    return <Versions versions={chips} fold={(phone) => fold(chips, phone)} onSelect={(chip) => setSelected(chip.id)} />;
}

const MANY = [
    "Base game",
    "Collector's Edition",
    "Game of the Year Edition",
    "Complete Edition",
    "Free Next-Gen Update",
    "Remastered",
    "Digital Deluxe Edition",
    "Expansion Pass",
];

/**
 * Eight editions fold behind "Show N more": the chosen one on a phone, six in a wider window. Switch the viewport to
 * see both. "Show fewer" folds them again, and the chosen one always stays in sight.
 */
export const ManyEditions = meta.story({
    render: () => <EditionsRow labels={MANY} />,
});

/** Two editions are never folded: "Show 1 more" would take the room the edition does. */
export const TwoEditions = meta.story({
    render: () => <EditionsRow labels={MANY.slice(0, 2)} />,
});

/**
 * The hero's platforms: the first three by name and a "+N" pill that shows the rest in place. On a phone the pill
 * stays 24px tall, with an invisible 44px frame for a finger.
 */
export const ManyPlatforms = meta.story({
    render: () => (
        <HeroFacts
            facts={[
                {
                    key: "platforms",
                    label: strings.detail.platforms,
                    value: (
                        <Platforms
                            names={[
                                "Xbox Series X|S",
                                "PlayStation 4",
                                "Nintendo Switch 2",
                                "PC (Microsoft Windows)",
                                "PlayStation 5",
                                "Mac",
                                "Linux",
                            ]}
                        />
                    ),
                    shape: "wide",
                },
            ]}
        />
    ),
});
