// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { localDate, twoDigits } from "./formatting";

/**
 * The plate an event with no art shows: its day as a large numeral, with the month, a rule and the weekday beside it.
 * The card's line says the date to screen readers, so the plate is only a look. [iso] is Kotlin's day in the zone the
 * card's dates are written in. It fills the box of its picture, which is a card's or an event page's art.
 */
export function DatePlate({ iso }: { iso: string }) {
    const date = localDate(iso);
    return (
        <span className="bd-date-plate" aria-hidden="true">
            <span className="bd-numeral bd-date-plate__day">{twoDigits(date.getDate())}</span>
            <span className="bd-date-plate__when">
                <span className="bd-date-plate__month">{plateMonths.format(date)}</span>
                <span className="bd-date-plate__rule" />
                <span className="bd-date-plate__weekday">{plateWeekdays.format(date)}</span>
            </span>
        </span>
    );
}

const plateMonths = new Intl.DateTimeFormat("en-US", { month: "short" });
const plateWeekdays = new Intl.DateTimeFormat("en-US", { weekday: "long" });
