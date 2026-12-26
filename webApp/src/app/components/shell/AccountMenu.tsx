// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { SessionView } from "braindance";
import { type KeyboardEvent, useCallback, useEffect, useId, useRef, useState } from "react";
import { useApp, usePreferences } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { useRouter } from "../../router/RouterContext";
import { strings } from "../../strings";
import { ButtonLink } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { InitialAvatar } from "../ui/InitialAvatar";
import { NewTag, useNewRelease } from "../ui/NewTag";
import { Skeleton } from "../ui/Skeleton";
import { ExternalLink } from "../ui/TextLink";
import { useDismiss } from "../ui/useDismiss";
import { AvatarFace } from "./AvatarFace";
import { ThemeSwitch, themeChoice } from "./Theme";

/**
 * The account button and its menu (WebAccountMenu): one row for the signed-in player that opens their profile, then
 * Settings, the theme, release notes, support, and Sign out, or for a guest what signing in is for, Sign in, and the
 * rows that need no account. It is a disclosure, not a modal: Tab moves through it and out of it, which closes it, as
 * do Escape, a press outside, and opening a page. The arrow keys move between its rows, and the theme's three choices
 * are one stop. Escape returns focus to the button.
 */
export function AccountMenu({ current }: { current: boolean }) {
    const app = useApp();
    const router = useRouter();
    const session = useObservable(app.session.state);
    const ownProfile = useObservable(app.ownProfile.state);
    const isNew = useNewRelease();
    const [open, setOpen] = useState(false);
    const button = useRef<HTMLButtonElement>(null);
    const panel = useRef<HTMLDivElement>(null);
    const panelId = useId();
    const close = useCallback(() => setOpen(false), []);
    useDismiss(open, close, button, panel);

    // The profile row goes to the player's own page once Kotlin knows the username, so it reads it as the menu opens.
    useEffect(() => {
        if (open && session.signedIn) app.ownProfile.refresh();
    }, [open, session.signedIn, app]);

    // Opening a page, Back, and Forward close the menu.
    useEffect(() => router.subscribe(close), [router, close]);

    // The menu was drawn for the other kind of session, so it closes. Focus that was in it, or lost with a row that is
    // gone, goes back to the button.
    const wasSignedIn = useRef(session.signedIn);
    useEffect(() => {
        if (wasSignedIn.current === session.signedIn) return;
        wasSignedIn.current = session.signedIn;
        if (!open) return;
        const focused = document.activeElement;
        if (focused === document.body || (focused && panel.current?.contains(focused))) button.current?.focus();
        close();
    }, [session.signedIn, open, close]);

    const signOut = () => {
        if (session.signingOut) return;
        app.session.signOut();
        close();
        button.current?.focus();
    };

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
                onKeyDown={(event) => {
                    if (!open || !panel.current) return;
                    if (event.key !== "ArrowDown" && event.key !== "ArrowUp") return;
                    event.preventDefault();
                    const stops = menuStops(panel.current);
                    (event.key === "ArrowDown" ? stops[0] : stops[stops.length - 1])?.focus();
                }}
            >
                <AvatarFace />
            </button>
            {/* biome-ignore lint/a11y/noStaticElementInteractions: the arrow keys are the menu's keyboard shortcuts, and every stop inside it is a real control. */}
            <div
                ref={panel}
                id={panelId}
                className="bd-menu"
                hidden={!open}
                onKeyDown={(event) => moveBetweenStops(event, panel.current)}
            >
                {open && (
                    <>
                        {session.signedIn ? (
                            <ProfileRow session={session} to={ownProfile ?? app.routes.settingsPart("Profile")} />
                        ) : (
                            <>
                                <GuestIdentity />
                                <div className="bd-menu__action">
                                    <ButtonLink to={app.routes.signIn()} variant="primary" block>
                                        {strings.signIn}
                                    </ButtonLink>
                                </div>
                            </>
                        )}
                        <Divider />
                        <Link to={app.routes.settings()} className="bd-row">
                            <Icon name="filter" size={18} />
                            <span className="bd-row__label">{strings.settings}</span>
                        </Link>
                        <ThemeRow />
                        <Divider />
                        <Link to={app.routes.changelog(null)} className="bd-row">
                            <Icon name="sparkle" size={18} />
                            <span className="bd-row__label">{strings.whatsNew}</span>
                            {isNew && <NewTag />}
                        </Link>
                        <ExternalLink href={app.links.supportMail} className="bd-row bd-row--external" onClick={close}>
                            <Icon name="helpCircle" size={18} />
                            <span className="bd-row__label">{strings.contactSupport}</span>
                        </ExternalLink>
                        {session.signedIn && (
                            <>
                                <Divider />
                                <button
                                    type="button"
                                    className="bd-row"
                                    aria-disabled={session.signingOut || undefined}
                                    onClick={signOut}
                                >
                                    <Icon name="signOut" size={18} />
                                    <span className="bd-row__label">{strings.signOut}</span>
                                </button>
                            </>
                        )}
                    </>
                )}
            </div>
        </>
    );
}

function Divider() {
    return <span className="bd-menu__divider" aria-hidden="true" />;
}

/** What a guest sees where a signed-in player sees their row: what signing in is for. Not a control. */
function GuestIdentity() {
    return (
        <div className="bd-menu__identity">
            <InitialAvatar name={null} className="bd-menu__avatar" iconSize={20} />
            <div className="bd-menu__who">
                <span className="bd-menu__label">{strings.guest}</span>
                <span className="bd-menu__note">{strings.menuGuestNote}</span>
            </div>
        </div>
    );
}

/**
 * The signed-in player's row, the menu's first stop: their picture, name and address, and a chevron. It opens their
 * profile. It is one link in every state, so focus on it survives the name, the address and the username arriving.
 * While the name is read a bar stands in for it, and when it cannot be read the row says "Signed in", so no wording
 * that later becomes a name ever shows. The address line is left out when there is none, or when it is the name. The
 * accessible name says what the link does first, then who it is for: "Your profile, Yellow Comet, you@example.com".
 */
function ProfileRow({ session, to }: { session: SessionView; to: string }) {
    const { label, email, resolving } = session;
    const name = label ?? (resolving ? null : strings.signedIn);
    return (
        <Link
            to={to}
            className="bd-row bd-menu__identity"
            aria-label={[strings.yourProfile, name, email].filter(Boolean).join(", ")}
        >
            <InitialAvatar name={label} className="bd-menu__avatar" iconSize={20} />
            <span className="bd-menu__who">
                {name === null ? (
                    <Skeleton width="60%" />
                ) : (
                    <span className="bd-menu__label" title={label ?? undefined}>
                        {name}
                    </span>
                )}
                {email !== null && (
                    <span className="bd-menu__email" title={email}>
                        {email}
                    </span>
                )}
            </span>
            <Icon className="bd-arrow" name="chevronRight" size={16} strokeWidth={2} />
        </Link>
    );
}

/** The theme: the chosen one's icon and name, and the three choices as one group, one stop for the keyboard. */
function ThemeRow() {
    const preferences = usePreferences();
    const { mode } = useObservable(preferences.theme.state);
    const labelId = useId();
    const { icon, label } = themeChoice(mode);
    return (
        <div className="bd-menu__theme">
            <Icon name={icon} size={18} />
            <div className="bd-menu__theme-text">
                <span id={labelId} className="bd-menu__theme-label">
                    {strings.theme}
                </span>
                <span className="bd-menu__theme-value" aria-hidden="true">
                    {label}
                </span>
            </div>
            <ThemeSwitch name="theme-menu" compact labelledBy={labelId} />
        </div>
    );
}

/**
 * The menu's keyboard stops, in order: each link and button, and of the theme's radios only the chosen one, which is
 * how Tab treats the group.
 */
function menuStops(menu: HTMLElement): HTMLElement[] {
    return Array.from(menu.querySelectorAll<HTMLElement>("a[href], button, input[type=radio]")).filter(
        (element) => !(element instanceof HTMLInputElement) || element.checked,
    );
}

/**
 * Up and Down move to the previous and next stop and wrap around. Inside the theme group they move between rows too,
 * which is why the browser's own use of them there, choosing the next theme, is cancelled. Left and Right still
 * choose a theme.
 */
function moveBetweenStops(event: KeyboardEvent<HTMLElement>, menu: HTMLElement | null) {
    if (!menu || event.altKey || event.ctrlKey || event.metaKey) return;
    if (event.key !== "ArrowDown" && event.key !== "ArrowUp") return;
    event.preventDefault();
    const stops = menuStops(menu);
    if (stops.length === 0) return;
    const target = event.target as HTMLElement;
    const at = stops.findIndex(
        (stop) =>
            stop === target ||
            (stop instanceof HTMLInputElement && target instanceof HTMLInputElement && stop.name === target.name),
    );
    const step = event.key === "ArrowDown" ? 1 : -1;
    const next = at === -1 ? (step === 1 ? 0 : stops.length - 1) : (at + step + stops.length) % stops.length;
    stops[next]?.focus();
}
