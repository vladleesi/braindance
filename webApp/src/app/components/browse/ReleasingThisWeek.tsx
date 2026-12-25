// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ErrorKind, ListKind, type LoadStatus, type ReleaseDayView } from "braindance";
import { useId } from "react";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { CardSkeleton } from "../ui/CardSkeleton";
import { Icon } from "../ui/Icon";
import { SectionHeader } from "../ui/SectionHeader";
import { EmptySection, FailedSection } from "../ui/SectionNotice";
import { useSideScroll } from "../ui/SideScroll";
import { Skeleton } from "../ui/Skeleton";
import { cardSizes, GameCover } from "./cards";
import "./releasingThisWeek.css";
import { weekStrings } from "./releasingThisWeekStrings";

const DAYS_IN_WEEK = 7;

let shortDates: Intl.DateTimeFormat | undefined;
let longDates: Intl.DateTimeFormat | undefined;

/** A Kotlin ISO date such as 2026-12-11 as that day's midnight in the device's zone, which Kotlin read it in. */
function localDate(iso: string): Date {
    const [year = 0, month = 1, day = 1] = iso.split("-").map(Number);
    return new Date(year, month - 1, day);
}

function addDays(date: Date, days: number): Date {
    return new Date(date.getFullYear(), date.getMonth(), date.getDate() + days);
}

/** "Dec 11", in English as the rest of the app's text. */
function shortDate(date: Date): string {
    shortDates ??= new Intl.DateTimeFormat("en-US", { month: "short", day: "numeric" });
    return shortDates.format(date);
}

/** "December 11". */
function longDate(date: Date): string {
    longDates ??= new Intl.DateTimeFormat("en-US", { month: "long", day: "numeric" });
    return longDates.format(date);
}

/**
 * The week [day] belongs to, from today through six days later, as "Dec 11 – 17", or "Dec 29 – Jan 4" across a month,
 * and its last day as "Dec 17".
 */
export function weekOf(day: ReleaseDayView): { range: string; lastDay: string } {
    const start = addDays(localDate(day.date), -day.daysFromToday);
    const end = addDays(start, DAYS_IN_WEEK - 1);
    const lastDay = shortDate(end);
    const sameMonth = start.getMonth() === end.getMonth();
    return { range: `${shortDate(start)} – ${sameMonth ? end.getDate() : lastDay}`, lastDay };
}

/** The days that stand in while the week loads, by how many covers each shows. */
const PLACEHOLDER_DAYS = [2, 2, 3, 2].map((covers, index) => ({ key: `placeholder-${index}`, covers }));

/**
 * Releasing this week on Home: the days from today through the next six that have games, each under its date, with
 * its first games and a tile that counts the rest. Today leads with the yellow Out today tag. The day's header stays
 * at the row's start while its games scroll past. The row ends with a note that the week ends there, so a quiet week
 * that fits on the screen does not end on empty space.
 */
export function ReleasingThisWeek({
    status,
    error,
    days,
    total,
    onRetry,
}: {
    status: LoadStatus;
    error: ErrorKind | null | undefined;
    days: readonly ReleaseDayView[];
    /** Every game out this week, or null until it has loaded. */
    total: number | null;
    onRetry: () => void;
}) {
    const { routes } = useApp();
    const id = useId();
    const { rowRef, controls } = useSideScroll(strings.scrollRow);
    const loading = status.name === "Loading";
    const ready = status.name === "Ready";
    const first = ready ? days[0] : undefined;
    const week = first ? weekOf(first) : null;
    return (
        <section
            className="bd-this-week"
            aria-labelledby={id}
            aria-busy={loading || undefined}
            data-shelf-status={status.name}
        >
            <SectionHeader
                id={id}
                title={strings.releasingThisWeek}
                note={week && total !== null ? weekStrings.rangeAndCount(week.range, total) : null}
                seeAll={routes.releases()}
                controls={ready ? controls : null}
            />
            {loading && (
                <div className="bd-this-week__row bd-edge-scroll" aria-hidden="true">
                    {PLACEHOLDER_DAYS.map(({ key, covers }) => (
                        <div key={key} className="bd-this-week__day">
                            <div className="bd-this-week__head bd-this-week__head--placeholder">
                                <Skeleton className="bd-this-week__number-placeholder" />
                                <Skeleton className="bd-this-week__name-placeholder" />
                            </div>
                            <div className="bd-this-week__games">
                                {Array.from({ length: covers }, (_, cover) => `placeholder-${cover}`).map((key) => (
                                    <div key={key} className="bd-this-week__game">
                                        <CardSkeleton shape="coverTitle" />
                                    </div>
                                ))}
                            </div>
                        </div>
                    ))}
                </div>
            )}
            {status.name === "Failed" && <FailedSection error={error} onRetry={onRetry} />}
            {status.name === "Empty" && <EmptySection />}
            {ready && (
                <ol ref={rowRef} className="bd-this-week__row bd-edge-scroll">
                    {days.map((day) => {
                        const weekday = weekStrings.weekdays[day.weekday] ?? "";
                        const today = day.daysFromToday === 0;
                        const dayLabel = weekStrings.day(weekday, longDate(localDate(day.date)), day.gameCount);
                        return (
                            <li key={day.date} className="bd-this-week__day">
                                <h3 className="bd-visually-hidden">{today ? weekStrings.today(dayLabel) : dayLabel}</h3>
                                <DayHeader day={day} weekday={weekday} />
                                <ul className="bd-this-week__games">
                                    {day.games.map((game) => (
                                        <li key={game.id} className="bd-this-week__game">
                                            <GameCover game={game} sizes={cardSizes.weekCover} showLabel={false} />
                                        </li>
                                    ))}
                                    {day.more > 0 && (
                                        <li className="bd-this-week__game">
                                            <Link
                                                to={routes.releases()}
                                                className="bd-this-week__more"
                                                aria-label={
                                                    today
                                                        ? weekStrings.moreTodayDescription(day.more)
                                                        : weekStrings.moreOnDescription(day.more, weekday)
                                                }
                                            >
                                                <span className="bd-this-week__more-count">
                                                    {weekStrings.moreCount(day.more)}
                                                </span>
                                                <span className="bd-this-week__more-label">
                                                    {today ? weekStrings.moreToday : weekStrings.moreOn(weekday)}
                                                </span>
                                            </Link>
                                        </li>
                                    )}
                                </ul>
                            </li>
                        );
                    })}
                    {week && total !== null && (
                        <li className="bd-this-week__end">
                            <p className="bd-this-week__end-title">{weekStrings.endTitle}</p>
                            <p className="bd-this-week__end-body">{weekStrings.endBody(total, week.lastDay)}</p>
                            <Link
                                to={routes.list(ListKind.Anticipated)}
                                className="bd-text-link bd-text-link--right bd-this-week__end-link"
                            >
                                {weekStrings.seeAnticipated}
                                <Icon name="chevronRight" size={16} strokeWidth={2} />
                            </Link>
                        </li>
                    )}
                </ol>
            )}
        </section>
    );
}

/**
 * A day's date in large italic numerals, then Out today and the weekday for today, or the weekday and how far off it
 * is for another day, then a rule to the end of the day's games. The day's hidden heading says all of it for screen
 * readers.
 */
function DayHeader({ day, weekday }: { day: ReleaseDayView; weekday: string }) {
    const today = day.daysFromToday === 0;
    const distance = day.daysFromToday === 1 ? weekStrings.tomorrow : weekStrings.inDays(day.daysFromToday);
    return (
        <div className="bd-this-week__head" aria-hidden="true">
            <div className="bd-this-week__date">
                <span className="bd-this-week__number">{localDate(day.date).getDate()}</span>
                <span className="bd-this-week__when">
                    {today ? (
                        <span className="bd-slant bd-this-week__today">
                            <span className="bd-slant__text">{weekStrings.outToday}</span>
                        </span>
                    ) : (
                        <span className="bd-this-week__weekday">{weekday}</span>
                    )}
                    <span className="bd-this-week__distance">{today ? weekday : distance}</span>
                </span>
            </div>
            <span className="bd-this-week__rule" />
        </div>
    );
}
