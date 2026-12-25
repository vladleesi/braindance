// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { ErrorKind } from "braindance";
import { fn } from "storybook/test";
import preview from "#storybook/preview";
import { StoryApp } from "../../design/storyApp";
import { strings } from "../../strings";
import { eventStrings, giveawayStrings } from "../detail/detailStrings";
import { settingsApp } from "../settings/settingsStoryApp";
import { FailedPage, GoneBlock, NotFoundBlock, PageLoadFailed } from "./StatusBlock";

const meta = preview.meta({
    title: "Pages/Status pages",
    decorators: [
        (Story) => (
            <StoryApp extra={settingsApp(false)}>
                <Story />
            </StoryApp>
        ),
    ],
});

/** An address the app does not serve: BD with the error pose held, a sliced way Home and a plain search. */
export const NotFound = meta.story({ render: () => <NotFoundBlock /> });

/** An item that is no longer there: the same BD, and the way on that fits, such as the current giveaways. */
export const Gone = meta.story({
    render: () => (
        <GoneBlock
            label={giveawayStrings.goneLabel}
            title={giveawayStrings.goneTitle}
            message={giveawayStrings.goneMessage}
            primary={{ label: giveawayStrings.seeCurrent, to: "/giveaways" }}
            secondary={{ label: strings.status.goHome, to: "/" }}
        />
    ),
});

/** An event that is gone. Its title holds the longest word of any status title, "unavailable". */
export const EventGone = meta.story({
    render: () => (
        <GoneBlock
            label={eventStrings.unavailableLabel}
            title={eventStrings.unavailable}
            message={eventStrings.unavailableMessage}
            primary={{ label: strings.status.goHome, to: "/" }}
            secondary={{ label: strings.status.searchGames, to: "/discover" }}
        />
    ),
});

/** The server failed or asked to slow down: the plain icon tile, Try again with the trail and a way Home. */
export const ServerError = meta.story({
    render: () => <FailedPage error={ErrorKind.Server} onRetry={fn()} />,
});

/** No connection: the offline tile and Try again alone. */
export const Offline = meta.story({
    render: () => <FailedPage error={ErrorKind.Network} onRetry={fn()} />,
});

/** The page's own code did not load: Try again, and Reload page for a site that was replaced under the tab. */
export const PageCodeFailed = meta.story({ render: () => <PageLoadFailed onRetry={fn()} /> });
