// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useLayoutEffect, useRef } from "react";
import { useMediaQuery } from "../shell/useMediaQuery";
import { classes } from "../ui/classes";
import { Tag } from "../ui/Tag";
import type { ReleaseWeek } from "./releaseWeek";
import { releasesStrings } from "./releaseWeek";

/** The window sizes where the week is a row that scrolls sideways: 104px cells, and no room for seven of them. */
const SCROLLING_WEEK_QUERY = "(width < 47.5em)";

/**
 * The days of [week] as Releases draws them: a list named for its month, read as "Mon 7", with today's cell marked
 * for the eye and for `aria-current`. A cell is never a link or a button. Where the row scrolls sideways it takes
 * keyboard focus, so the arrow keys scroll it, and it opens with today's cell, or the month's 1st, in view.
 */
export function WeekList({ week }: { week: ReleaseWeek }) {
    const list = useRef<HTMLOListElement>(null);
    const scrolls = useMediaQuery(SCROLLING_WEEK_QUERY);
    useLayoutEffect(() => {
        if (!scrolls) return;
        // Today when it is in the week, and otherwise the 1st of the month that the week was drawn for.
        const today = week.days.findIndex((day) => day.today);
        showCell(list.current, today >= 0 ? today : week.days.findIndex((day) => day.dayOfMonth === 1));
    }, [scrolls, week]);
    return (
        <ol
            ref={list}
            className="bd-week bd-edge-scroll"
            aria-label={releasesStrings.weekIn(week.month)}
            // A row that scrolls must be reachable without a mouse, and the arrow keys then scroll it.
            tabIndex={scrolls ? 0 : undefined}
        >
            {week.days.map((day) => (
                <li
                    key={day.dayOfMonth}
                    className={classes("bd-week__day", day.today && "is-today")}
                    aria-current={day.today ? "date" : undefined}
                >
                    <span className="bd-week__name">{day.weekday}</span>{" "}
                    <span className="bd-week__when">
                        <span className="bd-numeral bd-week__date">{day.dayOfMonth}</span>{" "}
                        {day.today && <Tag tone="yellow">{releasesStrings.today}</Tag>}
                    </span>
                </li>
            ))}
        </ol>
    );
}

/**
 * Sets the row's own scroll so that the cell at [index] is fully in view, and moves it no further than that. It never
 * scrolls the page, which `scrollIntoView` would.
 */
function showCell(list: HTMLOListElement | null, index: number) {
    const cell = list?.children[index];
    if (!list || !cell) return;
    const row = list.getBoundingClientRect();
    const box = cell.getBoundingClientRect();
    const style = getComputedStyle(list);
    const start = row.left + Number.parseFloat(style.paddingInlineStart || "0");
    const end = row.right - Number.parseFloat(style.paddingInlineEnd || "0");
    if (box.right > end) list.scrollLeft += box.right - end;
    else if (box.left < start) list.scrollLeft = Math.max(0, list.scrollLeft - (start - box.left));
}
