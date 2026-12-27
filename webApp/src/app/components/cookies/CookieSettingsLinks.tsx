// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useVisitCounting } from "../../analytics/visitCounting";
import { strings } from "../../strings";
import { Icon } from "../ui/Icon";
import { TextButton } from "../ui/TextLink";

/** The footer's link that opens the box about counting visits again, or nothing when the build does not count. */
export function CookieSettingsButton() {
    const counting = useVisitCounting();
    if (!counting) return null;
    return (
        <TextButton onClick={(event) => counting.counting.ask(event.currentTarget)}>
            {strings.cookieSettings}
        </TextButton>
    );
}

/** Settings' row for phones, in the About group after the privacy policy, or nothing when the build does not count. */
export function CookieSettingsRow() {
    const counting = useVisitCounting();
    if (!counting) return null;
    return (
        <button
            type="button"
            className="bd-settings__link bd-settings__link--button"
            onClick={(event) => counting.counting.ask(event.currentTarget)}
        >
            <span className="bd-settings__link-label">{strings.cookieSettings}</span>
            <Icon className="bd-settings__chevron" name="chevronRight" size={18} strokeWidth={2} />
        </button>
    );
}
