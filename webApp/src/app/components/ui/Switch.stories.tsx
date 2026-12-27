// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useState } from "react";
import { fn } from "storybook/test";
import preview from "#storybook/preview";
import { Switch } from "./Switch";

const meta = preview.meta({
    title: "UI/Switch",
    component: Switch,
    args: { checked: false, onChange: fn(), "aria-label": "Show my games" },
});

/** Off: the control fill, the thumb at the start. */
export const Off = meta.story({});

/** On: the inverse fill, the thumb at the end. */
export const On = meta.story({ args: { checked: true } });

/** A setting row: the name and what it does on the left, the switch at the end. Press it, or focus it, then Space. */
export const InARow = meta.story({
    render: function InARow() {
        const [on, setOn] = useState(true);
        return (
            <div className="sb-row" style={{ alignItems: "center", gap: 16 }}>
                <div style={{ display: "flex", flexDirection: "column", gap: 2 }}>
                    <strong>Show my wishlist</strong>
                    <span style={{ color: "var(--bd-muted)" }}>Games you want to play.</span>
                </div>
                <Switch checked={on} onChange={setOn} aria-label="Show my wishlist" />
            </div>
        );
    },
});
