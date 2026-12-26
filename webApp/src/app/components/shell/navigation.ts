// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { Routes } from "braindance";
import type { Tab } from "../../router/pages";
import { strings } from "../../strings";
import type { IconName } from "../ui/Icon";

export interface NavItem {
    tab: Tab;
    label: string;
    icon: IconName;
    path: string;
}

/** The five tabs of the main navigation, with their addresses from Kotlin. */
export function navItems(routes: Routes): NavItem[] {
    return [
        { tab: "home", label: strings.navigation.home, icon: "home", path: routes.home() },
        { tab: "discover", label: strings.navigation.discover, icon: "compass", path: routes.discover() },
        { tab: "releases", label: strings.navigation.releases, icon: "calendar", path: routes.releases() },
        { tab: "news", label: strings.navigation.news, icon: "news", path: routes.news() },
        { tab: "library", label: strings.navigation.library, icon: "library", path: routes.library() },
    ];
}
