// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { fn } from "storybook/test";
import preview from "#storybook/preview";
import { strings } from "../../strings";
import { shareStrings } from "../browse/share";
import { gameStrings } from "../detail/detailStrings";
import { IconButton } from "./Button";
import { EmptySection, FailedSection, SectionNotice } from "./SectionNotice";
import { Tooltip } from "./Tooltip";

const meta = preview.meta({
    title: "UI/Feedback",
    component: SectionNotice,
});

/** A section's message in the space the section normally takes. One section failing never takes the page down. */
export const Notices = meta.story({
    render: () => (
        <div className="sb-stack">
            <EmptySection />
            <SectionNotice kind="info">{gameStrings.adultHidden}</SectionNotice>
            <FailedSection error={null} onRetry={fn()} />
        </div>
    ),
});

/** Names an icon-only control after a short pause, on hover and keyboard focus. Escape dismisses it. */
export const Tooltips = meta.story({
    render: () => (
        <div className="sb-row">
            <Tooltip label={strings.notifications}>
                <IconButton icon="bell" label={strings.notifications} />
            </Tooltip>
            <Tooltip label={shareStrings.share}>
                <IconButton icon="share" label={shareStrings.share} />
            </Tooltip>
        </div>
    ),
});
