// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { Icon } from "../ui/Icon";
import { initialOf } from "./initialOf";

/**
 * What the round avatar in the header shows: the signed-in account's initial, or the user icon for a guest
 * and for an account whose name is not known yet. The control around it carries the name, so this is decorative.
 */
export function AvatarFace({ size = 20 }: { size?: number }) {
    const app = useApp();
    const { label } = useObservable(app.session.state);
    const initial = initialOf(label);
    if (initial === null) return <Icon name="user" size={size} />;
    return (
        <span className="bd-avatar__initial" aria-hidden="true">
            {initial}
        </span>
    );
}
