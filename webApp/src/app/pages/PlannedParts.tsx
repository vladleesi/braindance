// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { SoonTag, TabHead, usePhoneLayout } from "../components/browse/PageParts";
import "../components/browse/planned.css";
import { classes } from "../components/ui/classes";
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
            <TabHead
                title={title}
                tag={<SoonTag />}
                kicker={kicker}
                kickerChanges={kickerChanges}
                headActions={headActions}
                tools={
                    <div className="bd-planned__tools">
                        {chipRow}
                        {action}
                    </div>
                }
                phoneActions={phoneAction}
            />
            {lead}
            {phone && chipRow}
            {children}
        </div>
    );
}
