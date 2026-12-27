// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    BrowserClient,
    defaultStackParser,
    type ErrorEvent,
    type Exception,
    type ExhaustiveDataCollection,
    makeFetchTransport,
    Scope,
    type StackFrame,
} from "@sentry/browser";

/**
 * The Sentry client for error reports, loaded by `errorReports.ts` when the first error happens, so a page without an
 * error never downloads it. It is a client with only what the reports need: no default integrations, no global
 * handlers (the page's own two listeners see every error, and a second path would report twice), no breadcrumbs, no
 * sessions and no client reports. Everything that leaves is built by [cleanEvent] from an allowed list.
 */

/** A kind of error that carries nothing but its name on a report, unless its message is one of the fixed forms below. */
const ERROR_NAME = /^[A-Za-z][A-Za-z0-9_$]{0,60}$/;
/**
 * A function's name as the browsers write it, such as "Object.render" or "async load". Text with other words or signs
 * is not one, and could come from a message that looks like a line of the stack.
 */
const FUNCTION_NAME = /^(?:async |new |get |set )?[A-Za-z0-9_$.<>]{1,60}$/;
/** The built-in kinds whose messages describe the code and are matched against the fixed forms. */
const MESSAGE_KINDS = new Set(["TypeError", "ReferenceError", "RangeError"]);
const REACT_MESSAGE = /^Minified React error #\d+/;

/**
 * The fixed forms of the messages that browsers write for mistakes in the code, in Chrome's, Firefox's and Safari's
 * words. A message that matches one is reported as the form's own text, which holds no name and no value. The
 * browsers quote what the code did the mistake with: a property, a key, a string such as "Cannot create property 'x' on
 * string '<text>'", which can be something a player typed. So nothing of the message is kept but which form it is.
 */
const FIXED_FORMS: ReadonlyArray<readonly [RegExp, string]> = [
    [
        /Cannot read propert(?:y|ies) of (?:undefined|null)|can't access property|Cannot destructure/i,
        "Cannot read a property of undefined or null",
    ],
    [
        /Cannot set propert(?:y|ies) of (?:undefined|null)|can't assign to property/i,
        "Cannot set a property of undefined or null",
    ],
    [/Cannot create property .* on /i, "Cannot create a property on a value that is not an object"],
    [
        /Cannot use 'in' operator|Cannot use the 'in' operator|invalid 'in' operand/i,
        "Cannot use the in operator on a value that is not an object",
    ],
    [/is not a function|is not a constructor|is not callable/i, "A value is not a function"],
    [/is not iterable|is not async iterable|is not a valid iterator/i, "A value is not iterable"],
    [/is not defined/i, "A name is not defined"],
    [/before initialization/i, "A name is used before it is initialized"],
    [
        /(?:undefined|null) is not an object|is not an object \(evaluating|is undefined|is null/i,
        "A value is undefined or null",
    ],
    [/Assignment to constant variable|Attempted to assign to readonly property/i, "A constant is assigned to"],
    [/Maximum call stack size exceeded|too much recursion/i, "Maximum call stack size exceeded"],
    [/Invalid (?:array|string|typed array) length|Array buffer allocation failed/i, "A length is not valid"],
    [
        /^(?:Failed to fetch|Load failed|NetworkError when attempting to fetch resource\.?|Network request failed)$/i,
        "A request failed",
    ],
];

/**
 * Every category switched off, so nothing is collected by default, and written so that a category a Sentry upgrade
 * adds fails the type check until someone decides on it. Version 11 collects everything when this is left out.
 */
const DATA_COLLECTION = {
    userInfo: false,
    cookies: false,
    httpHeaders: { request: false, response: false },
    httpBodies: [],
    urlQueryParams: false,
    graphQL: { document: false, variables: false },
    genAI: { inputs: false, outputs: false },
    mcp: { inputs: false, outputs: false },
    databaseQueryData: false,
    queues: false,
    stackFrameVariables: false,
    frameContextLines: 0,
} satisfies ExhaustiveDataCollection;

/** The part of the address that every file of this site's build starts with. */
function ownAssetsPrefix(): string {
    return `${location.origin}${import.meta.env.BASE_URL}assets/`;
}

/** Keeps a frame only when its file is one of this site's own, so a browser extension's code never leaves. */
function ownFrame(frame: StackFrame): StackFrame | null {
    const file = frame.filename?.split(/[?#]/, 1)[0];
    if (!file?.startsWith(ownAssetsPrefix())) return null;
    const kept: StackFrame = { filename: file };
    if (frame.function !== undefined && FUNCTION_NAME.test(frame.function)) kept.function = frame.function;
    if (frame.lineno !== undefined) kept.lineno = frame.lineno;
    if (frame.colno !== undefined) kept.colno = frame.colno;
    return kept;
}

/**
 * The message a report may keep, or undefined for none. Only the three built-in kinds that describe the code keep one,
 * and only as the fixed text of the form it matches ([FIXED_FORMS]), never as the browser wrote it. React's minified
 * errors keep their number. Every other message is left out, such as a failed request's or a rejected answer's, which
 * can hold what someone searched for or part of an answer.
 */
export function safeMessage(type: string, message: unknown): string | undefined {
    if (typeof message !== "string") return undefined;
    const react = REACT_MESSAGE.exec(message);
    if (react) return react[0];
    if (!MESSAGE_KINDS.has(type)) return undefined;
    return FIXED_FORMS.find(([form]) => form.test(message))?.[1];
}

/**
 * The event that leaves for [event], or null to send nothing. It is built new and copies nothing else from the
 * original: no address, request, breadcrumbs, user, contexts or extra data. An error with no frame in this site's own
 * files is not ours to report.
 */
export function cleanEvent(event: ErrorEvent): ErrorEvent | null {
    const original = event.exception?.values?.[0];
    if (!original) return null;
    const frames = (original.stacktrace?.frames ?? []).flatMap((frame) => ownFrame(frame) ?? []);
    if (frames.length === 0) return null;
    const type = original.type !== undefined && ERROR_NAME.test(original.type) ? original.type : "Error";
    const exception: Exception = { type, stacktrace: { frames } };
    const value = safeMessage(type, original.value);
    if (value !== undefined) exception.value = value;
    const tags: Record<string, string> = {};
    for (const name of ["page", "commit"]) {
        const tag = event.tags?.[name];
        if (typeof tag === "string") tags[name] = tag;
    }
    const clean: ErrorEvent = {
        type: undefined,
        platform: "javascript",
        level: "error",
        tags,
        exception: { values: [exception] },
    };
    if (event.event_id) clean.event_id = event.event_id;
    if (event.timestamp !== undefined) clean.timestamp = event.timestamp;
    if (event.release !== undefined) clean.release = event.release;
    if (event.environment !== undefined) clean.environment = event.environment;
    return clean;
}

type MakeTransport = typeof makeFetchTransport;

/** The client for this build's DSN, release and environment. [makeTransport] is for tests. */
export function createClient(makeTransport: MakeTransport = makeFetchTransport): BrowserClient {
    const client = new BrowserClient({
        dsn: import.meta.env.VITE_SENTRY_DSN,
        release: `braindance-web@${import.meta.env.VITE_APP_VERSION}`,
        environment: import.meta.env.VITE_STAGING === "true" ? "staging" : "production",
        transport: makeTransport,
        stackParser: defaultStackParser,
        integrations: [],
        sendClientReports: false,
        dataCollection: DATA_COLLECTION,
        beforeSend: cleanEvent,
    });
    client.init();
    return client;
}

let client: BrowserClient | undefined;

/** Reports [error], which happened on the page of kind [page] or on none when the page did not start. */
export function capture(error: unknown, page: string | null): void {
    client ??= createClient();
    const scope = new Scope();
    scope.setTag("page", page ?? "none");
    const commit = import.meta.env.VITE_SOURCE_COMMIT;
    if (commit) scope.setTag("commit", commit);
    client.captureException(error, undefined, scope);
}
