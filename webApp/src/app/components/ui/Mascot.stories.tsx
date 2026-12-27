// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { Mascot } from "./Mascot";

const meta = preview.meta({
    title: "Brand/BD",
    component: Mascot,
});

/** BD in its error pose with the last frame held, for a page that is missing. Switch the theme for the shadow. */
export const ErrorPose = meta.story({
    name: "Error pose",
    args: { className: "sb-mascot" },
});

/** Standing still, as in Home's development note. */
export const Still = meta.story({
    name: "Still pose",
    args: { pose: "still", size: 112, className: "sb-mascot" },
});
