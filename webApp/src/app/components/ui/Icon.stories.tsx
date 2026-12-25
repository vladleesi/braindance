// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import preview from "#storybook/preview";
import { iconNames } from "../../design/iconNames";
import { Icon } from "./Icon";

const meta = preview.meta({
    title: "UI/Icon",
    component: Icon,
    args: { name: "search", size: 20, strokeWidth: 1.7 },
    argTypes: {
        name: { control: "select", options: iconNames },
        size: { control: { type: "range", min: 12, max: 48, step: 1 } },
        strokeWidth: { control: { type: "range", min: 1, max: 3, step: 0.1 } },
    },
});

/** A decorative line icon in the current text colour. The control or text next to it carries the meaning. */
export const Single = meta.story({});

export const Gallery = meta.story({
    render: (args) => (
        <div className="sb-icons">
            {iconNames.map((name) => (
                <span key={name} className="sb-icon">
                    <Icon {...args} name={name} />
                    {name}
                </span>
            ))}
        </div>
    ),
});
