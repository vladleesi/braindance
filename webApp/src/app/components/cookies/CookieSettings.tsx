// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { Suspense, useEffect, useState } from "react";
import { useVisitCounting } from "../../analytics/visitCounting";
import { retryableLazy } from "../../router/retryableLazy";
import { ErrorBoundary } from "../shell/ErrorBoundary";

/** The box and its words, with its own stylesheet, load when the box is first drawn and never with the first page. */
const box = retryableLazy(() => import("./CookieBox"));

/**
 * The box that asks whether visits may be counted, or shows the saved answer after "Cookie settings" was pressed. It is
 * a part of the shell that draws nothing when counting is off. The first question waits for the page's first content
 * and never takes the focus, and the code that draws it is a chunk of its own: a chunk that does not load leaves the
 * page as it was, with counting off, and loads again the next time "Cookie settings" is pressed. [aboveTabBar] says
 * that the phone layout shows its tab bar, which the box then clears. [onFirstAsk] tells the page root that the first
 * question is open, since it holds the screen's one BD.
 */
export function CookieSettings({
    aboveTabBar,
    onFirstAsk,
}: {
    aboveTabBar: boolean;
    onFirstAsk: (open: boolean) => void;
}) {
    const counting = useVisitCounting();
    const settled = useAfterFirstContent();
    const view = counting?.view;
    const mode = view?.box;
    if (!counting || !view || !mode) return null;
    // A press on "Cookie settings" opens the box at once. Only the first question waits.
    if (mode === "ask" && view.requests === 0 && !settled) return null;
    const Box = box.component;
    return (
        <ErrorBoundary resetKey={view.requests} onError={box.retry} fallback={() => null}>
            <Suspense fallback={null}>
                <Box
                    counting={counting.counting}
                    view={view}
                    mode={mode}
                    aboveTabBar={aboveTabBar}
                    onFirstAsk={onFirstAsk}
                />
            </Suspense>
        </ErrorBoundary>
    );
}

/** True once the page has loaded and the browser has a moment to spare, so the box never competes with first content. */
function useAfterFirstContent(): boolean {
    const [settled, setSettled] = useState(false);
    useEffect(() => {
        let live = true;
        const show = () => {
            if (live) setSettled(true);
        };
        const whenIdle = () => {
            if (typeof window.requestIdleCallback === "function") window.requestIdleCallback(show, { timeout: 1500 });
            else window.setTimeout(show, 200);
        };
        if (document.readyState === "complete") whenIdle();
        else window.addEventListener("load", whenIdle, { once: true });
        return () => {
            live = false;
            window.removeEventListener("load", whenIdle);
        };
    }, []);
    return settled;
}
