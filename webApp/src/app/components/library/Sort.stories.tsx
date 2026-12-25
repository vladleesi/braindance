// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { LibrarySortKey } from "braindance";
import { useState } from "react";
import preview from "#storybook/preview";
import { SortControl } from "./SortControl";
import "./library.css";

const meta = preview.meta({
    title: "Library/Sort",
    component: SortControl,
});

/** Sort keys as Kotlin names them. The control compares them by name alone. */
const key = (name: string) => ({ name }) as unknown as LibrarySortKey;

const SORTS = [
    { key: key("Added"), label: "Recently added" },
    { key: key("Name"), label: "Name" },
    { key: key("Release"), label: "Release date" },
];

/**
 * The library's sort: on a computer a list under the button, on a phone the design's "Sort by" sheet with Close and
 * the current sort checked. Switch the viewport to see both. A choice sorts at once and closes either.
 */
export const Sort = meta.story({
    render: function Sort() {
        const [current, setCurrent] = useState(SORTS[0]?.key as LibrarySortKey);
        return <SortControl sorts={SORTS} current={current} onSort={setCurrent} />;
    },
});
