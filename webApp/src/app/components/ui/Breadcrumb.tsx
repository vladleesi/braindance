// SPDX-License-Identifier: MPL-2.0

import { Fragment, type ReactNode } from "react";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { classes } from "./classes";

export interface Crumb {
    label: string;
    /** The app path; the last crumb is the current page and has none. */
    to?: string;
}

/** Where the page sits: Home, the list it came from, and the page itself. "onHero" uses the hero's fixed colours. */
export function Breadcrumb({ items, onHero = false }: { items: Crumb[]; onHero?: boolean }) {
    return (
        <nav aria-label={strings.breadcrumb} className={classes("bd-breadcrumb", onHero && "bd-breadcrumb--hero")}>
            <ol>
                {items.map((item, index) => (
                    <Fragment key={`${item.label}-${item.to ?? "current"}`}>
                        {index > 0 && (
                            <li className="bd-breadcrumb__separator" aria-hidden="true">
                                /
                            </li>
                        )}
                        {item.to ? (
                            <li>
                                <Link to={item.to} className="bd-text-link">
                                    {item.label}
                                </Link>
                            </li>
                        ) : (
                            <li aria-current="page" className="bd-breadcrumb__current">
                                {item.label}
                            </li>
                        )}
                    </Fragment>
                ))}
            </ol>
        </nav>
    );
}

/**
 * The first row of a page that shows a trail: the breadcrumb, and [action] at the end, such as Share. Every page with a
 * breadcrumb shows it through this row, at the top of the page, so the trail sits in the same spot on every page.
 */
export function CrumbRow({
    items,
    onHero = false,
    action,
    className,
}: {
    items: Crumb[];
    onHero?: boolean;
    action?: ReactNode;
    className?: string;
}) {
    return (
        <div className={classes("bd-crumb-row", className)}>
            <Breadcrumb items={items} onHero={onHero} />
            {action}
        </div>
    );
}
