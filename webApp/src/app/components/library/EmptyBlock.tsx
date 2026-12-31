// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { Icon, type IconName } from "../ui/Icon";
import "./library.css";

/**
 * What stands in a library page's place when it has nothing to list, a guest, or a page that is gone: an icon tile, an
 * optional heading, the words, and the actions, all centred. On a phone it has no card around it. On a computer it is
 * the surface card, centred in the content. Profile's empty states are this block too.
 */
export function EmptyBlock({
    title,
    titleId,
    children,
    actions,
    icon = "library",
}: {
    title?: string;
    titleId?: string;
    /** The words, as plain text. */
    children: ReactNode;
    actions?: ReactNode;
    icon?: IconName;
}) {
    return (
        <section className="bd-lib-empty" aria-labelledby={title ? titleId : undefined}>
            <span className="bd-lib-empty__tile" aria-hidden="true">
                <Icon name={icon} size={30} strokeWidth={1.6} />
            </span>
            {title && (
                <h2 id={titleId} className="bd-lib-empty__title">
                    {title}
                </h2>
            )}
            <p className="bd-lib-empty__body">{children}</p>
            {actions && <div className="bd-lib-empty__actions">{actions}</div>}
        </section>
    );
}
