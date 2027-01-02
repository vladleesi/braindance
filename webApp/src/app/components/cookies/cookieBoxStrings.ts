// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { COOKIE_LIFE_MONTHS } from "../../analytics/cookieLife";
import { strings } from "../../strings";

/**
 * Every word of the cookie box, in the owner's voice, as the Cookie consent boards write them. They load with the box,
 * so a page that never shows it never downloads them. What the lines say must stay true: when what is sent or stored
 * changes, change the lines in the same release, and raise `AnalyticsChoice.TEXT_VERSION` so that everyone is asked
 * again. `cookieBoxStrings.test.ts` holds the numbers to the code, and the privacy policy says the same.
 */
export const cookieBoxStrings = {
    strapAsk: "From the developer",
    strapSettings: strings.cookieSettings,
    titleAsk: "May I count your visit?",
    titleOn: "Analytics is on",
    titleOff: "Analytics is off",
    why:
        "I build Braindance on my own. Google Analytics would show me which pages people use and what to fix next. " +
        "It keeps cookies in your browser, so it is off until you allow it.",
    whyKeep: "No is fine: everything works the same.",
    allowedOn: (day: string) => `You allowed Google Analytics on ${day}.`,
    deniedOn: (day: string) => `You said no on ${day}, so nothing is stored for analytics.`,
    whatGetsStored: "What gets stored",
    noThanks: "No thanks",
    allow: "Allow analytics",
    turnOff: "Turn off",
    keepOn: "Keep on",
    keepOff: "Keep off",
    close: strings.close,
    changeAnyTime: "Change it any time in Cookie settings.",
    privacyPolicy: strings.privacyPolicy,

    analyticsHeading: "Google Analytics",
    optional: "Optional",
    stores: "Stores",
    storesBefore: "Two cookies,",
    storesBetween: "and",
    storesAfter: `, with a random number for this browser. Kept up to ${COOKIE_LIFE_MONTHS} months.`,
    cookieNames: ["_ga", "_ga_…"],
    shows: "Shows me",
    showsText:
        "Pages opened, searches, sign-ins, games and lists added, how big an import was and where it came from, " +
        "what you share or make public, " +
        "links you open, the link or video that brought you, your country and kind of device, " +
        "and whether you come back.",
    doesNot: "Does not",
    doesNotText: "Send the words you search for, link visits to your account, show ads or sell anything.",

    neededHeading: "Needed to run the site",
    alwaysOn: "Always on",
    settings: "Settings",
    settingsText: "Your theme, grid or list view, the last What’s new you opened, and notes you closed.",
    signIn: "Sign-in",
    signInText: "A secure cookie that scripts cannot read, if you have an account.",
    thisAnswer: "This answer",
    thisAnswerText: "So I don’t ask you again.",

    thanksOn: "Thanks. Analytics is on.",
    undo: "Undo",
    staysOff: "OK. Analytics stays off.",
} as const;

/** A saved day such as 2026-12-11 as "Dec 11, 2026". The day is a UTC day, so it is never moved by the time zone. */
export function savedDay(isoDay: string): string {
    const date = new Date(`${isoDay}T00:00:00Z`);
    return Number.isNaN(date.getTime())
        ? isoDay
        : date.toLocaleDateString("en-US", { month: "short", day: "numeric", year: "numeric", timeZone: "UTC" });
}
