// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useMemo, useState } from "react";
import { SoonButton } from "../components/browse/PageParts";
import { PlannedPanel } from "../components/browse/PlannedPanel";
import { releaseWeek } from "../components/browse/releaseWeek";
import { WeekList } from "../components/browse/WeekList";
import { useToast } from "../components/shell/Toast";
import { IconButton } from "../components/ui/Button";
import { Chip } from "../components/ui/Chip";
import type { PageProps } from "../router/pages";
import { strings } from "../strings";
import { PlannedPage } from "./PlannedParts";

/**
 * The release calendar's preview: the week of a month that its two buttons choose, the filters and the agenda to come.
 * It opens on this week, as the device's clock read it then, and starts there again on every visit.
 */
export default function ReleasesPage(_: PageProps) {
    const toast = useToast();
    // Today is read once, so a page that stays open past midnight keeps showing the day it was opened on.
    const [today] = useState(() => new Date());
    const [monthsAway, setMonthsAway] = useState(0);
    const week = useMemo(() => releaseWeek(today, undefined, monthsAway), [today, monthsAway]);
    const filters = [strings.releases.all, strings.releases.wishlist, strings.releases.events];
    return (
        <PlannedPage
            title={strings.pages.Releases}
            kicker={week.month}
            kickerChanges
            headActions={
                <>
                    <IconButton
                        icon="chevronLeft"
                        label={strings.releases.previousMonth}
                        tone="filled"
                        iconSize={18}
                        iconStrokeWidth={2}
                        onClick={() => setMonthsAway((months) => months - 1)}
                    />
                    <IconButton
                        icon="chevronRight"
                        label={strings.releases.nextMonth}
                        tone="filled"
                        iconSize={18}
                        iconStrokeWidth={2}
                        onClick={() => setMonthsAway((months) => months + 1)}
                    />
                </>
            }
            chips={filters.map((label, index) => (
                <Chip
                    key={label}
                    selected={index === 0}
                    onClick={index === 0 ? undefined : () => toast(strings.releases.filterComingSoon)}
                >
                    {label}
                </Chip>
            ))}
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
            lead={<WeekList week={week} />}
        >
            <PlannedPanel title={strings.releases.title} description={strings.releases.description} />
        </PlannedPage>
    );
}
