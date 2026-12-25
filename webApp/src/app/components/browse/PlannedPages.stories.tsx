// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb, PageRef } from "braindance";
import preview from "#storybook/preview";
import { fixed, StoryApp, sessionOf } from "../../design/storyApp";
import NewsPage from "../../pages/NewsPage";
import ReleasesPage from "../../pages/ReleasesPage";
import { ToastProvider } from "../shell/Toast";

const meta = preview.meta({
    title: "Planned pages",
    parameters: { layout: "fullscreen" },
});

const app = {
    session: { state: fixed(sessionOf({ signedIn: true, label: "Pixel Moth" })) },
} as unknown as Partial<BraindanceWeb>;

function PlannedStory({ children }: { children: React.ReactNode }) {
    return (
        <StoryApp extra={app}>
            <ToastProvider>
                <div className="bd-app">
                    <main className="bd-main">{children}</main>
                </div>
            </ToastProvider>
        </StoryApp>
    );
}

const page = (name: string) => ({ kind: { name } }) as unknown as PageRef;

/** This week and its month in the running head, with two buttons that change the month. BD scans beside one title. */
export const Releases = meta.story({
    render: () => (
        <PlannedStory>
            <ReleasesPage page={page("Releases")} path="/releases" />
        </PlannedStory>
    ),
});

/** News: the kicker, the title with its tag, the filters and the panel. */
export const News = meta.story({
    render: () => (
        <PlannedStory>
            <NewsPage page={page("News")} path="/news" />
        </PlannedStory>
    ),
});
