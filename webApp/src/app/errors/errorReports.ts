// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * Error reports. Two listeners see every uncaught error and unhandled rejection of the page, and `report` is for the
 * errors React catches and the failed start. The Sentry client loads on the first error, so a page without one never
 * downloads it and never contacts Sentry. A build without a DSN registers nothing. Reports do not depend on the choice
 * about counting visits, and they store nothing in the browser.
 *
 * The cost of loading late: an error caused by a lost connection, or by a chunk that a new deploy removed, may not be
 * able to load the reporter either, and then it goes unreported.
 */

/** What one page load may report, so a loop of errors never becomes a flood of requests. */
export const MAX_REPORTS = 5;

type Capture = (error: unknown, page: string | null) => void;
type LoadReporter = () => Promise<{ capture: Capture }>;

let reports = 0;
let pageName: () => string | null = () => null;
let loadReporter: LoadReporter = () => import("./sentry");

/**
 * Starts listening and gives back the function that stops, for tests. [page] names the kind of page open when an error
 * happens, or null when none started. [load] is for tests. Without a DSN in the build nothing is registered.
 */
export function listenForErrors(page: () => string | null, load: LoadReporter = () => import("./sentry")): () => void {
    reports = 0;
    if (!import.meta.env.VITE_SENTRY_DSN) return () => {};
    pageName = page;
    loadReporter = load;
    const onError = (event: ErrorEvent) => {
        // A script that failed to load raises this event with no error in it, and has nothing to report.
        if (event.error != null) report(event.error);
    };
    const onRejection = (event: PromiseRejectionEvent) => report(event.reason);
    window.addEventListener("error", onError);
    window.addEventListener("unhandledrejection", onRejection);
    return () => {
        window.removeEventListener("error", onError);
        window.removeEventListener("unhandledrejection", onRejection);
    };
}

/**
 * Whether [error] has a frame in this site's own files. Others, such as a browser extension's, are not ours to report,
 * so they neither load the reporter nor use up what one page load may send. The reporter checks again, since this reads
 * the stack as text, which every browser writes with the files' addresses.
 */
function isOurs(error: unknown): boolean {
    try {
        const stack = error instanceof Error ? error.stack : undefined;
        return (
            typeof stack === "string" && stack.includes(`${window.location.origin}${import.meta.env.BASE_URL}assets/`)
        );
    } catch {
        return false;
    }
}

/**
 * Reports [error], at most [MAX_REPORTS] times per page load. It never throws and never raises another error: a failed
 * download of the reporter is swallowed, and the next error tries again.
 */
export function report(error: unknown): void {
    if (!import.meta.env.VITE_SENTRY_DSN || reports >= MAX_REPORTS || !isOurs(error)) return;
    reports += 1;
    let page: string | null = null;
    try {
        page = pageName();
    } catch {
        // The page's name is only a tag.
    }
    loadReporter()
        .then((reporter) => reporter.capture(error, page))
        .catch(() => {});
}
