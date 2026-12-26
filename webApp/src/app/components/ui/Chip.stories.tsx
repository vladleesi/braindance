// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useState } from "react";
import { fn } from "storybook/test";
import preview from "#storybook/preview";
import { Chip, RadioChip, TabChip } from "./Chip";
import { Tag } from "./Tag";

const meta = preview.meta({
    title: "UI/Chip",
    component: Chip,
    args: { children: "Shooter", selected: false, onClick: fn() },
});

/** A selectable chip. The selected one has the inverse fill and a check, never the trail. */
export const Default = meta.story({});

export const Selected = meta.story({ args: { selected: true } });

const genres = ["Shooter", "Role-playing (RPG)", "Adventure", "Strategy", "Indie"];

/** A filter row: press a chip to select it. */
export const FilterRow = meta.story({
    render: function FilterRow() {
        const [picked, setPicked] = useState(new Set(["Adventure"]));
        const toggle = (genre: string) => {
            const next = new Set(picked);
            if (!next.delete(genre)) next.add(genre);
            setPicked(next);
        };
        return (
            <div className="sb-row">
                {genres.map((genre) => (
                    <Chip key={genre} selected={picked.has(genre)} onClick={() => toggle(genre)}>
                        {genre}
                    </Chip>
                ))}
            </div>
        );
    },
});

/** A game's editions: radios drawn as chips. The arrow keys move between them. */
export const Radios = meta.story({
    render: function Radios() {
        const editions = ["Base game", "Ultimate Edition", "Collector's Edition"];
        const [picked, setPicked] = useState(editions[0]);
        return (
            <div className="sb-row" role="radiogroup" aria-label="Versions">
                {editions.map((edition) => (
                    <RadioChip
                        key={edition}
                        name="versions"
                        value={edition}
                        checked={picked === edition}
                        onSelect={() => setPicked(edition)}
                    >
                        {edition}
                    </RadioChip>
                ))}
            </div>
        );
    },
});

/** Tabs drawn as chips, with a count, as a game's related releases. */
export const Tabs = meta.story({
    render: function Tabs() {
        const groups = [
            { name: "DLCs", count: 3 },
            { name: "Expansions", count: 1 },
            { name: "Remasters", count: 2 },
        ];
        const [shown, setShown] = useState(0);
        return (
            <div className="sb-row" role="tablist" aria-label="Related">
                {groups.map((group, index) => (
                    <TabChip
                        key={group.name}
                        selected={index === shown}
                        count={group.count}
                        onClick={() => setShown(index)}
                    >
                        {group.name}
                    </TabChip>
                ))}
            </div>
        );
    },
});

/**
 * The one slanted label. Yellow stands out, an outline is a quiet state on a surface, and ink is a quiet label on a
 * picture. A rank is set a little larger, and the small size is for Alpha and New.
 */
export const Tags = meta.story({
    render: () => (
        <div className="sb-row">
            <Tag tone="yellow">Out today</Tag>
            <Tag tone="yellow" rank>
                01
            </Tag>
            <Tag>Coming soon</Tag>
            <Tag tone="ink">DLC</Tag>
            <Tag size="sm">Alpha</Tag>
            <Tag tone="yellow" size="sm">
                New
            </Tag>
        </div>
    ),
});
