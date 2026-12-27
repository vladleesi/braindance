// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { releaseDayTomorrow } from "../../generated/resourceStrings";
import {
    eventInDays,
    releaseWeekDayDescription,
    releaseWeekEndBody,
    releaseWeekEndTitle,
    releaseWeekGames,
    releaseWeekMoreCount,
    releaseWeekMoreOn,
    releaseWeekMoreOnDescription,
    releaseWeekMoreToday,
    releaseWeekMoreTodayDescription,
    releaseWeekOutToday,
    releaseWeekRangeAndCount,
    releaseWeekSeeAnticipated,
    releaseWeekTodayDescription,
    weekdayFriday,
    weekdayMonday,
    weekdaySaturday,
    weekdaySunday,
    weekdayThursday,
    weekdayTuesday,
    weekdayWednesday,
} from "../../generated/resourceStrings.home";

/** The words of Releasing this week on Home, which load with Home's chunk rather than the first download. */
export const weekStrings = {
    outToday: releaseWeekOutToday,
    tomorrow: releaseDayTomorrow,
    inDays: (days: number) => eventInDays(days, days),
    // "Dec 11 – 17 · 10 games", after the section title.
    rangeAndCount: (range: string, games: number) => releaseWeekRangeAndCount(range, releaseWeekGames(games, games)),
    day: (weekday: string, date: string, games: number) => releaseWeekDayDescription(games, weekday, date, games),
    today: (day: string) => releaseWeekTodayDescription(day),
    moreCount: releaseWeekMoreCount,
    moreToday: releaseWeekMoreToday,
    moreOn: releaseWeekMoreOn,
    moreTodayDescription: (more: number) => releaseWeekMoreTodayDescription(more, more),
    moreOnDescription: (more: number, weekday: string) => releaseWeekMoreOnDescription(more, more, weekday),
    endTitle: releaseWeekEndTitle,
    endBody: (games: number, lastDay: string) => releaseWeekEndBody(games, games, lastDay),
    seeAnticipated: releaseWeekSeeAnticipated,
    // A weekday as Kotlin names it, such as FRIDAY.
    weekdays: {
        MONDAY: weekdayMonday,
        TUESDAY: weekdayTuesday,
        WEDNESDAY: weekdayWednesday,
        THURSDAY: weekdayThursday,
        FRIDAY: weekdayFriday,
        SATURDAY: weekdaySaturday,
        SUNDAY: weekdaySunday,
    } as Record<string, string>,
};
