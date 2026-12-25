// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { fn } from "storybook/test";
import preview from "#storybook/preview";
import type { VisitCounting, VisitCountingView } from "../../analytics/visitCounting";
import { fixed, StoryApp } from "../../design/storyApp";
import { ToastProvider } from "../shell/Toast";
import CookieBox from "./CookieBox";

const links = { privacyPolicy: "https://example.test/privacy" };

const counting = (view: VisitCountingView): VisitCounting => ({
    view: fixed(view),
    choose: fn(),
    ask: fn(),
    close: fn(),
    opener: null,
});

const asking: VisitCountingView = { phase: "asking", box: "ask", answer: null, requests: 0 };
const on: VisitCountingView = {
    phase: "counting",
    box: "settings",
    answer: { isAllowed: true, on: "2026-12-11" },
    requests: 1,
};
const off: VisitCountingView = {
    phase: "denied",
    box: "settings",
    answer: { isAllowed: false, on: "2026-12-11" },
    requests: 1,
};

/**
 * The wide layout only: the box's phone rules and its limit of height follow the browser's window, which a story cannot
 * change, so the phone and short-window states are tried in the app (the V9 journey and its screenshots).
 *
 * The box is fixed to the window. A transform makes the frame its containing block, so a story shows it in a window of
 * the chosen size, with the page's own colour behind it, and never over Storybook.
 */
function Window({ width, height = 640, children }: { width: number; height?: number; children: ReactNode }) {
    return (
        <div
            style={{
                position: "relative",
                width,
                height,
                transform: "translateZ(0)",
                overflow: "hidden",
                background: "var(--bd-bg)",
            }}
        >
            {children}
        </div>
    );
}

function Story({
    view,
    width,
    height,
    detailsOpen = false,
}: {
    view: VisitCountingView;
    width: number;
    height?: number;
    detailsOpen?: boolean;
}) {
    return (
        <StoryApp extra={{ links }}>
            <ToastProvider>
                <Window width={width} {...(height === undefined ? {} : { height })}>
                    <CookieBox
                        counting={counting(view)}
                        view={view}
                        mode={view.box ?? "ask"}
                        aboveTabBar={false}
                        onFirstAsk={fn()}
                        detailsOpen={detailsOpen}
                    />
                </Window>
            </ToastProvider>
        </StoryApp>
    );
}

const meta = preview.meta({
    title: "Shell/Cookie box (web only)",
    component: CookieBox,
    parameters: { layout: "padded" },
});

/** The first question: BD in the corner, two answers of the same size with No thanks first, and no way out but one. */
export const FirstAsk = meta.story({ render: () => <Story view={asking} width={1280} /> });

/** What gets stored, open in place. */
export const FirstAskWithDetails = meta.story({
    render: () => <Story view={asking} width={1280} height={900} detailsOpen />,
});

/** The box opened again from Cookie settings, after Allow: the saved answer and its day, a Close button, and no BD. */
export const CookieSettingsOn = meta.story({ render: () => <Story view={on} width={1280} /> });

/** After No thanks: Keep off at the left and Allow analytics at the right. */
export const CookieSettingsOff = meta.story({ render: () => <Story view={off} width={1280} /> });

export const CookieSettingsOffWithDetails = meta.story({
    render: () => <Story view={off} width={1280} height={900} detailsOpen />,
});
