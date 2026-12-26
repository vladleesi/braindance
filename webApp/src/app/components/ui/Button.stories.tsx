// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { fn } from "storybook/test";
import preview from "#storybook/preview";
import { iconNames } from "../../design/iconNames";
import { Button, ButtonLink, type ButtonVariant, ExternalButtonLink, IconButton, IconButtonLink } from "./Button";

const variants: ButtonVariant[] = ["primary", "inverse", "secondary", "ink", "ghost", "outline", "text", "danger"];

const meta = preview.meta({
    title: "UI/Button",
    component: Button,
    args: { children: "Add to collection", onClick: fn() },
    argTypes: {
        variant: { control: "inline-radio", options: variants },
        size: { control: "inline-radio", options: ["md", "lg"] },
        icon: { control: "select", options: iconNames },
        trailingIcon: { control: "select", options: iconNames },
    },
});

/** The one action a screen is for, and the only control with the trail. */
export const Primary = meta.story({ args: { variant: "primary" } });

/** A filled control for everything else. */
export const Secondary = meta.story({ args: { variant: "secondary" } });

export const Variants = meta.story({
    render: (args) => (
        <div className="sb-row">
            {variants.map((variant) => (
                <Button key={variant} {...args} variant={variant}>
                    {variant[0]?.toUpperCase() + variant.slice(1)}
                </Button>
            ))}
        </div>
    ),
});

export const WithIcons = meta.story({
    render: (args) => (
        <div className="sb-row">
            <Button {...args} variant="primary" icon="plus">
                Add to collection
            </Button>
            <Button {...args} icon="heart">
                Wishlist
            </Button>
            <Button {...args} variant="text" trailingIcon="chevronRight">
                See all
            </Button>
        </div>
    ),
});

/** Larger on phones, as the design's 52 px primary button. */
export const Large = meta.story({ args: { variant: "primary", size: "lg" } });

/** Waiting for its action: the loader shows, the button keeps its size and ignores presses. */
export const Busy = meta.story({ args: { variant: "primary", busy: true } });

export const Disabled = meta.story({ args: { disabled: true } });

/** A page link that looks like a button. A plain click navigates in the app, other clicks stay with the browser. */
export const AsLink = meta.story({
    render: () => (
        <div className="sb-row">
            <ButtonLink to="/discover" variant="primary">
                Discover games
            </ButtonLink>
            <ButtonLink to="/popular" variant="text" trailingIcon="chevronRight">
                See all
            </ButtonLink>
        </div>
    ),
});

/** A link that leaves the app and looks like a button: Get giveaway, Watch, and a game's websites. */
export const External = meta.story({
    render: () => (
        <div className="sb-row">
            <ExternalButtonLink href="https://www.gamerpower.com/" variant="primary" trailingIcon="external">
                Get giveaway
            </ExternalButtonLink>
            <ExternalButtonLink href="https://www.gamerpower.com/" trailingIcon="external">
                View on GamerPower
            </ExternalButtonLink>
            <ExternalButtonLink href="https://en.wikipedia.org/wiki/Cyberpunk_2077" variant="outline">
                Wikipedia
            </ExternalButtonLink>
        </div>
    ),
});

/**
 * Round icon-only buttons. The label names it for screen readers and its tooltip. Bare in chrome, filled for Back and
 * Share, small for a row's Previous and Next, which fade at the row's end.
 */
export const IconOnly = meta.story({
    render: () => (
        <div className="sb-row">
            <IconButton icon="bell" label="Notifications" />
            <IconButton icon="filter" label="Filters" tone="filled" iconSize={19} iconStrokeWidth={1.9} />
            <IconButtonLink to="/" icon="chevronLeft" label="Back" tone="filled" iconStrokeWidth={2} />
            <IconButton
                icon="chevronLeft"
                label="Previous"
                tone="filled"
                size="sm"
                iconSize={16}
                iconStrokeWidth={2}
                aria-disabled
            />
            <IconButton icon="chevronRight" label="Next" tone="filled" size="sm" iconSize={16} iconStrokeWidth={2} />
        </div>
    ),
});
