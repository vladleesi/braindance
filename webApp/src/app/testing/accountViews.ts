// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Views with the shape the Account part of the Kotlin facade gives: the account, its sign-in methods, security rows,
// passkeys and devices. Plain data with no test runner in it, so Storybook draws them as the tests do.

import {
    type AccountInfo,
    type AccountPanelKind,
    type AccountPanelView,
    AccountPhase,
    type AccountView,
    type DeviceRow,
    MethodActionKind,
    MethodDetailKind,
    MethodKind,
    type MethodRow,
    MethodTitleKind,
    PasskeyAddKind,
    PasskeyKindKey,
    PasskeyNoteKind,
    type PasskeyRow,
    PasskeyStepKind,
    SecurityActionKind,
    type SecurityRow,
    SecurityRowKind,
    SignInMethodKind,
} from "braindance";

/**
 * A plain object with exactly the readable members of [T], standing in for a Kotlin view. The library's classes cannot
 * be built here, so the shape is the check: a member that is renamed, retyped, removed or added fails the type check.
 */
export type Shape<T> = { -readonly [K in keyof T]: T[K] };

export function shaped<T>(shape: Shape<T>): T {
    return shape as unknown as T;
}

export function accountInfo(overrides: Partial<Record<keyof AccountInfo, unknown>> = {}): AccountInfo {
    return {
        ...shaped<AccountInfo>({
            label: "player@example.com",
            signedInWith: SignInMethodKind.Password,
            authenticatorOn: false,
            recoveryCodesLeft: 0,
            hasPassword: true,
            passkeyCount: 0,
        }),
        ...overrides,
    } as unknown as AccountInfo;
}

export function methodRows(): MethodRow[] {
    return [
        shaped<MethodRow>({
            kind: MethodKind.Email,
            title: MethodTitleKind.EmailAndPassword,
            detail: MethodDetailKind.Address,
            address: "player@example.com",
            action: MethodActionKind.ChangePassword,
        }),
        shaped<MethodRow>({
            kind: MethodKind.Google,
            title: MethodTitleKind.Google,
            detail: MethodDetailKind.NotConnected,
            address: null,
            action: MethodActionKind.Connect,
        }),
    ];
}

export function securityRows(on = false): SecurityRow[] {
    const rows = [
        shaped<SecurityRow>({
            kind: SecurityRowKind.Authenticator,
            on,
            recoveryCodesLeft: null,
            action: on ? SecurityActionKind.TurnOff : SecurityActionKind.SetUp,
        }),
    ];
    if (on) {
        rows.push(
            shaped<SecurityRow>({
                kind: SecurityRowKind.RecoveryCodes,
                on: true,
                recoveryCodesLeft: 8,
                action: SecurityActionKind.NewCodes,
            }),
        );
    }
    return rows;
}

export function panelView(
    kind: AccountPanelKind,
    overrides: Partial<Record<keyof AccountPanelView, unknown>> = {},
): AccountPanelView {
    return {
        kind,
        changing: false,
        codeSentTo: null,
        withAuthenticator: false,
        offersPasskey: false,
        recoveryCodeCount: 0,
        ...overrides,
    } as unknown as AccountPanelView;
}

/** A loaded Account page for player@example.com on this one device; [overrides] change any field. */
export function accountView(
    phase: AccountPhase = AccountPhase.Ready,
    overrides: Partial<Record<keyof AccountView, unknown>> = {},
): AccountView {
    const ready = phase === AccountPhase.Ready;
    return {
        ...shaped<AccountView>({
            phase,
            loadProblem: null,
            account: ready ? accountInfo() : null,
            methods: ready ? methodRows() : [],
            security: ready ? securityRows() : [],
            passkeys: [],
            passkeyAdd: ready ? PasskeyAddKind.Offered : PasskeyAddKind.Hidden,
            passkeyNote: ready ? PasskeyNoteKind.NoneYet : null,
            passkeyStep: PasskeyStepKind.Idle,
            sessions: ready ? [deviceRow({ id: "s1", name: "Chrome on macOS", current: true, activeNow: true })] : [],
            panel: null,
            busy: false,
            problem: null,
            notice: null,
            signedOut: false,
        }),
        ...overrides,
    } as unknown as AccountView;
}

/** A method row of the Account page. */
export function methodRow(fields: Partial<Shape<MethodRow>> = {}): MethodRow {
    return shaped<MethodRow>({
        kind: MethodKind.Email,
        title: MethodTitleKind.EmailAndPassword,
        detail: MethodDetailKind.Address,
        address: "player@example.com",
        action: MethodActionKind.ChangePassword,
        ...fields,
    });
}

/** A passkey row of the Account page. */
export function passkeyRow(fields: Partial<Shape<PasskeyRow>> & Pick<PasskeyRow, "id" | "name">): PasskeyRow {
    return shaped<PasskeyRow>({
        kind: PasskeyKindKey.Synced,
        marksThisDevice: false,
        addedOn: "Dec 1, 2026",
        lastUsedOn: null,
        ...fields,
    });
}

/** A device row of the Account page. */
export function deviceRow(fields: Partial<Shape<DeviceRow>> & Pick<DeviceRow, "id">): DeviceRow {
    return shaped<DeviceRow>({
        name: null,
        current: false,
        activeNow: false,
        lastActiveOn: null,
        ...fields,
    });
}
