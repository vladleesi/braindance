// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { FieldKind, type SecondFactorKind, type SignInScreen, type SignInView } from "braindance";
import { type FormEvent, type ReactNode, type RefObject, useEffect, useRef, useState } from "react";
import googleLogo from "../../../../shared/src/commonMain/composeResources/drawable/ic_google_g.png";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import {
    AccountNameForManagers,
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
    EmailChip,
    LegalNote,
    LinkGroup,
    NoticeLine,
    OrDivider,
    ProblemLine,
    problemMessage,
    SupportNote,
    TextAction,
    useFocusOnProblem,
    useLeave,
    useSubmitGuard,
} from "../components/auth/AuthParts";
import { authStrings } from "../components/auth/authStrings";
import { usePhoneLayout } from "../components/browse/PageParts";
import { Button } from "../components/ui/Button";
import { FallbackImage } from "../components/ui/FallbackImage";
import { Loader } from "../components/ui/Loader";
import type { PageProps } from "../router/pages";
import { useLocation, usePageHolder, useRouter } from "../router/RouterContext";
import { usePageTitle } from "../router/title";

interface StepProps {
    screen: SignInScreen;
    view: SignInView;
}

/**
 * Sign-in, one step at a time: the address first, then the password for everyone, or creating an account from there,
 * a code to confirm a new address, a password reset, and a second factor. Google and passkeys start on the first step.
 * Kotlin runs every step; this page shows them, and keeps a typed password or code only in the step that asks for it,
 * until it is submitted or the step ends.
 */
export default function SignInPage(_: PageProps) {
    const app = useApp();
    const router = useRouter();
    const { from } = useLocation();
    const screen = usePageHolder("sign-in", () => app.openSignIn(from));
    const view = useObservable(screen.state);
    const leave = useLeave();
    const stage = view.stage.name;
    // While the new account's username is being claimed the page still reads as signing in. A claim that works
    // never shows a question, and one that fails turns into the step that asks.
    const claiming = stage === "ChooseUsername" && view.busy;
    const title = authStrings.auth.titles[claiming ? "Completing" : stage];
    usePageTitle(title);

    // Signed in: on to the page the person came from, in place of this one, so Back does not return to sign-in.
    const left = useRef(false);
    useEffect(() => {
        if (!view.done || left.current) return;
        left.current = true;
        router.navigate(view.nextPath, { replace: true });
    }, [view, router]);

    // Each step, and each second factor, starts with empty fields.
    const step = stage === "SecondFactor" ? `${stage}-${view.secondFactorMethod?.name ?? ""}` : stage;
    return (
        <AuthLayout
            title={title}
            step={step}
            onBack={() => {
                if (!screen.back()) leave();
            }}
        >
            <Step key={step} screen={screen} view={view} />
        </AuthLayout>
    );
}

function Step({ screen, view }: StepProps) {
    switch (view.stage.name) {
        case "Options":
            return <OptionsStep screen={screen} view={view} />;
        case "EmailSignIn":
            return <PasswordStep screen={screen} view={view} />;
        case "EmailSignUp":
            return <CreateAccountStep screen={screen} view={view} />;
        case "ConfirmEmail":
            return <ConfirmEmailStep screen={screen} view={view} />;
        case "ForgotPassword":
            return <ForgotPasswordStep screen={screen} view={view} />;
        case "ResetPassword":
            return <ResetPasswordStep screen={screen} view={view} />;
        case "SecondFactor":
            return <SecondFactorStep screen={screen} view={view} />;
        case "ChooseUsername":
            return <ChooseUsernameStep screen={screen} view={view} />;
        default:
            // Back from a provider, and signed in on the way to the next page.
            return (
                <div className="bd-auth__waiting" role="status">
                    <Loader />
                    <AuthText>{authStrings.auth.completing}</AuthText>
                </div>
            );
    }
}

/** A step's form: it never submits itself, since the page's policy allows no form action. */
function StepForm({ onSubmit, children }: { onSubmit: () => void; children: ReactNode }) {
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

/** The step's main action, larger on phones as the WebMAuth artboards draw it. */
function PrimaryButton({ busy, disabled, children }: { busy: boolean; disabled?: boolean; children: ReactNode }) {
    const phone = usePhoneLayout();
    return (
        <Button type="submit" variant="primary" size={phone ? "lg" : "md"} block busy={busy} disabled={disabled}>
            {children}
        </Button>
    );
}

function OptionsStep({ screen, view }: StepProps) {
    const app = useApp();
    const rules = app.authRules;
    const phone = usePhoneLayout();
    const [email, setEmail] = useState(view.email);
    // Which button started what is running, so only it shows the loader.
    const [pressed, setPressed] = useState<"email" | "google" | "passkey" | null>(null);
    const emailField = useRef<HTMLInputElement>(null);
    const guard = useSubmitGuard(view, email);
    const emailError = view.emailProblem && view.problem ? problemMessage(view.problem) : null;
    const submitted = useFocusOnProblem(view.emailProblem ? view.problem : null, () => emailField.current);
    const start = (which: "email" | "google" | "passkey", run: () => void) => {
        if (view.busy) return;
        guard(() => {
            setPressed(which);
            run();
        });
    };
    const google = view.providers.some((provider) => provider.name === "Google");
    return (
        <>
            <AuthText>{authStrings.auth.intro}</AuthText>
            <ProblemLine problem={view.emailProblem ? null : view.problem} />
            <StepForm
                onSubmit={() => {
                    if (!rules.canContinueWithEmail(view.busy)) return;
                    start("email", () => {
                        submitted();
                        screen.setEmail(email);
                        screen.continueWithEmail();
                    });
                }}
            >
                <TextField
                    ref={emailField}
                    email
                    label={authStrings.auth.email}
                    placeholder={authStrings.auth.emailPlaceholder}
                    maxLength={rules.maxLength(FieldKind.Email)}
                    value={email}
                    onValue={setEmail}
                    autoComplete="username"
                    inputMode="email"
                    autoCapitalize="none"
                    autoCorrect="off"
                    spellCheck={false}
                    readOnly={view.busy}
                    error={emailError}
                />
                <PrimaryButton busy={view.busy && pressed === "email"} disabled={view.busy && pressed !== "email"}>
                    {authStrings.auth.continue}
                </PrimaryButton>
            </StepForm>
            {(google || view.passkeysSupported) && (
                <>
                    <OrDivider />
                    <div className="bd-auth__providers">
                        {google && (
                            <Button
                                variant="secondary"
                                className="bd-google"
                                size={phone ? "lg" : "md"}
                                block
                                busy={view.busy && pressed === "google"}
                                disabled={view.busy && pressed !== "google"}
                                onClick={() => start("google", () => screen.signInWithGoogle())}
                            >
                                <FallbackImage className="bd-google__logo" src={googleLogo} alt="" fallback={null} />
                                {authStrings.auth.continueWithGoogle}
                            </Button>
                        )}
                        {google && app.gameImport.keepsHiddenPicks() && (
                            <p className="bd-auth__small">{authStrings.auth.importWarning}</p>
                        )}
                        {view.passkeysSupported && (
                            <Button
                                variant="secondary"
                                size={phone ? "lg" : "md"}
                                block
                                icon="key"
                                busy={view.busy && pressed === "passkey"}
                                disabled={view.busy && pressed !== "passkey"}
                                onClick={() => start("passkey", () => screen.signInWithPasskey())}
                            >
                                {authStrings.auth.signInWithPasskey}
                            </Button>
                        )}
                    </div>
                </>
            )}
            <LegalNote parts={authStrings.auth.legalSignIn} />
        </>
    );
}

function PasswordStep({ screen, view }: StepProps) {
    const app = useApp();
    const rules = app.authRules;
    const phone = usePhoneLayout();
    const password = useSecret();
    const [filled, setFilled, edits] = useTyped(false);
    const [revealed, setRevealed] = useReveal();
    const guard = useSubmitGuard(view, edits);
    const submitted = useFocusOnProblem(view.problem, () => password.ref.current);
    return (
        <>
            <NoticeLine>{view.notice?.name === "PasswordReset" ? authStrings.auth.passwordResetDone : null}</NoticeLine>
            <EmailChip email={view.email} disabled={view.busy} onChange={() => screen.showOptions()} />
            <StepForm
                onSubmit={() => {
                    const typed = password.take();
                    if (!rules.canSignIn(view.email, typed, view.busy)) return;
                    guard(() => {
                        submitted();
                        screen.signIn(typed);
                        password.clear();
                        setFilled(false);
                        setRevealed(false);
                    });
                }}
            >
                <AccountNameForManagers email={view.email} />
                <SecretField
                    secret={password}
                    label={authStrings.auth.password}
                    labelAction={
                        <TextAction disabled={view.busy} onClick={() => screen.showForgotPassword()}>
                            {authStrings.auth.forgotPassword}
                        </TextAction>
                    }
                    maxLength={rules.maxLength(FieldKind.Password)}
                    onValue={(text) => setFilled(rules.canSignIn(view.email, text, false))}
                    autoComplete="current-password"
                    readOnly={view.busy}
                    revealed={revealed}
                    onRevealed={setRevealed}
                    error={view.problem ? problemMessage(view.problem) : null}
                />
                <PrimaryButton busy={view.busy} disabled={!filled && !view.busy}>
                    {authStrings.auth.signIn}
                </PrimaryButton>
            </StepForm>
            {/* Nothing here says whether the address has an account: someone new picks this, and nobody is told. */}
            <Button
                variant="secondary"
                size={phone ? "lg" : "md"}
                block
                disabled={view.busy}
                onClick={() => screen.showCreateAccount()}
            >
                {authStrings.auth.newHere}
            </Button>
        </>
    );
}

function CreateAccountStep({ screen, view }: StepProps) {
    const app = useApp();
    const rules = app.authRules;
    // What was typed before the code step stays when Back returns here. It is public, unlike the password.
    const [username, setUsername] = useState(view.username);
    const usernameField = useRef<HTMLInputElement>(null);
    const password = useSecret();
    const [typed, setTyped, edits] = useTyped({ filled: false, long: false });
    const [revealed, setRevealed] = useReveal();
    const guard = useSubmitGuard(view, edits);
    // The password's hook comes first, so a username refused at the same time takes focus last: it comes first.
    const submittedPassword = useFocusOnProblem(view.problem, () => password.ref.current);
    const submittedUsername = useFocusOnProblem(view.usernameProblem, () => usernameField.current);
    return (
        <>
            <AuthText>{authStrings.auth.createIntro}</AuthText>
            <EmailChip email={view.email} disabled={view.busy} onChange={() => screen.showOptions()} />
            <StepForm
                onSubmit={() => {
                    const secret = password.take();
                    if (!rules.canSignUp(view.email, secret, view.busy)) return;
                    guard(() => {
                        submittedPassword();
                        submittedUsername();
                        // Kotlin checks the username. A refusal sends nothing, so the password stays as typed.
                        if (!screen.signUp(secret)) return false;
                        password.clear();
                        setTyped({ filled: false, long: false });
                        setRevealed(false);
                        return true;
                    });
                }}
            >
                <UsernameField
                    ref={usernameField}
                    value={username}
                    readOnly={view.busy}
                    error={usernameMessage(view)}
                    onValue={(text) => {
                        setUsername(text);
                        screen.setUsername(text);
                    }}
                />
                <AccountNameForManagers email={view.email} />
                <SecretField
                    secret={password}
                    label={authStrings.auth.password}
                    maxLength={rules.maxLength(FieldKind.NewPassword)}
                    onValue={(text) =>
                        setTyped({
                            filled: rules.canSignUp(view.email, text, false),
                            long: rules.meetsPasswordLength(text),
                        })
                    }
                    autoComplete="new-password"
                    readOnly={view.busy}
                    revealed={revealed}
                    onRevealed={setRevealed}
                    hint={<PasswordRule met={typed.long} length={rules.minPasswordLength} />}
                    error={view.problem ? problemMessage(view.problem) : null}
                />
                <PrimaryButton busy={view.busy} disabled={!typed.filled && !view.busy}>
                    {authStrings.auth.createAccount}
                </PrimaryButton>
            </StepForm>
            <LegalNote parts={authStrings.auth.legalSignUp} />
        </>
    );
}

/** The words for the username's refusal, or null when there is none. Only these three belong to this field. */
function usernameMessage(view: SignInView): string | null {
    const key = view.usernameProblem?.name;
    return key === "UsernameRequired" || key === "UsernameInvalid" || key === "UsernameTaken"
        ? authStrings.auth.usernameProblems[key]
        : null;
}

/**
 * The username, with an @ before it and its rule under it. It is a public name, so the page keeps what is typed and
 * asks no autofill for a person's name or a saved username. The name and id of the input carry no "username", which
 * password managers read as the account to sign in with.
 */
function UsernameField({
    ref,
    value,
    readOnly,
    error,
    onValue,
}: {
    ref: RefObject<HTMLInputElement | null>;
    value: string;
    readOnly: boolean;
    error: string | null;
    onValue: (text: string) => void;
}) {
    const app = useApp();
    return (
        <TextField
            ref={ref}
            label={authStrings.auth.username}
            prefixText="@"
            hint={authStrings.auth.usernameHint}
            // The limit stops typing and pasting at 30. Kotlin refuses anything longer that reaches it another way.
            maxLength={app.profileRules.maxHandle}
            value={value}
            onValue={onValue}
            autoComplete="nickname"
            autoCapitalize="none"
            autoCorrect="off"
            spellCheck={false}
            readOnly={readOnly}
            error={error}
        />
    );
}

/**
 * The account exists and its username was not set: the first claim failed, or is still running. While it runs the
 * step shows the same waiting line as the end of any sign-in, so a claim that works never flashes a question. A step
 * that fails comes back with what was typed, the reason under the field, and focus in it.
 */
function ChooseUsernameStep({ screen, view }: StepProps) {
    const [username, setUsername] = useState(view.username);
    const field = useRef<HTMLInputElement>(null);
    const guard = useSubmitGuard(view, username);
    const submitted = useFocusOnProblem(view.usernameProblem, () => field.current);
    // The field starts focused, and again each time the step comes back from a claim.
    useEffect(() => {
        if (!view.busy) field.current?.focus();
    }, [view.busy]);
    if (view.busy) {
        return (
            <div className="bd-auth__waiting" role="status">
                <Loader />
                <AuthText>{authStrings.auth.completing}</AuthText>
            </div>
        );
    }
    return (
        <>
            <AuthText>{authStrings.auth.chooseUsernameIntro}</AuthText>
            <StepForm
                onSubmit={() => {
                    guard(() => {
                        submitted();
                        screen.saveUsername();
                    });
                }}
            >
                <UsernameField
                    ref={field}
                    value={username}
                    readOnly={false}
                    error={usernameMessage(view)}
                    onValue={(text) => {
                        setUsername(text);
                        screen.setUsername(text);
                    }}
                />
                <ProblemLine problem={view.problem} />
                <PrimaryButton busy={false}>{authStrings.accountPage.save}</PrimaryButton>
            </StepForm>
            <LinkGroup>
                <TextAction onClick={() => void screen.back()}>{authStrings.auth.notNow}</TextAction>
            </LinkGroup>
        </>
    );
}

/** "If you@example.com can get a code, it's on its way." The words never say whether the address has an account. */
function CodeSentText({ email }: { email: string | null | undefined }) {
    return (
        <AuthText>
            {authStrings.auth.codeSent[0]}
            <strong className="bd-auth__emphasis">{email}</strong>
            {authStrings.auth.codeSent[1]}
        </AuthText>
    );
}

function ConfirmEmailStep({ screen, view }: StepProps) {
    const app = useApp();
    const rules = app.authRules;
    const code = useSecret();
    const [whole, setWhole, edits] = useTyped(false);
    const guard = useSubmitGuard(view, edits);
    const submitted = useFocusOnProblem(view.problem, () => code.ref.current);
    return (
        <>
            <CodeSentText email={view.codeSentTo} />
            <StepForm
                onSubmit={() => {
                    const typed = code.take();
                    if (!rules.canConfirmCode(typed, view.busy)) return;
                    guard(() => {
                        submitted();
                        screen.confirmEmail(typed);
                        code.clear();
                        setWhole(false);
                    });
                }}
            >
                <CodeField
                    secret={code}
                    maxLength={rules.maxLength(FieldKind.Code)}
                    sanitize={(text) => rules.sanitize(FieldKind.Code, text)}
                    onValue={(text) => setWhole(rules.isCompleteCode(text))}
                    readOnly={view.busy}
                    error={view.problem ? problemMessage(view.problem) : null}
                />
                <PrimaryButton busy={view.busy} disabled={!whole && !view.busy}>
                    {authStrings.auth.confirm}
                </PrimaryButton>
            </StepForm>
            <div className="bd-auth__after">
                <p className="bd-auth__small">
                    {view.resendSeconds > 0 ? authStrings.auth.codeWait(view.resendClock) : authStrings.auth.codeReady}
                </p>
                <LinkGroup>
                    {rules.canResendCode(view.resendSeconds, view.busy) && (
                        <TextAction onClick={() => screen.resendCode()}>{authStrings.auth.resendCode}</TextAction>
                    )}
                    <TextAction disabled={view.busy} onClick={() => screen.showOptions()}>
                        {authStrings.auth.differentEmail}
                    </TextAction>
                </LinkGroup>
            </div>
        </>
    );
}

function ForgotPasswordStep({ screen, view }: StepProps) {
    const app = useApp();
    const rules = app.authRules;
    const [email, setEmail] = useState(view.email);
    const field = useRef<HTMLInputElement>(null);
    const guard = useSubmitGuard(view, email);
    const submitted = useFocusOnProblem(view.problem, () => field.current);
    return (
        <>
            <AuthText>{authStrings.auth.resetIntro}</AuthText>
            <StepForm
                onSubmit={() => {
                    if (!rules.canSendResetCode(email, view.busy)) return;
                    guard(() => {
                        submitted();
                        screen.setEmail(email);
                        screen.startPasswordReset();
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
                    autoComplete="username"
                    inputMode="email"
                    autoCapitalize="none"
                    autoCorrect="off"
                    spellCheck={false}
                    readOnly={view.busy}
                    error={view.problem ? problemMessage(view.problem) : null}
                />
                <PrimaryButton busy={view.busy} disabled={!rules.canSendResetCode(email, view.busy) && !view.busy}>
                    {authStrings.auth.sendCode}
                </PrimaryButton>
            </StepForm>
        </>
    );
}

function ResetPasswordStep({ screen, view }: StepProps) {
    const app = useApp();
    const rules = app.authRules;
    const code = useSecret();
    const password = useSecret();
    const [typed, setTyped, edits] = useTyped({ whole: false, filled: false, long: false });
    const [revealed, setRevealed] = useReveal();
    const guard = useSubmitGuard(view, edits);
    // A wrong or stale code is the code's problem; anything else is about the new password.
    const codeProblem = view.problem?.code.name === "InvalidCode" || view.problem?.code.name === "Expired";
    const submitted = useFocusOnProblem(view.problem, () => (codeProblem ? code.ref.current : password.ref.current));
    const message = view.problem ? problemMessage(view.problem) : null;
    const update = () => {
        const secret = password.take();
        setTyped({
            whole: rules.isCompleteCode(code.take()),
            filled: rules.canResetPassword(code.take(), secret, false),
            long: rules.meetsPasswordLength(secret),
        });
    };
    return (
        <>
            <CodeSentText email={view.codeSentTo} />
            <StepForm
                onSubmit={() => {
                    const digits = code.take();
                    const secret = password.take();
                    if (!rules.canResetPassword(digits, secret, view.busy)) return;
                    guard(() => {
                        submitted();
                        screen.resetPassword(digits, secret);
                        code.clear();
                        password.clear();
                        setTyped({ whole: false, filled: false, long: false });
                        setRevealed(false);
                    });
                }}
            >
                {view.codeSentTo && <AccountNameForManagers email={view.codeSentTo} />}
                <CodeField
                    secret={code}
                    maxLength={rules.maxLength(FieldKind.Code)}
                    sanitize={(text) => rules.sanitize(FieldKind.Code, text)}
                    onValue={update}
                    readOnly={view.busy}
                    error={codeProblem ? message : null}
                />
                <SecretField
                    secret={password}
                    label={authStrings.auth.password}
                    maxLength={rules.maxLength(FieldKind.NewPassword)}
                    onValue={update}
                    autoComplete="new-password"
                    readOnly={view.busy}
                    revealed={revealed}
                    onRevealed={setRevealed}
                    hint={<PasswordRule met={typed.long} length={rules.minPasswordLength} />}
                    error={codeProblem ? null : message}
                />
                <PrimaryButton busy={view.busy} disabled={!typed.filled && !view.busy}>
                    {authStrings.auth.setNewPassword}
                </PrimaryButton>
            </StepForm>
        </>
    );
}

function SecondFactorStep({ screen, view }: StepProps) {
    const app = useApp();
    const rules = app.authRules;
    const method = view.secondFactorMethod?.name ?? "AuthenticatorApp";
    const recovery = method === "RecoveryCode";
    const code = useSecret();
    const [ready, setReady, edits] = useTyped(false);
    const passkeyButton = useRef<HTMLButtonElement>(null);
    const guard = useSubmitGuard(view, edits);
    const submitted = useFocusOnProblem(view.problem, () =>
        method === "Passkey" ? passkeyButton.current : code.ref.current,
    );
    const message = view.problem ? problemMessage(view.problem) : null;
    const phone = usePhoneLayout();
    const others = (
        <LinkGroup>
            {view.otherSecondFactorMethods.map((other: SecondFactorKind) => (
                <TextAction key={other.name} disabled={view.busy} onClick={() => screen.chooseSecondFactor(other)}>
                    {authStrings.auth.useMethod[other.name]}
                </TextAction>
            ))}
        </LinkGroup>
    );
    if (method === "Passkey") {
        return (
            <>
                <AuthText>{authStrings.auth.secondFactor.Passkey}</AuthText>
                <ProblemLine problem={view.problem} />
                <Button
                    ref={passkeyButton}
                    variant="primary"
                    size={phone ? "lg" : "md"}
                    block
                    icon="key"
                    busy={view.busy}
                    onClick={() => {
                        if (view.busy) return;
                        guard(() => {
                            submitted();
                            screen.verifySecondFactorWithPasskey();
                        });
                    }}
                >
                    {authStrings.auth.useMethod.Passkey}
                </Button>
                {others}
                <SupportNote />
            </>
        );
    }
    return (
        <>
            <AuthText>{authStrings.auth.secondFactor[method]}</AuthText>
            <StepForm
                onSubmit={() => {
                    const typed = code.take();
                    if (!rules.canVerifyCode(typed, recovery, view.busy)) return;
                    guard(() => {
                        submitted();
                        screen.verifySecondFactor(typed);
                        code.clear();
                        setReady(false);
                    });
                }}
            >
                {recovery ? (
                    <RecoveryField
                        secret={code}
                        label={authStrings.auth.recoveryCode}
                        maxLength={rules.maxLength(FieldKind.RecoveryCode)}
                        onValue={(text) => setReady(rules.canVerifyCode(text, true, false))}
                        readOnly={view.busy}
                        error={message}
                    />
                ) : (
                    <CodeField
                        secret={code}
                        maxLength={rules.maxLength(FieldKind.Code)}
                        sanitize={(text) => rules.sanitize(FieldKind.Code, text)}
                        onValue={(text) => setReady(rules.canVerifyCode(text, false, false))}
                        readOnly={view.busy}
                        error={message}
                    />
                )}
                <PrimaryButton busy={view.busy} disabled={!ready && !view.busy}>
                    {authStrings.auth.verify}
                </PrimaryButton>
            </StepForm>
            {others}
            <SupportNote />
        </>
    );
}
