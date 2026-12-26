// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { FormSaveKind, ProfileSettingsPhase, type ProfileSettingsScreen } from "braindance";
import { fn } from "storybook/test";
import preview from "#storybook/preview";
import { fixed, StoryApp, sessionOf } from "../../design/storyApp";
import { Link } from "../../router/Link";
import { profileSettingsView, switchView } from "../../testing/profileViews";
import { usePhoneLayout } from "../browse/PageParts";
import { AccountMenu } from "../shell/AccountMenu";
import { Icon } from "../ui/Icon";
import { ProfileBody } from "./ProfileSection";
import { SettingsLayout } from "./SettingsLayout";
import { settingsApp } from "./settingsStoryApp";
import { settingsStrings } from "./settingsStrings";
import "./settings.css";

const holder = {
    save: fn(),
    clearSave: fn(),
    isChanged: () => true,
    setSwitch: fn(),
    retry: fn(),
    dismiss: fn(),
} as unknown as ProfileSettingsScreen;

const filled = {
    displayName: "Pixel Moth",
    handle: "pixel_moth",
    bio: "Action games, long RPGs, and anything with a good parry.",
};

const meta = preview.meta({
    title: "Settings/Public profile",
    decorators: [
        // A part's form sits in the content column, as the page draws it. The whole page brings its own.
        (Story, { parameters }) => (
            <StoryApp extra={settingsApp(true)}>
                {(parameters as { wholePage?: boolean }).wholePage ? (
                    <Story />
                ) : (
                    <div className="bd-page bd-settings" style={{ minHeight: 0 }}>
                        <div className="bd-settings__content">
                            <Story />
                        </div>
                    </div>
                )}
            </StoryApp>
        ),
    ],
});

/** The part before a username is chosen: the form is empty and every switch is off. */
export const New = meta.story({ render: () => <ProfileBody holder={holder} view={profileSettingsView()} /> });

/**
 * On a phone, as WebMSettingsProfile draws it: one column in the phone's width, with the picture and the actions
 * stacked.
 */
export const OnAPhone = meta.story({
    render: () => (
        <div className="bd-settings--phone" style={{ maxWidth: 390 }}>
            <ProfileBody
                holder={holder}
                view={profileSettingsView({
                    ...filled,
                    publicProfile: switchView(true),
                    games: switchView(true),
                    wishlist: switchView(false),
                })}
            />
        </div>
    ),
});

/** With a username, the profile's link, and what is shared: the switches save at once. */
export const Shared = meta.story({
    render: () => (
        <ProfileBody
            holder={holder}
            view={profileSettingsView({
                ...filled,
                publicProfile: switchView(true),
                games: switchView(true),
                wishlist: switchView(false),
            })}
        />
    ),
});

/** A switch that is saving, and one that was refused with its reason under it. */
export const SwitchStates = meta.story({
    render: () => (
        <ProfileBody
            holder={holder}
            view={profileSettingsView({
                ...filled,
                publicProfile: switchView(true, { saving: true }),
                games: switchView(false, { message: { name: "Failed" } }),
            })}
        />
    ),
});

/** Moderation hid the profile: it cannot be turned on. */
export const Hidden = meta.story({
    render: () => <ProfileBody holder={holder} view={profileSettingsView({ ...filled, hidden: true })} />,
});

/** Save changes while it saves, then a refused username under its field with the text kept. */
export const SaveStates = meta.story({
    render: () => (
        <>
            <ProfileBody holder={holder} view={profileSettingsView({ ...filled, save: FormSaveKind.Saving })} />
            <ProfileBody
                holder={holder}
                view={profileSettingsView({
                    ...filled,
                    save: FormSaveKind.Failed,
                    problem: { problem: { name: "UsernameTaken" }, field: { name: "Username" } },
                })}
            />
        </>
    ),
});

/** The part while it is read, and when the read failed. */
export const LoadingAndFailed = meta.story({
    render: () => (
        <>
            <ProfileBody holder={holder} view={profileSettingsView({ phase: ProfileSettingsPhase.Loading })} />
            <ProfileBody
                holder={holder}
                view={profileSettingsView({ phase: ProfileSettingsPhase.Failed, error: { name: "Network" } })}
            />
        </>
    ),
});

/** The way to the profile as the part draws it: "View profile" and an arrow on a computer, "View" in a phone's bar. */
function ViewProfile() {
    const phone = usePhoneLayout();
    return (
        <Link to="/u/pixel_moth" className="bd-text-link bd-text-link--right bd-settings__view">
            {phone ? settingsStrings.view : settingsStrings.viewProfile}
            {!phone && <Icon name="chevronRight" size={16} strokeWidth={2} />}
        </Link>
    );
}

/**
 * The whole part as the page draws it: the running head over the title and the parts, then the part with the way to the
 * profile others see at the end of its heading. A phone has the bar, "Settings" as the way back, and "View" in the bar.
 */
export const WithViewProfile = meta.story({
    parameters: { wholePage: true },
    render: () => (
        <SettingsLayout
            part="Profile"
            signedIn
            title={settingsStrings.publicProfile}
            intro={settingsStrings.profile.intro}
            action={<ViewProfile />}
        >
            <ProfileBody holder={holder} view={profileSettingsView(filled)} />
        </SettingsLayout>
    ),
});

const menuApp = (session: ReturnType<typeof sessionOf>, profile: string | null) => ({
    session: { state: fixed(session), signOut: fn() },
    ownProfile: { state: fixed(profile), refresh: fn() },
    links: { supportMail: "mailto:support@example.test", releaseNotes: "https://example.test/releases" },
});

/** The account menu for someone signed in: their row with name and address, Settings, the theme, and Sign out. */
export const AccountMenuSignedIn = meta.story({
    render: () => (
        <StoryApp
            extra={menuApp(
                sessionOf({ signedIn: true, label: "Pixel Moth", email: "pixel.moth@example.com" }),
                "/u/pixel_moth",
            )}
        >
            <AccountMenu current={false} />
        </StoryApp>
    ),
});

/** The same row with an address too long for it: the address ends in an ellipsis, and its full text is the title. */
export const AccountMenuLongAddress = meta.story({
    render: () => (
        <StoryApp
            extra={menuApp(
                sessionOf({
                    signedIn: true,
                    label: "Pixel Moth",
                    email: "a.very.long.address.that.cannot.fit.in.the.menu@subdomain.example.com",
                }),
                "/u/pixel_moth",
            )}
        >
            <AccountMenu current={false} />
        </StoryApp>
    ),
});

/** The same menu for a guest: what signing in is for, and Sign in. */
export const AccountMenuGuest = meta.story({
    render: () => (
        <StoryApp extra={menuApp(sessionOf({}), null)}>
            <AccountMenu current={false} />
        </StoryApp>
    ),
});
