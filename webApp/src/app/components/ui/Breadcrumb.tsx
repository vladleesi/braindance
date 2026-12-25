// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { Fragment } from "react";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { classes } from "./classes";
import "./breadcrumb.css";

export interface Crumb {
    label: string;
    /** The app path; the last crumb is the current page and has none. */
    to?: string;
}

/**
 * Where a hero's page sits: Home, the list it came from, and the page itself, in the hero's fixed colours. Pages
 * without a hero show the way back as a {@link RunningHead}. [hideCurrent] leaves the page's own name out of the
 * picture, for a hero whose title is right under the trail. The name stays for screen readers as the current item.
 */
export function Breadcrumb({ items, hideCurrent = false }: { items: Crumb[]; hideCurrent?: boolean }) {
    return (
        <nav aria-label={strings.breadcrumb} className="bd-breadcrumb">
            <ol>
                {items.map((item, index) => (
                    <Fragment key={`${item.label}-${item.to ?? "current"}`}>
                        {index > 0 && !(hideCurrent && !item.to) && (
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
                            <li
                                aria-current="page"
                                className={classes("bd-breadcrumb__current", hideCurrent && "bd-visually-hidden")}
                            >
                                {item.label}
                            </li>
                        )}
                    </Fragment>
                ))}
            </ol>
        </nav>
    );
}
