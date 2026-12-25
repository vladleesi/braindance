// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { PageTitleRow, SoonNote, TabBar, usePhoneLayout } from "../components/browse/PageParts";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

/**
 * The frame of a tab that is on its way: its title with "This page is coming soon" and its action, as the phone's top
 * bar or the desktop title row, then the page's preview.
 */
export function PlannedPage({
    title,
    action,
    phoneAction,
    children,
}: {
    title: string;
    action: ReactNode;
    phoneAction: ReactNode;
    children: ReactNode;
}) {
    const phone = usePhoneLayout();
    usePageTitle(title);
    return (
        <div className="bd-page bd-planned">
            {phone ? (
                <>
                    <TabBar title={title} actions={phoneAction} />
                    <SoonNote>{strings.soon.pageComingSoon}</SoonNote>
                </>
            ) : (
                <PageTitleRow title={title} note={<SoonNote>{strings.soon.pageComingSoon}</SoonNote>} action={action} />
            )}
            {children}
        </div>
    );
}
