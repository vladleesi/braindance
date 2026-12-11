// SPDX-License-Identifier: MPL-2.0

import preview from "#storybook/preview";
import { Field } from "./Field";

const meta = preview.meta({
    title: "UI/Field",
    component: Field,
    args: { label: "Display name", maxLength: 32 },
});

/** A text field with its label above it. Hover and focus change only the border. */
export const Default = meta.story({});

/** With a hint under it, and the optional mark when the field can stay empty. */
export const WithHint = meta.story({
    args: { optionalText: "(optional)", hint: "Shown on your profile and reviews." },
});

/** An invalid field: the danger border, and the problem under it with an icon, announced politely. */
export const Invalid = meta.story({
    args: { defaultValue: "x", error: "Use at least 2 characters." },
});

export const Disabled = meta.story({ args: { defaultValue: "Player One", disabled: true } });
