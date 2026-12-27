// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useState } from "react";
import preview from "#storybook/preview";
import { authStrings } from "../auth/authStrings";
import { Field } from "./Field";
import { TextButton } from "./TextLink";

const meta = preview.meta({
    title: "UI/Field",
    component: Field,
    args: { label: "Display name", maxLength: 32 },
});

/** A text field with its label above it. Hover and focus change only the border. */
export const Default = meta.story({});

/** With a hint under it. */
export const WithHint = meta.story({
    args: { hint: "Shown on your profile and reviews." },
});

/** With a character before the text that screen readers skip, such as a username's @. */
export const WithPrefix = meta.story({
    args: {
        label: "Username",
        prefixText: "@",
        defaultValue: "ann_plays",
        hint: "3 to 30 letters, numbers, or underscores.",
    },
});

/** An invalid field: the danger border, and the problem under it with an icon, announced politely. */
export const Invalid = meta.story({
    args: { defaultValue: "x", error: "Use at least 2 characters." },
});

export const Disabled = meta.story({ args: { defaultValue: "Player One", disabled: true } });

/** A secret hidden until its button shows it, and an action at the end of the label row, outside the label. */
export const Password = meta.story({
    render: function Password(args) {
        const [shown, setShown] = useState(false);
        return (
            <Field
                {...args}
                label={authStrings.auth.password}
                labelAction={<TextButton>{authStrings.auth.forgotPassword}</TextButton>}
                reveal={{ label: authStrings.auth.showPassword, shown, onChange: setShown }}
                autoComplete="current-password"
                maxLength={256}
            />
        );
    },
});

/** A code in large spaced digits. */
export const Code = meta.story({
    args: { label: authStrings.auth.code, maxLength: 6, code: true, inputMode: "numeric" },
});

/** Waiting for an action: the value stays readable and selectable but cannot change. */
export const ReadOnly = meta.story({
    args: { label: authStrings.auth.email, type: "email", defaultValue: "player@example.com", readOnly: true },
});
