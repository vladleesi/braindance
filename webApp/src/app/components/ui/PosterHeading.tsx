// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { Fragment } from "react";
import { PageHeading } from "../../router/PageHeading";
import { classes } from "./classes";
import "./posterHeading.css";

/**
 * The poster headline of Home and About, as the design's section 3 draws it: bold italic capitals with the logo's echo
 * on the last line, on an Ink plate. The page's one h1, so it takes focus after a navigation like any page heading.
 * The [lines] are broken by hand. Each is a block, and a plain space stands between them, which adds no height to
 * the blocks but lets a screen reader read one sentence. `textContent` is the sentence. The caller sets the plate:
 * this part only sets white type, which no light surface may carry the echo under.
 */
export function PosterHeading({ lines, className }: { lines: readonly string[]; className?: string }) {
    const last = lines.length - 1;
    return (
        <PageHeading className={classes("bd-poster", className)}>
            {lines.map((line, index) => (
                <Fragment key={line}>
                    {index > 0 && " "}
                    <span className={classes("bd-poster__line", index === last && "bd-poster__echo")}>{line}</span>
                </Fragment>
            ))}
        </PageHeading>
    );
}
