// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useState } from "react";
import { Panel } from "../components/browse/ComingSoon";
import { SoonButton, usePhoneLayout } from "../components/browse/PageParts";
import { releaseWeek } from "../components/browse/releaseWeek";
import { useToast } from "../components/shell/Toast";
import { Chip } from "../components/ui/Chip";
import { classes } from "../components/ui/classes";
import type { PageProps } from "../router/pages";
import { strings } from "../strings";
import { PlannedPage } from "./PlannedParts";

/** The release calendar's preview: this week's dates from Kotlin, the month controls and filters to come, the agenda. */
export default function ReleasesPage(_: PageProps) {
    const phone = usePhoneLayout();
    const toast = useToast();
    // The week is read once when the page opens; the preview has nothing that changes with the day.
    const [week] = useState(() => releaseWeek());
    const filters = [strings.releases.all, strings.releases.wishlist, strings.releases.events];
    return (
        <PlannedPage
            title={strings.pages.Releases}
            action={
                <SoonButton icon="filter" label={strings.releases.filter} note={strings.releases.filterComingSoon} />
            }
            phoneAction={
                <SoonButton
                    round
                    tone="bare"
                    icon="filter"
                    label={strings.releases.filter}
                    note={strings.releases.filterComingSoon}
                />
            }
        >
            <div className="bd-calendar-head">
                <div className="bd-month">
                    <SoonButton
                        round
                        icon="chevronLeft"
                        label={strings.releases.previousMonth}
                        note={strings.releases.previousMonth}
                    />
                    <div className="bd-month__label">
                        <span className="bd-month__name">{week.month}</span>
                        <span className="bd-month__note">{strings.releases.thisMonth}</span>
                    </div>
                    <SoonButton
                        round
                        icon="chevronRight"
                        label={strings.releases.nextMonth}
                        note={strings.releases.nextMonth}
                    />
                </div>
                {!phone && <ReleaseFilters filters={filters} onSoon={() => toast(strings.releases.filterComingSoon)} />}
            </div>
            <ol className="bd-week" aria-hidden="true">
                {week.days.map((day) => (
                    <li key={day.dayOfMonth} className="bd-week__day">
                        <span className="bd-week__name">{phone ? day.narrowWeekday : day.weekday}</span>
                        <span className={classes("bd-week__date", day.today && "is-today")}>{day.dayOfMonth}</span>
                    </li>
                ))}
            </ol>
            {phone && <ReleaseFilters filters={filters} onSoon={() => toast(strings.releases.filterComingSoon)} />}
            <Panel icon="calendar" soon title={strings.releases.title} description={strings.releases.description} />
        </PlannedPage>
    );
}

/** All games, Wishlist, and Events: only All games works yet, so the others say they are coming. */
function ReleaseFilters({ filters, onSoon }: { filters: string[]; onSoon: () => void }) {
    return (
        <div className="bd-chips">
            {filters.map((label, index) => (
                <Chip key={label} selected={index === 0} onClick={index === 0 ? undefined : onSoon}>
                    {label}
                </Chip>
            ))}
        </div>
    );
}
