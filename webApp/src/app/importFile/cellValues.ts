// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// What the text of one cell says, as a number, a score, a playtime, a day, or a game number. Each takes a cell on one
// line, looks at its length first, and gives null for what it cannot read. Nothing here guesses.

const MAX_GAME_ID = 2_147_483_647;
const NUMBER = /^\d+(?:[.,]\d+)?$/;
const SCORE = /^(\d+(?:[.,]\d+)?) ?(?:(%)|\/ ?(\d+(?:[.,]\d+)?))?$/;
const PLAYTIME =
    /^(?:(\d+(?:[.,]\d+)?) ?(?:h|hr|hrs|hour|hours))? ?(?:(\d+(?:[.,]\d+)?) ?(?:m|min|mins|minute|minutes))?$/;
/** A comma before three digits may group thousands, so it is not read either way. */
const GROUPED = /^\d{1,3}(?:,\d{3})+$/;

/** A dot before three digits groups thousands where the same column writes its decimals with a comma. */
const DOT_GROUPED = /\d\.\d{3}(?!\d)/;
const DECIMAL_COMMA = /\d,\d{1,2}(?!\d)/;
/** A time of day, with or without seconds, the half of the day, and a zone. */
const TIME = /^\d{1,2}:\d{2}(?::\d{2}(?:[.,]\d+)?)?(?: ?[ap]\.?m\.?)?(?: ?(?:z|utc|gmt|[+-]\d{1,2}(?::?\d{2})?))?$/i;

/** A month or a day as a date writes it. */
export const two = (value: number) => String(value).padStart(2, "0");

const toNumber = (digits: string) => Number(digits.replace(",", "."));

export interface Score {
    value: number;
    /** What the cell itself says the best score is, as in "8/10" or "85%". */
    outOf: number | null;
}

export function parseScore(text: string): Score | null {
    const match = text.length <= 20 ? SCORE.exec(text) : null;
    if (!match?.[1]) return null;
    const [, value, percent, best] = match;
    return { value: toNumber(value), outOf: percent ? 100 : best === undefined ? null : toNumber(best) };
}

/** `hours` when the cell names its unit, and `bare` when the column or the player has to. */
export type Playtime = { hours: number } | { bare: number };

export const hasDecimalComma = (text: string) => text.length <= 30 && DECIMAL_COMMA.test(text);

/** [commaDecimals] says that the column writes decimals with a comma. */
export function parsePlaytime(text: string, commaDecimals: boolean): Playtime | null {
    const value = text.toLowerCase();
    if (value.length > 30 || GROUPED.test(value) || (commaDecimals && DOT_GROUPED.test(value))) return null;
    if (NUMBER.test(value)) return { bare: toNumber(value) };
    if (value.includes(":")) {
        const parts = value.split(":");
        const [hours, minutes, seconds = 0] = parts.map((part) => (/^\d+$/.test(part) ? Number(part) : Number.NaN));
        if (parts.length > 3 || hours === undefined || minutes === undefined) return null;
        const total = hours + minutes / 60 + seconds / 3600;
        return Number.isFinite(total) && minutes < 60 && seconds < 60 ? { hours: total } : null;
    }
    const match = PLAYTIME.exec(value);
    if (!match || (match[1] === undefined && match[2] === undefined)) return null;
    if (GROUPED.test(match[1] ?? "") || GROUPED.test(match[2] ?? "")) return null;
    return { hours: toNumber(match[1] ?? "0") + toNumber(match[2] ?? "0") / 60 };
}

/**
 * Whether a playtime cell says the game was played. Only a digit above 0 does, whether or not the time can be read: a
 * wrong yes can turn games nobody started into completed ones.
 */
export const saysPlayed = (text: string) => /[1-9]/.test(text);

/** A day as YYYY-MM-DD, or null when the calendar has no such day. */
function day(year: number, month: number, dayOfMonth: number): string | null {
    if (month < 1 || month > 12 || dayOfMonth < 1) return null;
    if (dayOfMonth > new Date(Date.UTC(year, month, 0)).getUTCDate()) return null;
    // Four digits, so that the days compare as text.
    return `${String(year).padStart(4, "0")}-${two(month)}-${two(dayOfMonth)}`;
}

/** A day the cell settles, or one that reads differently with the day or the month first. */
export type DateText = { date: string } | { dayFirst: string | null; monthFirst: string | null };

const YEAR_FIRST = /^(\d{4})([-/])(\d{1,2})\2(\d{1,2})$/;
const DOTTED = /^(\d{1,2})\.(\d{1,2})\.(\d{4}|\d{2})$/;
const SLASHED = /^(\d{1,2})([-/])(\d{1,2})\2(\d{4}|\d{2})$/;

/**
 * A whole day of [text]. A time behind it is dropped, and the day is taken as written. A year of two digits, which
 * spreadsheets write, is this century up to next year and the last one after it.
 */
export function parseDate(text: string, thisYear: number): DateText | null {
    if (text.length > 40) return null;
    const timeAt = text.search(/[ T]/);
    if (timeAt >= 0 && !TIME.test(text.slice(timeAt + 1))) return null;
    const written = timeAt < 0 ? text : text.slice(0, timeAt);
    const year = (digits: string) => {
        const value = Number(digits);
        if (digits.length === 4) return value;
        return value <= (thisYear + 1) % 100 ? 2000 + value : 1900 + value;
    };
    const settled = (date: string | null) => (date ? { date } : null);
    const yearFirst = YEAR_FIRST.exec(written);
    if (yearFirst) return settled(day(Number(yearFirst[1]), Number(yearFirst[3]), Number(yearFirst[4])));
    const dotted = DOTTED.exec(written);
    if (dotted?.[3]) return settled(day(year(dotted[3]), Number(dotted[2]), Number(dotted[1])));
    const slashed = SLASHED.exec(written);
    // "24-03-15" can be the year first or the day first, so with dashes only a year of four digits is read.
    if (!slashed?.[4] || (slashed[2] === "-" && slashed[4].length === 2)) return null;
    const [first, second, writtenYear] = [Number(slashed[1]), Number(slashed[3]), year(slashed[4])];
    const dayFirst = day(writtenYear, second, first);
    const monthFirst = day(writtenYear, first, second);
    return dayFirst || monthFirst ? { dayFirst, monthFirst } : null;
}

/** Whether a cell holds a number or a day, one that is not taken too, which the name of a column never is. */
export function isNumberOrDate(text: string): boolean {
    return (text.length <= 30 && (NUMBER.test(text) || SLASHED.test(text))) || parseDate(text, 0) !== null;
}

export function parseGameId(text: string): number | null {
    const value = /^\d{1,10}$/.test(text) ? Number(text) : 0;
    return value >= 1 && value <= MAX_GAME_ID ? value : null;
}

const YES = new Set(["yes", "true", "100%", "platinum", "mastered"]);

const NO = new Set(["no", "false", "0", "0%"]);

/** Whether a cell of an achievements column says that all of them are done. */
export const saysAll = (text: string) => YES.has(text.toLowerCase());
/** Whether it says that they are not, which is as clear an answer. */
export const saysNotAll = (text: string) => NO.has(text.toLowerCase());
