// SPDX-License-Identifier: MPL-2.0

import { type ReactNode, useEffect, useId, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { useRouter } from "../../router/RouterContext";
import { strings } from "../../strings";
import { ButtonLink } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { Skeleton } from "../ui/Skeleton";
import { ExternalLink } from "../ui/TextLink";
import { ThemeSwitch } from "./Theme";

/**
 * The account button and its menu: who is signed in with a way to sign in or open Account, Profile and settings, the
 * theme, release notes, and support. It is a disclosure, not a modal: Tab moves through it and out of it, which closes
 * it, as do Escape, a press outside, and opening a page. Escape returns focus to the button.
 */
export function AccountMenu({ current }: { current: boolean }) {
    const app = useApp();
    const router = useRouter();
    const [open, setOpen] = useState(false);
    const button = useRef<HTMLButtonElement>(null);
    const panel = useRef<HTMLDivElement>(null);
    const panelId = useId();
    const themeLabel = useId();

    // Opening a page, Back, and Forward close the menu.
    useEffect(() => router.subscribe(() => setOpen(false)), [router]);

    useEffect(() => {
        if (!open) return;
        const inside = (target: EventTarget | null) =>
            target instanceof Node && (panel.current?.contains(target) || button.current?.contains(target));
        const onKey = (event: KeyboardEvent) => {
            if (event.key !== "Escape") return;
            event.preventDefault();
            setOpen(false);
            button.current?.focus();
        };
        const onPointer = (event: PointerEvent) => {
            if (!inside(event.target)) setOpen(false);
        };
        const onFocus = (event: FocusEvent) => {
            if (!inside(event.target)) setOpen(false);
        };
        document.addEventListener("keydown", onKey);
        document.addEventListener("pointerdown", onPointer);
        document.addEventListener("focusin", onFocus);
        return () => {
            document.removeEventListener("keydown", onKey);
            document.removeEventListener("pointerdown", onPointer);
            document.removeEventListener("focusin", onFocus);
        };
    }, [open]);

    return (
        <>
            <button
                ref={button}
                type="button"
                className={classes("bd-avatar", (current || open) && "is-current")}
                aria-label={strings.account}
                aria-expanded={open}
                aria-controls={panelId}
                onClick={() => setOpen((shown) => !shown)}
            >
                <Icon name="user" size={20} />
            </button>
            <div ref={panel} id={panelId} className="bd-menu" hidden={!open}>
                {open && (
                    <>
                        <SessionSummary />
                        <span className="bd-menu__divider" aria-hidden="true" />
                        <Link to={app.routes.profile()} className="bd-row">
                            <Icon name="user" size={18} />
                            <span className="bd-row__label">{strings.profileAndSettings}</span>
                        </Link>
                        <div className="bd-menu__theme">
                            <span id={themeLabel} className="bd-row__label">
                                {strings.theme}
                            </span>
                            <ThemeSwitch name="theme-menu" compact labelledBy={themeLabel} />
                        </div>
                        <span className="bd-menu__divider bd-menu__divider--spaced" aria-hidden="true" />
                        <ExternalLink href={app.links.releaseNotes} className="bd-row bd-row--external">
                            <span className="bd-row__label">{strings.releaseNotes}</span>
                        </ExternalLink>
                        <ExternalLink href={app.links.supportMail} className="bd-row bd-row--external">
                            <span className="bd-row__label">{strings.contactSupport}</span>
                        </ExternalLink>
                    </>
                )}
            </div>
        </>
    );
}

/**
 * The menu's account block. A guest sees what signing in is for and Sign in. Someone signed in sees their name, a bar
 * while the name is read, or "Signed in" only when it cannot be read, and a link to Account.
 */
function SessionSummary() {
    const app = useApp();
    const session = useObservable(app.session.state);
    let who: ReactNode;
    if (!session.signedIn) {
        who = (
            <>
                <span className="bd-menu__name">{strings.guest}</span>
                <span className="bd-menu__note">{strings.guestDescription}</span>
            </>
        );
    } else if (session.name) {
        who = <span className="bd-menu__name">{session.name}</span>;
    } else if (session.resolving) {
        who = <Skeleton width="60%" />;
    } else {
        who = <span className="bd-menu__name">{strings.signedIn}</span>;
    }
    return (
        <div className="bd-menu__account">
            <div className="bd-menu__who">{who}</div>
            {session.signedIn ? (
                <ButtonLink to={app.routes.account()} variant="secondary" block>
                    {strings.account}
                </ButtonLink>
            ) : (
                <ButtonLink to={app.routes.signIn()} variant="secondary" block>
                    {strings.signIn}
                </ButtonLink>
            )}
        </div>
    );
}
