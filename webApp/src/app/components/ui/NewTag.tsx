// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useApp, usePreferences } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { strings } from "../../strings";
import { Tag } from "./Tag";

/**
 * Whether this build's release has not had its What's new page opened on this device: true until the page is
 * opened, and again after an update brings a newer version.
 */
export function useNewRelease(): boolean {
    const { build } = useApp();
    const seen = useObservable(usePreferences().changelogSeen.state);
    return seen !== build.version;
}

/** The design's yellow slanted tag on What's new, which a screen reader hears as ", new release". */
export function NewTag() {
    return (
        <span className="bd-new-tag">
            <Tag tone="yellow" size="sm" decorative>
                {strings.newTag}
            </Tag>
            <span className="bd-visually-hidden">{`, ${strings.newRelease}`}</span>
        </span>
    );
}
