// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { AvatarLink, SoonTag, usePhoneLayout } from "../components/browse/PageParts";
import "../components/browse/planned.css";
import { classes } from "../components/ui/classes";
import { RunningHead } from "../components/ui/RunningHead";
import { PageHeading } from "../router/PageHeading";
import { usePageTitle } from "../router/title";

/**
 * The frame of a tab that is on its way. Its running head is the first row at every width: a short [kicker], or the
 * month with its buttons for Releases. A phone then shows the 64px bar with the title, the "Coming soon" tag, the
 * page's action and Settings, then the [lead] and the [chips], which scroll edge to edge. From 600px the title row
 * holds the title and tag on the left and the chips and the action on the right, and the [lead] follows it. The page's
 * own preview comes last, as [children].
 */
export function PlannedPage({
    title,
    kicker,
    kickerChanges = false,
    headActions,
    chips,
    action,
    phoneAction,
    lead,
    children,
}: {
    title: string;
    kicker: string;
    /** Makes the kicker a live region, for a page whose buttons change it. */
    kickerChanges?: boolean;
    headActions?: ReactNode;
    chips: ReactNode;
    action: ReactNode;
    /** The action as a phone's round button, which is bare and 44px. */
    phoneAction: ReactNode;
    /** What follows the head, such as Releases' week. */
    lead?: ReactNode;
    children: ReactNode;
}) {
    const phone = usePhoneLayout();
    usePageTitle(title);
    const chipRow = <div className={classes("bd-chips", phone && "bd-edge-scroll")}>{chips}</div>;
    return (
        <div className="bd-page bd-planned">
            {/* One element at every width, so the head, and the buttons in it, keep their place and focus. */}
            <div className={phone ? "bd-planned__top" : "bd-title-block"}>
                <RunningHead
                    kicker={kicker}
                    live={kickerChanges}
                    {...(headActions === undefined ? {} : { actions: headActions })}
                />
                {phone ? (
                    <div className="bd-page-bar bd-page-bar--tab">
                        <Title phone={phone} title={title} />
                        {phoneAction}
                        <AvatarLink />
                    </div>
                ) : (
                    <div className="bd-title-row">
                        <Title phone={phone} title={title} />
                        <div className="bd-planned__tools">
                            {chipRow}
                            {action}
                        </div>
                    </div>
                )}
            </div>
            {lead}
            {phone && chipRow}
            {children}
        </div>
    );
}

/** The page's h1 and its tag, which wraps under the title when a phone's bar has no room for both. */
function Title({ phone, title }: { phone: boolean; title: string }) {
    return (
        <div className="bd-planned__main">
            <PageHeading className={phone ? "bd-page-bar__title bd-page-bar__title--large" : "bd-title"}>
                {title}
            </PageHeading>
            <SoonTag />
        </div>
    );
}
