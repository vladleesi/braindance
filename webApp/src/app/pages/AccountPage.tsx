// SPDX-License-Identifier: MPL-2.0

import {
    type AccountPanelView,
    type AccountScreen,
    type AccountView,
    type DeviceRow,
    FieldKind,
    type MethodRow,
    type PasskeyRow,
    type SecurityRow,
} from "braindance";
import { type FormEvent, type ReactNode, useEffect, useMemo, useRef, useState } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import {
    CodeField,
    PasswordRule,
    RecoveryField,
    SecretField,
    TextField,
    useReveal,
    useSecret,
    useTyped,
} from "../components/auth/AuthFields";
import {
    AuthLayout,
    AuthText,
    LinkGroup,
    NoticeLine,
    ProblemLine,
    problemMessage,
    SupportNote,
    TextAction,
    useFocusOnProblem,
    useLeave,
    useSubmitGuard,
} from "../components/auth/AuthParts";
import { authStrings } from "../components/auth/authStrings";
import { QrCode } from "../components/auth/QrCode";
import { usePhoneLayout } from "../components/browse/PageParts";
import { useFocusedStep } from "../components/shell/FocusedStep";
import { useToast } from "../components/shell/Toast";
import { Button } from "../components/ui/Button";
import { classes } from "../components/ui/classes";
import { Icon } from "../components/ui/Icon";
import { Skeleton } from "../components/ui/Skeleton";
import { Tag } from "../components/ui/Tag";
import type { PageProps } from "../router/pages";
import { usePageHolder, useRouter } from "../router/RouterContext";
import { usePageTitle } from "../router/title";

interface PartProps {
    screen: AccountScreen;
    view: AccountView;
}

const text = authStrings.accountPage;

/**
 * Account: who is signed in, the ways to sign in, two-step verification and passkeys, the signed-in devices, signing
 * out, and deleting the account. A change that needs its own step, such as a new password or deleting the account,
 * replaces the page until it is done or cancelled. A page already read shows at once and is read again behind it.
 * When the session ends, here or elsewhere, the page leaves.
 */
export default function AccountPage(_: PageProps) {
    const app = useApp();
    const router = useRouter();
    const screen = usePageHolder("account", () => app.openAccount());
    const view = useObservable(screen.state);
    const leave = useLeave();
    const panel = view.panel;
    const title = panel ? panelTitle(panel) : text.title;
    usePageTitle(title);
    useFocusedStep(panel !== null, () => screen.dismissPanel());

    // "Sign in again" ends the session on purpose and goes to sign-in; any other end leaves the page.
    const next = useRef<"leave" | "signIn">("leave");
    const left = useRef(false);
    useEffect(() => {
        if (!view.signedOut || left.current) return;
        left.current = true;
        if (next.current === "signIn") router.navigate(app.routes.signIn());
        else leave();
    }, [view.signedOut, leave, router, app]);

    // Once the session has ended nothing about the account shows, only the way out.
    let body: ReactNode;
    if (view.signedOut) {
        body = null;
    } else if (panel) {
        body = (
            <Panel
                key={panel.kind.name}
                screen={screen}
                view={view}
                panel={panel}
                onSignInAgain={() => {
                    next.current = "signIn";
                    screen.signOut();
                }}
            />
        );
    } else if (view.phase.name === "Loading") {
        body = <AccountSkeleton />;
    } else if (view.phase.name === "Failed" || !view.account) {
        body = <AccountFailed screen={screen} view={view} />;
    } else {
        body = <AccountContent screen={screen} view={view} />;
    }
    return (
        <AuthLayout
            title={title}
            step={panel ? panel.kind.name : "account"}
            wide={!panel}
            onBack={() => {
                if (panel) screen.dismissPanel();
                else leave();
            }}
        >
            {body}
        </AuthLayout>
    );
}

function panelTitle(panel: AccountPanelView): string {
    const kind = panel.kind.name;
    if (kind === "SetPassword") return panel.changing ? text.panelTitles.ChangePassword : text.panelTitles.SetPassword;
    return text.panelTitles[kind];
}

// The loading placeholder's cards: sign-in methods, security, passkeys, devices.
const skeletonSections = [
    { id: "methods", rows: ["email", "google"] },
    { id: "security", rows: ["authenticator"] },
    { id: "passkeys", rows: ["add"] },
    { id: "devices", rows: ["this"] },
];

/** The page's shape while it is read for the first time: the header and four cards of rows. */
function AccountSkeleton() {
    return (
        <div className="bd-account" role="status" aria-label={text.loading}>
            <div className="bd-account-head">
                <Skeleton className="bd-account-head__avatar-skeleton" />
                <div className="bd-account-head__text">
                    <Skeleton width="45%" />
                    <Skeleton width="35%" />
                </div>
            </div>
            {skeletonSections.map((section) => (
                <div key={section.id} className="bd-account-section">
                    <Skeleton width="30%" />
                    <div className="bd-settings-card">
                        {section.rows.map((row) => (
                            <div key={row} className="bd-account-row">
                                <div className="bd-account-row__text">
                                    <Skeleton width="40%" />
                                    <Skeleton width="60%" />
                                </div>
                            </div>
                        ))}
                    </div>
                </div>
            ))}
        </div>
    );
}

/** The first read failed: the plain reason, without a connection the offline icon, and Try again. */
function AccountFailed({ screen, view }: PartProps) {
    const phone = usePhoneLayout();
    const offline = view.loadProblem?.code.name === "Network";
    return (
        <div className="bd-account-failed">
            <span className="bd-account-failed__icon" aria-hidden="true">
                <Icon name={offline ? "offline" : "info"} size={32} strokeWidth={1.6} />
            </span>
            <AuthText strong>{text.loadFailed}</AuthText>
            <ProblemLine problem={view.loadProblem} />
            <Button variant="primary" size={phone ? "lg" : "md"} busy={view.busy} onClick={() => screen.reload()}>
                {authStrings.auth.tryAgain}
            </Button>
        </div>
    );
}

function AccountContent({ screen, view }: PartProps) {
    const account = view.account;
    // Which row's action is running, so only it shows the loader.
    const [pressed, setPressed] = useState<string | null>(null);
    if (!account) return null;
    const act = (key: string, run: () => void) => () => {
        if (view.busy) return;
        setPressed(key);
        run();
    };
    const running = (key: string) => view.busy && pressed === key;
    return (
        <div className="bd-account">
            <NoticeLine>{view.notice ? text.notices[view.notice.name] : null}</NoticeLine>
            <ProblemLine problem={view.problem} />
            <div className="bd-account-head">
                <span className="bd-account-head__avatar" aria-hidden="true">
                    <Icon name="user" size={26} strokeWidth={1.6} />
                </span>
                <div className="bd-account-head__text">
                    <span className="bd-account-head__name">{account.label}</span>
                    {account.signedInWith && (
                        <span className="bd-account-head__via">{text.signedInWith[account.signedInWith.name]}</span>
                    )}
                </div>
            </div>
            <Section title={text.methods}>
                {view.methods.map((row) => (
                    <MethodLine
                        key={row.kind.name}
                        row={row}
                        busy={view.busy}
                        running={running(`method-${row.kind.name}`)}
                        onAction={act(`method-${row.kind.name}`, () => methodAction(screen, row))}
                    />
                ))}
            </Section>
            <Section title={text.security}>
                {view.security.map((row) => (
                    <SecurityLine
                        key={row.kind.name}
                        row={row}
                        busy={view.busy}
                        running={running(`security-${row.kind.name}`)}
                        onAction={act(`security-${row.kind.name}`, () => securityAction(screen, row))}
                    />
                ))}
            </Section>
            {(view.passkeyAdd.name !== "Hidden" || view.passkeys.length > 0) && (
                <Section title={text.passkeys}>
                    {view.passkeyAdd.name === "Unread" && (
                        <PasskeysUnreadLine busy={view.busy} onRetry={act("passkey-retry", () => screen.reload())} />
                    )}
                    {view.passkeys.map((passkey) => (
                        <PasskeyLine
                            key={passkey.id}
                            passkey={passkey}
                            busy={view.busy}
                            running={running(`passkey-${passkey.id}`)}
                            onRemove={act(`passkey-${passkey.id}`, () => screen.removePasskey(passkey.id))}
                        />
                    ))}
                    <PasskeyAddLine
                        view={view}
                        running={running("passkey-add") || view.passkeyStep.name !== "Idle"}
                        onAdd={act("passkey-add", () => screen.addPasskey())}
                    />
                </Section>
            )}
            <Section title={text.devices}>
                {view.sessions.map((device) => (
                    <DeviceLine
                        key={device.id}
                        device={device}
                        busy={view.busy}
                        running={running(`device-${device.id}`)}
                        onSignOut={act(`device-${device.id}`, () => screen.revokeSession(device.id))}
                    />
                ))}
            </Section>
            <div className="bd-account-sign-out">
                <Button
                    variant="secondary"
                    busy={running("sign-out")}
                    disabled={view.busy && !running("sign-out")}
                    onClick={act("sign-out", () => screen.signOut())}
                >
                    {text.signOut}
                </Button>
                <Button
                    variant="secondary"
                    busy={running("sign-out-all")}
                    disabled={view.busy && !running("sign-out-all")}
                    onClick={act("sign-out-all", () => screen.signOutEverywhere())}
                >
                    {text.signOutEverywhere}
                </Button>
            </div>
            <section className="bd-account-delete" aria-labelledby="account-delete-title">
                <div className="bd-account-delete__text">
                    <h2 id="account-delete-title" className="bd-account-delete__title">
                        {text.delete}
                    </h2>
                    <span className="bd-account-row__detail">{text.deleteDetail}</span>
                </div>
                <TextAction danger disabled={view.busy} onClick={() => screen.showDeleteAccount()}>
                    {text.deleteAction}
                </TextAction>
            </section>
        </div>
    );
}

function methodAction(screen: AccountScreen, row: MethodRow) {
    switch (row.action.name) {
        case "AddEmail":
            return screen.showAddEmail();
        case "SetPassword":
        case "ChangePassword":
            return screen.showSetPassword();
        case "Connect":
            return screen.connectGoogle();
        case "Remove":
            return screen.disconnect(row.kind);
    }
}

function securityAction(screen: AccountScreen, row: SecurityRow) {
    switch (row.action.name) {
        case "SetUp":
            return screen.startAuthenticatorSetup();
        case "TurnOff":
            return screen.turnOffAuthenticator();
        case "NewCodes":
            return screen.showNewRecoveryCodes();
    }
}

/** A titled card of rows with a hairline between them. */
function Section({ title, children }: { title: string; children: ReactNode }) {
    return (
        <section className="bd-account-section" aria-label={title}>
            <h2 className="bd-account-section__title">{title}</h2>
            <div className="bd-settings-card">{children}</div>
        </section>
    );
}

/** A setting: its name, its state under it, and an action at the end, which wraps under it on narrow screens. */
function Row({
    title,
    detail,
    compact = false,
    live = false,
    trailing,
}: {
    title: string;
    detail?: ReactNode;
    compact?: boolean;
    /** The detail is announced when it changes, such as "Saving…". */
    live?: boolean;
    trailing?: ReactNode;
}) {
    return (
        <div className={classes("bd-account-row", compact && "bd-account-row--compact")}>
            <div className="bd-account-row__text">
                <span className="bd-account-row__title">{title}</span>
                <span className="bd-account-row__detail" aria-live={live ? "polite" : undefined}>
                    {detail}
                </span>
            </div>
            {trailing}
        </div>
    );
}

function RowButton({
    children,
    label,
    busy,
    running,
    danger = false,
    onClick,
}: {
    children: ReactNode;
    label?: string;
    busy: boolean;
    running: boolean;
    danger?: boolean;
    onClick: () => void;
}) {
    return (
        <Button
            variant="secondary"
            className={classes("bd-account-row__action", danger && "bd-account-row__action--danger")}
            aria-label={label}
            busy={running}
            disabled={busy && !running}
            onClick={onClick}
        >
            {children}
        </Button>
    );
}

function MethodLine({
    row,
    busy,
    running,
    onAction,
}: {
    row: MethodRow;
    busy: boolean;
    running: boolean;
    onAction: () => void;
}) {
    return (
        <Row
            title={text.methodTitles[row.title.name]}
            detail={row.detail.name === "Address" ? row.address : text.methodDetails[row.detail.name]}
            trailing={
                <RowButton busy={busy} running={running} danger={row.action.name === "Remove"} onClick={onAction}>
                    {text.methodActions[row.action.name]}
                </RowButton>
            }
        />
    );
}

function SecurityLine({
    row,
    busy,
    running,
    onAction,
}: {
    row: SecurityRow;
    busy: boolean;
    running: boolean;
    onAction: () => void;
}) {
    const authenticator = row.kind.name === "Authenticator";
    return (
        <Row
            title={authenticator ? text.authenticator : text.recoveryCodes}
            detail={
                authenticator
                    ? row.on
                        ? text.authenticatorOn
                        : text.authenticatorOff
                    : text.recoveryLeft(row.recoveryCodesLeft ?? 0)
            }
            trailing={
                <RowButton busy={busy} running={running} danger={row.action.name === "TurnOff"} onClick={onAction}>
                    {text.securityActions[row.action.name]}
                </RowButton>
            }
        />
    );
}

/** The Passkeys card's first row when the list could not be read: it says so, and offers Try again, not "none". */
function PasskeysUnreadLine({ busy, onRetry }: { busy: boolean; onRetry: () => void }) {
    return (
        <Row
            title={text.passkeysUnread}
            trailing={
                <RowButton busy={busy} running={false} onClick={onRetry}>
                    {authStrings.auth.tryAgain}
                </RowButton>
            }
        />
    );
}

/**
 * The Passkeys card's last row, as the apps draw it: Add passkey with what adding is doing, or why this browser cannot.
 * Its pill says Add, and its accessible name is Add passkey, which holds the visible word. Nothing shows while the
 * list is unread or when the account has one on this device.
 */
function PasskeyAddLine({ view, running, onAdd }: { view: AccountView; running: boolean; onAdd: () => void }) {
    if (view.passkeyAdd.name === "Unsupported") return <Row title={text.passkeysUnsupported} />;
    if (view.passkeyAdd.name !== "Offered") return null;
    return (
        <Row
            title={text.addPasskey}
            detail={view.passkeyNote ? text.passkeyNotes[view.passkeyNote.name] : null}
            live
            trailing={
                <RowButton label={text.addPasskey} busy={view.busy} running={running} onClick={onAdd}>
                    {text.add}
                </RowButton>
            }
        />
    );
}

function PasskeyLine({
    passkey,
    busy,
    running,
    onRemove,
}: {
    passkey: PasskeyRow;
    busy: boolean;
    running: boolean;
    onRemove: () => void;
}) {
    const kind = text.passkeyKinds[passkey.kind.name];
    // "This device" names where a synced passkey or a security key lives too, before its kind.
    const here = passkey.marksThisDevice ? text.passkeyKinds.ThisDevice : null;
    const first = [here, kind, passkey.addedOn ? text.passkeyAdded(passkey.addedOn) : null].filter(Boolean).join(" · ");
    const used = passkey.lastUsedOn ? text.passkeyLastUsed(passkey.lastUsedOn) : text.passkeyNeverUsed;
    return (
        <Row
            compact
            title={passkey.name}
            detail={
                <>
                    {first}
                    <br />
                    {used}
                </>
            }
            trailing={
                <RowButton
                    label={text.removePasskey(passkey.name)}
                    busy={busy}
                    running={running}
                    danger
                    onClick={onRemove}
                >
                    {text.methodActions.Remove}
                </RowButton>
            }
        />
    );
}

function DeviceLine({
    device,
    busy,
    running,
    onSignOut,
}: {
    device: DeviceRow;
    busy: boolean;
    running: boolean;
    onSignOut: () => void;
}) {
    const name = device.name ?? text.unknownDevice;
    let detail: string | null = null;
    if (device.activeNow) detail = text.activeNow;
    else if (device.lastActiveOn) detail = text.lastActive(device.lastActiveOn);
    return (
        <Row
            compact
            title={name}
            detail={detail}
            trailing={
                device.current ? (
                    <Tag className="bd-account-row__tag">{text.thisDevice}</Tag>
                ) : (
                    <RowButton label={text.signOutDeviceNamed(name)} busy={busy} running={running} onClick={onSignOut}>
                        {text.signOutDevice}
                    </RowButton>
                )
            }
        />
    );
}

// Focused steps

interface PanelProps extends PartProps {
    panel: AccountPanelView;
    onSignInAgain: () => void;
}

function Panel(props: PanelProps) {
    switch (props.panel.kind.name) {
        case "AuthenticatorSetup":
            return <AuthenticatorSetupPanel {...props} />;
        case "RecoveryCodes":
            return <RecoveryCodesPanel {...props} />;
        case "SetPassword":
            return <SetPasswordPanel {...props} />;
        case "AddEmail":
            return <AddEmailPanel {...props} />;
        case "ConfirmNewRecoveryCodes":
            return <ConfirmNewCodesPanel {...props} />;
        case "StepUp":
            return <StepUpPanel {...props} />;
        case "ConfirmDelete":
            return <DeletePanel {...props} />;
    }
}

function PanelForm({ onSubmit, children }: { onSubmit: () => void; children: ReactNode }) {
    return (
        <form
            className="bd-auth__form"
            noValidate
            onSubmit={(event: FormEvent) => {
                event.preventDefault();
                onSubmit();
            }}
        >
            {children}
        </form>
    );
}

function PanelButton({
    busy,
    disabled,
    submit = true,
    onClick,
    children,
}: {
    busy: boolean;
    disabled?: boolean;
    submit?: boolean;
    onClick?: () => void;
    children: ReactNode;
}) {
    const phone = usePhoneLayout();
    return (
        <Button
            type={submit ? "submit" : "button"}
            variant="primary"
            size={phone ? "lg" : "md"}
            block
            busy={busy}
            disabled={disabled}
            onClick={onClick}
        >
            {children}
        </Button>
    );
}

function CancelLink({ screen, view }: PartProps) {
    return (
        <TextAction disabled={view.busy} onClick={() => screen.dismissPanel()}>
            {text.cancel}
        </TextAction>
    );
}

/** Copies a value Kotlin gives only when asked, such as the setup key, and says whether it worked. */
function CopyButton({ value }: { value: () => string | null | undefined }) {
    const toast = useToast();
    const [copied, setCopied] = useState(false);
    return (
        <Button
            variant="secondary"
            className="bd-account-row__action"
            onClick={() => {
                const copy = value();
                if (!copy) return;
                navigator.clipboard.writeText(copy).then(
                    () => setCopied(true),
                    () => toast(text.notCopied),
                );
            }}
        >
            <span aria-live="polite">{copied ? text.copied : text.copy}</span>
        </Button>
    );
}

function AuthenticatorSetupPanel({ screen, view }: PanelProps) {
    const app = useApp();
    const rules = app.authRules;
    const phone = usePhoneLayout();
    // Asked for once while the step is open, and gone with it.
    const qr = useMemo(() => screen.qrCode(), [screen]);
    const key = screen.authenticatorKey();
    const code = useSecret();
    const [whole, setWhole, edits] = useTyped(false);
    const [other, setOther] = useState(false);
    const guard = useSubmitGuard(view, edits);
    const submitted = useFocusOnProblem(view.problem, () => code.ref.current);
    // A phone cannot scan its own screen, so it shows the key first and the code for another device on request.
    const keyFirst = phone || !qr;
    const keyBox = (
        <div className="bd-account-copy">
            <span className="bd-account-copy__label">{text.authenticatorKey}</span>
            <span className="bd-account-copy__value">{key}</span>
            <CopyButton value={() => screen.authenticatorKeyToCopy()} />
        </div>
    );
    return (
        <>
            <AuthText>{text.authenticatorIntro}</AuthText>
            {keyFirst ? keyBox : qr && <QrCode matrix={qr} label={text.authenticatorQr} />}
            {qr && (
                <div className="bd-account-disclosure">
                    <button
                        type="button"
                        className="bd-auth-link"
                        aria-expanded={other}
                        onClick={() => setOther((open) => !open)}
                    >
                        {keyFirst ? text.authenticatorShowQr : text.authenticatorManual}
                        <Icon className="bd-account-disclosure__chevron" name="chevronDown" size={16} strokeWidth={2} />
                    </button>
                    {other && (keyFirst ? <QrCode matrix={qr} label={text.authenticatorQr} /> : keyBox)}
                </div>
            )}
            <PanelForm
                onSubmit={() => {
                    const typed = code.take();
                    if (!rules.canConfirmCode(typed, view.busy)) return;
                    guard(() => {
                        submitted();
                        screen.confirmAuthenticator(typed);
                        code.clear();
                        setWhole(false);
                    });
                }}
            >
                <CodeField
                    secret={code}
                    hint={text.authenticatorEnterCode}
                    maxLength={rules.maxLength(FieldKind.Code)}
                    sanitize={(value) => rules.sanitize(FieldKind.Code, value)}
                    onValue={(value) => setWhole(rules.isCompleteCode(value))}
                    readOnly={view.busy}
                    error={view.problem ? problemMessage(view.problem) : null}
                />
                <PanelButton busy={view.busy} disabled={!whole && !view.busy}>
                    {authStrings.auth.verify}
                </PanelButton>
            </PanelForm>
            <LinkGroup>
                <CancelLink screen={screen} view={view} />
            </LinkGroup>
        </>
    );
}

function RecoveryCodesPanel({ screen }: PanelProps) {
    // Shown once, read from Kotlin while the step is open and never kept by the page.
    const codes = screen.recoveryCodes() ?? [];
    return (
        <>
            <AuthText>{text.recoveryIntro}</AuthText>
            <div className="bd-account-copy">
                <ul className="bd-account-codes">
                    {codes.map((code) => (
                        <li key={code}>{code}</li>
                    ))}
                </ul>
                <CopyButton value={() => screen.recoveryCodesToCopy()} />
            </div>
            <PanelButton busy={false} submit={false} onClick={() => screen.dismissPanel()}>
                {text.done}
            </PanelButton>
        </>
    );
}

function SetPasswordPanel({ screen, view, panel }: PanelProps) {
    const app = useApp();
    const rules = app.authRules;
    const password = useSecret();
    const [typed, setTyped, edits] = useTyped({ filled: false, long: false });
    const [revealed, setRevealed] = useReveal();
    const guard = useSubmitGuard(view, edits);
    const submitted = useFocusOnProblem(view.problem, () => password.ref.current);
    return (
        <>
            <AuthText>
                {text.passwordIntro[0]}
                <strong className="bd-auth__emphasis">{view.account?.label}</strong>
                {text.passwordIntro[1]}
            </AuthText>
            <PanelForm
                onSubmit={() => {
                    const secret = password.take();
                    if (!rules.canSavePassword(secret, view.busy)) return;
                    guard(() => {
                        submitted();
                        screen.setPassword(secret);
                        password.clear();
                        setTyped({ filled: false, long: false });
                        setRevealed(false);
                    });
                }}
            >
                <SecretField
                    secret={password}
                    label={authStrings.auth.password}
                    maxLength={rules.maxLength(FieldKind.NewPassword)}
                    onValue={(value) =>
                        setTyped({
                            filled: rules.canSavePassword(value, false),
                            long: rules.meetsPasswordLength(value),
                        })
                    }
                    autoComplete="new-password"
                    readOnly={view.busy}
                    revealed={revealed}
                    onRevealed={setRevealed}
                    hint={<PasswordRule met={typed.long} length={rules.minPasswordLength} />}
                    error={view.problem ? problemMessage(view.problem) : null}
                />
                <PanelButton busy={view.busy} disabled={!typed.filled && !view.busy}>
                    {text.save}
                </PanelButton>
            </PanelForm>
            <LinkGroup>
                {panel.changing && (
                    <TextAction danger disabled={view.busy} onClick={() => screen.removePassword()}>
                        {text.removePassword}
                    </TextAction>
                )}
                <CancelLink screen={screen} view={view} />
            </LinkGroup>
        </>
    );
}

function AddEmailPanel({ screen, view, panel }: PanelProps) {
    const app = useApp();
    const rules = app.authRules;
    const [email, setEmail] = useState("");
    const code = useSecret();
    const [whole, setWhole, edits] = useTyped(false);
    const field = useRef<HTMLInputElement>(null);
    const guard = useSubmitGuard(view, `${email}:${edits}`);
    const submitted = useFocusOnProblem(view.problem, () => field.current ?? code.ref.current);
    const message = view.problem ? problemMessage(view.problem) : null;
    const sentTo = panel.codeSentTo ?? null;
    return (
        <>
            {sentTo === null ? (
                <PanelForm
                    key="address"
                    onSubmit={() => {
                        if (!rules.canSendEmailCode(email, view.busy)) return;
                        guard(() => {
                            submitted();
                            screen.addEmailStart(email);
                        });
                    }}
                >
                    <TextField
                        ref={field}
                        email
                        label={authStrings.auth.email}
                        placeholder={authStrings.auth.emailPlaceholder}
                        maxLength={rules.maxLength(FieldKind.Email)}
                        value={email}
                        onValue={setEmail}
                        autoComplete="email"
                        inputMode="email"
                        autoCapitalize="none"
                        autoCorrect="off"
                        spellCheck={false}
                        readOnly={view.busy}
                        error={message}
                    />
                    <PanelButton busy={view.busy} disabled={!rules.canSendEmailCode(email, view.busy) && !view.busy}>
                        {authStrings.auth.sendCode}
                    </PanelButton>
                </PanelForm>
            ) : (
                <>
                    <AuthText>
                        {authStrings.auth.codeSent[0]}
                        <strong className="bd-auth__emphasis">{sentTo}</strong>
                        {authStrings.auth.codeSent[1]}
                    </AuthText>
                    <PanelForm
                        key="code"
                        onSubmit={() => {
                            const typed = code.take();
                            if (!rules.canConfirmCode(typed, view.busy)) return;
                            guard(() => {
                                submitted();
                                screen.addEmailVerify(typed);
                                code.clear();
                                setWhole(false);
                            });
                        }}
                    >
                        <CodeField
                            secret={code}
                            maxLength={rules.maxLength(FieldKind.Code)}
                            sanitize={(value) => rules.sanitize(FieldKind.Code, value)}
                            onValue={(value) => setWhole(rules.isCompleteCode(value))}
                            readOnly={view.busy}
                            error={message}
                        />
                        <PanelButton busy={view.busy} disabled={!whole && !view.busy}>
                            {authStrings.auth.confirm}
                        </PanelButton>
                    </PanelForm>
                </>
            )}
            <LinkGroup>
                <CancelLink screen={screen} view={view} />
            </LinkGroup>
        </>
    );
}

function ConfirmNewCodesPanel({ screen, view }: PanelProps) {
    const guard = useSubmitGuard(view);
    return (
        <>
            <AuthText>{text.recoveryNewIntro}</AuthText>
            <ProblemLine problem={view.problem} />
            <PanelButton
                busy={view.busy}
                submit={false}
                onClick={() => {
                    if (!view.busy) guard(() => screen.newRecoveryCodes());
                }}
            >
                {text.securityActions.NewCodes}
            </PanelButton>
            <LinkGroup>
                <CancelLink screen={screen} view={view} />
            </LinkGroup>
        </>
    );
}

function StepUpPanel({ screen, view, panel, onSignInAgain }: PanelProps) {
    const app = useApp();
    const rules = app.authRules;
    const [recovery, setRecovery] = useState(false);
    const code = useSecret();
    const [ready, setReady, edits] = useTyped(false);
    const guard = useSubmitGuard(view, `${recovery}:${edits}`);
    // A passkey that failed is not the fault of the code field.
    const codeProblem = view.problem && view.problem.code.name !== "PasskeyRejected" ? view.problem : null;
    const submitted = useFocusOnProblem(codeProblem, () => code.ref.current);
    const switchTo = (next: boolean) => {
        setRecovery(next);
        setReady(false);
    };
    const passkey = panel.offersPasskey && (
        <TextAction
            disabled={view.busy}
            onClick={() => {
                if (!view.busy) guard(() => screen.stepUpWithPasskey());
            }}
        >
            {authStrings.auth.useMethod.Passkey}
        </TextAction>
    );
    if (!panel.withAuthenticator) {
        return (
            <>
                <AuthText>{panel.offersPasskey ? text.stepUpRecent : text.stepUpRecentNoPasskey}</AuthText>
                <ProblemLine problem={view.problem} />
                <LinkGroup>
                    {passkey}
                    <TextAction disabled={view.busy} onClick={onSignInAgain}>
                        {text.signInAgain}
                    </TextAction>
                    <CancelLink screen={screen} view={view} />
                </LinkGroup>
            </>
        );
    }
    return (
        <>
            <AuthText>{text.stepUpApp}</AuthText>
            <ProblemLine problem={codeProblem ? null : view.problem} />
            <PanelForm
                onSubmit={() => {
                    const typed = code.take();
                    if (!rules.canVerifyCode(typed, recovery, view.busy)) return;
                    guard(() => {
                        submitted();
                        if (recovery) screen.stepUpWithRecoveryCode(typed);
                        else screen.stepUpWithCode(typed);
                        code.clear();
                        setReady(false);
                    });
                }}
            >
                {recovery ? (
                    <RecoveryField
                        key="recovery"
                        secret={code}
                        label={authStrings.auth.recoveryCode}
                        maxLength={rules.maxLength(FieldKind.RecoveryCode)}
                        onValue={(value) => setReady(rules.canVerifyCode(value, true, false))}
                        readOnly={view.busy}
                        error={codeProblem ? problemMessage(codeProblem) : null}
                    />
                ) : (
                    <CodeField
                        key="code"
                        secret={code}
                        maxLength={rules.maxLength(FieldKind.Code)}
                        sanitize={(value) => rules.sanitize(FieldKind.Code, value)}
                        onValue={(value) => setReady(rules.canVerifyCode(value, false, false))}
                        readOnly={view.busy}
                        error={codeProblem ? problemMessage(codeProblem) : null}
                    />
                )}
                <PanelButton busy={view.busy} disabled={!ready && !view.busy}>
                    {authStrings.auth.verify}
                </PanelButton>
            </PanelForm>
            <LinkGroup>
                <TextAction disabled={view.busy} onClick={() => switchTo(!recovery)}>
                    {recovery ? authStrings.auth.useMethod.AuthenticatorApp : authStrings.auth.useMethod.RecoveryCode}
                </TextAction>
                {passkey}
                <CancelLink screen={screen} view={view} />
            </LinkGroup>
            <SupportNote />
        </>
    );
}

/** The last step before an account is erased, as WebAuthDelete draws it: Delete stays off until the box is ticked. */
function DeletePanel({ screen, view }: PanelProps) {
    const app = useApp();
    const phone = usePhoneLayout();
    const [understood, setUnderstood] = useState(false);
    const guard = useSubmitGuard(view);
    return (
        <>
            <AuthText strong>
                {text.deleteIntro[0]}
                <strong className="bd-auth__emphasis">{view.account?.label}</strong>
                {text.deleteIntro[1]}
            </AuthText>
            <ul className="bd-account-points">
                {text.deletePoints.map((point) => (
                    <li key={point}>{point}</li>
                ))}
            </ul>
            <label className="bd-account-check">
                <input
                    type="checkbox"
                    checked={understood}
                    disabled={view.busy}
                    onChange={(event) => setUnderstood(event.target.checked)}
                />
                {text.deleteUnderstand}
            </label>
            <ProblemLine problem={view.problem} />
            <div className="bd-account-delete__actions">
                <Button
                    variant="primary"
                    className="bd-button--danger"
                    size={phone ? "lg" : "md"}
                    block={phone}
                    busy={view.busy}
                    disabled={!app.authRules.canDeleteAccount(understood, view.busy) && !view.busy}
                    onClick={() => {
                        if (!app.authRules.canDeleteAccount(understood, view.busy)) return;
                        guard(() => screen.deleteAccount(understood));
                    }}
                >
                    {text.deleteButton}
                </Button>
                <Button variant="secondary" block={phone} disabled={view.busy} onClick={() => screen.dismissPanel()}>
                    {text.keepAccount}
                </Button>
            </div>
        </>
    );
}
