// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { AccountPanelKind, AccountPhase, type AccountScreen, PasskeyAddKind } from "braindance";
import { useRef } from "react";
import { fn } from "storybook/test";
import preview from "#storybook/preview";
import { fixed, StoryApp } from "../../design/storyApp";
import {
    accountInfo,
    accountView,
    deviceRow,
    methodRows,
    panelView,
    passkeyRow,
    securityRows,
} from "../../testing/accountViews";
import SecurityPage, { type SecurityExit } from "./SecurityPage";
import { settingsApp } from "./settingsStoryApp";
import "./settings.css";

const security = preview.meta({ title: "Settings/Sign-in and security" });

const holder = (view: ReturnType<typeof accountView>) =>
    ({
        state: fixed(view),
        dispose: fn(),
        reload: fn(),
        dismissPanel: fn(),
        signOut: fn(),
        showAddEmail: fn(),
        showSetPassword: fn(),
        showNewRecoveryCodes: fn(),
        showDeleteAccount: fn(),
        connectGoogle: fn(),
        disconnect: fn(),
        startAuthenticatorSetup: fn(),
        turnOffAuthenticator: fn(),
        addPasskey: fn(),
        removePasskey: fn(),
        revokeSession: fn(),
        signOutEverywhere: fn(),
    }) as unknown as AccountScreen;

function SecurityStory({ view, phone = false }: { view: ReturnType<typeof accountView>; phone?: boolean }) {
    const exit = useRef<SecurityExit>("leave");
    const page = <SecurityPage exit={exit} />;
    return (
        <StoryApp extra={{ ...settingsApp(true), openAccount: () => holder(view) }}>
            {phone ? (
                <div className="bd-settings--phone" style={{ maxWidth: 390 }}>
                    {page}
                </div>
            ) : (
                page
            )}
        </StoryApp>
    );
}

const devices = [
    deviceRow({ id: "s1", name: "Chrome on macOS", current: true, activeNow: true }),
    deviceRow({ id: "s2", name: "Safari on iPhone", lastActiveOn: "Dec 20, 2026" }),
];

/** The ways to sign in, two-step verification off, no passkeys yet, and the signed-in devices. */
export const Default = security.story({
    render: () => <SecurityStory view={accountView(AccountPhase.Ready, { sessions: devices })} />,
});

/**
 * The same page on a phone (WebMSettingsSecurity): Delete account sits under its note. The page picks its layout by the
 * window's width, so the preview's frame has to be as narrow as a phone too.
 */
export const OnAPhone = security.story({
    render: () => <SecurityStory phone view={accountView(AccountPhase.Ready, { sessions: devices })} />,
});

/** Two-step verification on, with its recovery codes, passkeys, and another device. */
export const SecuredAccount = security.story({
    render: () => (
        <SecurityStory
            view={accountView(AccountPhase.Ready, {
                account: accountInfo({ authenticatorOn: true, recoveryCodesLeft: 8, passkeyCount: 2 }),
                security: securityRows(true),
                passkeys: [
                    passkeyRow({ id: "p1", name: "MacBook", marksThisDevice: true, lastUsedOn: "Dec 22, 2026" }),
                    passkeyRow({ id: "p2", name: "Security key" }),
                ],
                passkeyAdd: PasskeyAddKind.Offered,
                methods: methodRows(),
                sessions: devices,
            })}
        />
    ),
});

/** While the account is read, then when the read failed. */
export const Loading = security.story({ render: () => <SecurityStory view={accountView(AccountPhase.Loading)} /> });

/** A step that replaces the page: deleting the account. */
export const DeleteAccountStep = security.story({
    render: () => (
        <SecurityStory
            view={accountView(AccountPhase.Ready, {
                sessions: devices,
                panel: panelView(AccountPanelKind.ConfirmDelete),
            })}
        />
    ),
});
