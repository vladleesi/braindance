// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { CardSkeleton } from "./CardSkeleton";
import { Loader, ProgressBar } from "./Loader";
import { Skeleton } from "./Skeleton";

const meta = preview.meta({
    title: "UI/Loading",
    component: Loader,
});

/** The three-bar loader, for waits longer than a second. With a label it is announced as a status. */
export const Loaders = meta.story({
    render: () => (
        <div className="sb-row">
            <Loader label="Loading" />
            <Loader small />
        </div>
    ),
});

/** The three-stripe bar along the top edge while a page loads. */
export const PageProgress = meta.story({
    parameters: { layout: "fullscreen" },
    render: () => <ProgressBar />,
});

/** Placeholders in the size of what replaces them, so nothing jumps. They stay still with reduced motion. */
export const Skeletons = meta.story({
    render: () => (
        <div className="sb-stack">
            <div className="sb-cards">
                <CardSkeleton shape="cover" />
                <CardSkeleton shape="cover" />
                <CardSkeleton shape="coverTitle" />
            </div>
            <div className="sb-cards sb-cards--art">
                <CardSkeleton shape="art" />
                <CardSkeleton shape="event" />
            </div>
            <Skeleton width="60%" />
        </div>
    ),
});
