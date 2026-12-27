// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "./auth.css";
import type { AuthProblemView, FormProblemKey } from "braindance";
import { type ReactNode, useEffect, useRef } from "react";
import { useApp } from "../../bridge/AppContext";
import { PageHeading } from "../../router/PageHeading";
import { useLocation, useRouter } from "../../router/RouterContext";
import { strings } from "../../strings";
import { usePhoneLayout } from "../browse/PageParts";
import { IconButton } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { RunningHead } from "../ui/RunningHead";
import { ExternalLink } from "../ui/TextLink";
import { authStrings } from "./authStrings";

/**
 * The sign-in and Account column: the running head, Back and the step's h1, then the step. Desktop draws them at the
 * top of a centred column; phones draw Back and the h1 in a bar of their own (WebMAuth) with the running head under it.
 * The heading stays in place while the steps change under it, and takes focus when [step] changes.
 */
export function AuthLayout({
    title,
    step,
    onBack,
    children,
}: {
    title: string;
    step: string;
    onBack: () => void;
    children: ReactNode;
}) {
    const phone = usePhoneLayout();
    const back = (
        <IconButton icon="chevronLeft" label={strings.back} tone="filled" iconStrokeWidth={2} onClick={onBack} />
    );
    const heading = (
        <PageHeading className={phone ? "bd-auth-bar__title" : "bd-auth__title"} focusKey={step}>
            {title}
        </PageHeading>
    );
    const runningHead = <RunningHead kicker={authStrings.auth.kicker} />;
    // One tree for both layouts, so a step keeps what was typed when the window crosses the phone width. The running
    // head has a slot on each side of the bar: the slots never move, so the body keeps its place between them.
    return (
        <div className={classes("bd-auth", phone && "bd-auth--phone")}>
            <div className="bd-auth__column">
                {!phone && runningHead}
                <div className={phone ? "bd-auth-bar" : "bd-auth__head"}>
                    {back}
                    {heading}
                </div>
                {phone && <div className="bd-auth__phone-head">{runningHead}</div>}
                <div className="bd-auth__body">{children}</div>
            </div>
        </div>
    );
}

/**
 * Leaves sign-in or Account: back to the page before it in this tab, so it returns as it was, or Home in place of this
 * entry when the page was opened directly.
 */
export function useLeave(): () => void {
    const app = useApp();
    const router = useRouter();
    const { from } = useLocation();
    return () => {
        if (from !== null) window.history.back();
        else router.navigate(app.routes.home(), { replace: true });
    };
}

/** A step's body text, such as its introduction. */
export function AuthText({ children, strong = false }: { children: ReactNode; strong?: boolean }) {
    return <p className={classes("bd-auth__text", strong && "bd-auth__text--strong")}>{children}</p>;
}

/** The chosen address above the later steps, with Change to go back to the step that asks for it. */
export function EmailChip({ email, onChange, disabled }: { email: string; onChange: () => void; disabled: boolean }) {
    return (
        <div className="bd-auth-chip">
            <span className="bd-auth-chip__email">{email}</span>
            <button
                type="button"
                className="bd-auth-link bd-auth-link--muted bd-auth-chip__change"
                aria-label={authStrings.auth.changeEmail}
                disabled={disabled}
                onClick={onChange}
            >
                {authStrings.auth.change}
            </button>
        </div>
    );
}

/** A hairline with "or" in the middle. */
export function OrDivider() {
    return (
        <div className="bd-auth-or" aria-hidden="true">
            <span />
            {authStrings.auth.or}
            <span />
        </div>
    );
}

/** "By continuing, you agree to the Terms of use and Privacy policy." with both as links from Kotlin. */
export function LegalNote({ parts }: { parts: readonly [string, string, string] }) {
    const app = useApp();
    return (
        <p className="bd-auth__legal">
            {parts[0]}
            <ExternalLink href={app.links.terms} className="bd-auth__legal-link" arrow={false}>
                {authStrings.auth.termsOfUse}
            </ExternalLink>
            {parts[1]}
            <ExternalLink href={app.links.privacyPolicy} className="bd-auth__legal-link" arrow={false}>
                {authStrings.auth.privacyPolicy}
            </ExternalLink>
            {parts[2]}
        </p>
    );
}

/** The words for [problem]. A lockout says how long; other waits ask for a moment. */
export function problemMessage(problem: AuthProblemView): string {
    if (problem.code.name === "TooManyAttempts" && problem.locked) return authStrings.authErrors.Locked;
    return authStrings.authErrors[problem.code.name];
}

/**
 * A step's problem that belongs to no field, with the alert icon. It sits in a live region that is always there, so
 * a new problem is announced.
 */
export function ProblemLine({ problem }: { problem: AuthProblemView | null | undefined }) {
    return (
        <div className="bd-auth-problem" role="alert">
            {problem && (
                <>
                    <Icon className="bd-auth-problem__icon" name="alert" size={16} strokeWidth={2} />
                    <span>{problemMessage(problem)}</span>
                </>
            )}
        </div>
    );
}

/** A quiet confirmation, such as "Password saved", announced politely. */
export function NoticeLine({ children }: { children: ReactNode }) {
    return (
        <p className="bd-auth-notice" role="status">
            {children ? (
                <>
                    <Icon className="bd-auth-notice__icon" name="check" size={16} strokeWidth={2.2} />
                    <span>{children}</span>
                </>
            ) : null}
        </p>
    );
}

/** A row of quiet text actions under a step, such as "Send a new code" and "Use a different email". */
export function LinkGroup({ children }: { children: ReactNode }) {
    return <div className="bd-auth-links">{children}</div>;
}

/** A quiet text action. [danger] is for one that removes something. */
export function TextAction({
    children,
    onClick,
    disabled = false,
    danger = false,
}: {
    children: ReactNode;
    onClick: () => void;
    disabled?: boolean;
    danger?: boolean;
}) {
    return (
        <button
            type="button"
            className={classes("bd-auth-link", danger && "bd-auth-link--danger")}
            disabled={disabled}
            onClick={onClick}
        >
            {children}
        </button>
    );
}

/** "Lost access to all of these? Email support@…", for someone who cannot pass the second step. */
export function SupportNote() {
    const app = useApp();
    return (
        <p className="bd-auth__legal bd-auth__support">
            {authStrings.auth.supportLost}{" "}
            <a className="bd-auth__legal-link" href={app.links.supportMail}>
                {app.links.supportEmail}
            </a>
        </p>
    );
}

/**
 * Moves focus to [target] when a problem arrives after the person submitted, so they land on the field to fix. A
 * problem that is there when the step opens leaves focus on the heading.
 */
export function useFocusOnProblem(
    problem: AuthProblemView | FormProblemKey | null | undefined,
    target: () => HTMLElement | null | undefined,
): () => void {
    const submitted = useRef(false);
    const latestTarget = useRef(target);
    useEffect(() => {
        latestTarget.current = target;
    });
    useEffect(() => {
        if (!problem || !submitted.current) return;
        submitted.current = false;
        latestTarget.current()?.focus();
    }, [problem]);
    return () => {
        submitted.current = true;
    };
}

/**
 * Lets one submission through until the view answers or the input changes. Kotlin ignores a command while one runs,
 * and the button is off while the view is busy; this also covers the moment between a press and the view saying it is
 * busy. If Kotlin turned the command down without a change, the guard opens again after a moment, or at once when [run]
 * returns false.
 */
export function useSubmitGuard(view: unknown, input: unknown = null): (run: () => void) => void {
    const pending = useRef(false);
    const timer = useRef<number | undefined>(undefined);
    useEffect(() => {
        // A new view means Kotlin took the command or answered it; new input is a new submission.
        void view;
        void input;
        pending.current = false;
    }, [view, input]);
    useEffect(() => () => window.clearTimeout(timer.current), []);
    return (run) => {
        if (pending.current) return;
        pending.current = true;
        window.clearTimeout(timer.current);
        timer.current = window.setTimeout(() => {
            pending.current = false;
        }, GUARD_RELEASE_MS);
        // A command that turned the press down on the spot, such as a refused username, leaves nothing to wait for:
        // the next press must work at once, even when the view and the input did not change.
        const answer: unknown = run();
        if (answer === false) {
            pending.current = false;
            window.clearTimeout(timer.current);
        }
    };
}

const GUARD_RELEASE_MS = 1500;
