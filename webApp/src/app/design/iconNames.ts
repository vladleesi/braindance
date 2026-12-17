// SPDX-License-Identifier: MPL-2.0

import type { IconName } from "../components/ui/Icon";

/** Every icon, for Storybook's gallery and controls. The app never imports this file. */
export const iconNames = [
    "search",
    "bell",
    "user",
    "close",
    "chevronRight",
    "chevronLeft",
    "chevronDown",
    "external",
    "sun",
    "monitor",
    "moon",
    "home",
    "compass",
    "calendar",
    "news",
    "library",
    "check",
    "clock",
    "info",
    "alert",
    "retry",
    "star",
    "share",
    "shareNodes",
    "link",
    "shield",
    "signOut",
    "helpCircle",
    "fullScreen",
    "exitFullScreen",
    "filter",
    "rss",
    "plus",
    "more",
    "list",
    "grid",
    "play",
    "heart",
    "chat",
    "forum",
    "at",
    "offline",
    "key",
    "eye",
    "eyeOff",
    "edit",
    "pause",
    "dropped",
] as const satisfies readonly IconName[];

// Fails type checking when Icon.tsx gains an icon this list lacks, so the gallery never silently misses one.
type Missing = Exclude<IconName, (typeof iconNames)[number]>;
export const allIconsListed: [Missing] extends [never] ? true : Missing = true;
