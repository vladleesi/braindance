// SPDX-License-Identifier: MPL-2.0

import { strings } from "../../strings";
import { Tag } from "./Tag";

/**
 * Says the app is an early alpha, as an outlined badge in the design's caption size, beside the logo in both headers.
 * It sits outside the logo's link, so a screen reader reads it after the link's name instead of losing it there.
 */
export function AlphaLabel() {
    return (
        <Tag size="xs" strong>
            {strings.alpha}
        </Tag>
    );
}
