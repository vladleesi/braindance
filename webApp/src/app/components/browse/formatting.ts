// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    eventEnded,
    eventFuture,
    eventLive,
    eventToday,
    trendingReasonFullRelease,
    trendingReasonNewPlatform,
    trendingReasonNewRelease,
    trendingReasonNowOnPlatform,
    trendingReasonShowcased,
} from "../../generated/resourceStrings";

/** The words on the cards, some of which Home's banner and the giveaway page repeat. */
export const cardStrings = {
    labels: {
        NewRelease: trendingReasonNewRelease,
        FullRelease: trendingReasonFullRelease,
        Showcased: trendingReasonShowcased,
        NewPlatform: trendingReasonNewPlatform,
        ReleaseYear: "",
    },
    nowOnPlatform: trendingReasonNowOnPlatform,
    rank: (rank: number) => `Number ${rank}`,
    endsTomorrow: "Ends tomorrow",
    worth: "Worth",
    platforms: {
        PlayStation: "PlayStation",
        Xbox: "Xbox",
        PC: "PC",
        MacOS: "macOS",
        Switch: "Switch",
        IOS: "iOS",
        Android: "Android",
        Linux: "Linux",
        Other: "",
    },
    eventStatus: { Live: eventLive, Upcoming: eventFuture, Ended: eventEnded },
    eventToday: eventToday,
    eventInDays: (days: number) => (days === 1 ? "In 1 day" : `In ${days} days`),
};

/** A number as two digits, "01" to "99", and a longer one as it is, as ranks and dates are set. */
export function twoDigits(count: number): string {
    return String(count).padStart(2, "0");
}

/**
 * A Kotlin ISO date such as 2026-12-11 as that day's midnight in the device's zone, which Kotlin read it in. Reading it
 * with `new Date("2026-12-11")` would be UTC midnight, which is the evening before west of Greenwich.
 */
export function localDate(iso: string): Date {
    const [year = 0, month = 1, day = 1] = iso.split("-").map(Number);
    return new Date(year, month - 1, day);
}
