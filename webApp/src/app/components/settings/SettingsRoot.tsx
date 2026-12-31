// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ReactNode, type Ref, useEffect, useRef } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { CookieSettingsRow } from "../cookies/CookieSettingsLinks";
import { ThemeSwitch } from "../shell/Theme";
import { Button, ButtonLink } from "../ui/Button";
import { Icon, type IconName } from "../ui/Icon";
import { InitialAvatar } from "../ui/InitialAvatar";
import { NewTag, useNewRelease } from "../ui/NewTag";
import { RunningHead } from "../ui/RunningHead";
import { Skeleton } from "../ui/Skeleton";
import { ExternalLink } from "../ui/TextLink";
import { settingsStrings } from "./settingsStrings";

/**
 * Settings on a phone (WebMSettings, WebMSettingsGuest): the running head, who is signed in with the way to the
 * profile, the parts of Settings, the theme, the pages about Braindance, the community, Sign out, and the version.
 * Signed out it starts with the invitation to sign in and has only the theme of the parts. A phone has no footer, so
 * the pages the footer holds on a computer are here.
 */
export function SettingsRoot() {
    const app = useApp();
    const { signedIn, signingOut } = useObservable(app.session.state);
    const signIn = useRef<HTMLAnchorElement>(null);
    const focusSignIn = useRef(false);
    // Sign out takes the button the focus was on, so the focus goes to what the page offers next.
    useEffect(() => {
        if (signedIn || !focusSignIn.current) return;
        focusSignIn.current = false;
        const focused = document.activeElement;
        if (focused === document.body) signIn.current?.focus();
    }, [signedIn]);
    return (
        <div className="bd-settings__root">
            <RunningHead kicker={settingsStrings.kicker} />
            {signedIn ? <AccountCard /> : <GuestCard ref={signIn} />}
            {signedIn && (
                <ListSection title={settingsStrings.account}>
                    <div className="bd-settings__card bd-settings__list">
                        <PartRow
                            icon="user"
                            title={settingsStrings.publicProfile}
                            detail={settingsStrings.publicProfileDetail}
                            to={app.routes.settingsPart("Profile")}
                        />
                        <PartRow
                            icon="shield"
                            title={settingsStrings.security}
                            detail={settingsStrings.securityDetail}
                            to={app.routes.settingsPart("Security")}
                        />
                        <PartRow
                            icon="download"
                            title={strings.importGames}
                            detail={settingsStrings.importGamesDetail}
                            to={app.routes.libraryImport()}
                        />
                    </div>
                </ListSection>
            )}
            <ListSection title={settingsStrings.appearance}>
                <div className="bd-settings__segments">
                    <ThemeSwitch name="theme-settings" />
                </div>
            </ListSection>
            <About />
            <Community />
            {signedIn && (
                <Button
                    variant="secondary"
                    icon="signOut"
                    block
                    busy={signingOut}
                    className="bd-settings__sign-out"
                    onClick={() => {
                        focusSignIn.current = true;
                        app.session.signOut();
                    }}
                >
                    {strings.signOut}
                </Button>
            )}
            <Version />
        </div>
    );
}

/**
 * The signed-in account on a phone: the avatar, the name, and the way to the profile. The name is the label Kotlin
 * gives: a bar while it is read, and "Signed in" only when it cannot be.
 */
function AccountCard() {
    const { routes, session, ownProfile } = useApp();
    const { label, resolving } = useObservable(session.state);
    const profilePath = useObservable(ownProfile.state);
    // The card opens the player's own page once Kotlin knows their username.
    useEffect(() => ownProfile.refresh(), [ownProfile]);
    let name: ReactNode;
    if (label === null && !resolving) name = <span className="bd-settings__card-name">{strings.signedIn}</span>;
    else if (label === null) {
        name = (
            <span className="bd-settings__card-name">
                <Skeleton width="60%" />
            </span>
        );
    } else {
        name = (
            <span className="bd-settings__card-name" title={label}>
                {label}
            </span>
        );
    }
    return (
        <Link to={profilePath ?? routes.settingsPart("Profile")} className="bd-settings__account">
            <InitialAvatar name={label} className="bd-settings__avatar bd-settings__avatar--small" iconSize={22} />
            <span className="bd-settings__account-text">
                {name}
                <span className="bd-settings__account-note">{settingsStrings.viewYourProfile}</span>
            </span>
            <Icon className="bd-settings__chevron" name="chevronRight" size={18} strokeWidth={2} />
        </Link>
    );
}

/** The guest's invitation to sign in: on a computer it opens the page, on a phone it opens the list. */
export function GuestCard({ ref }: { ref?: Ref<HTMLAnchorElement> | undefined }) {
    const { routes } = useApp();
    return (
        <section className="bd-settings__guest" aria-label={strings.guest}>
            <div className="bd-settings__guest-who">
                <InitialAvatar name={null} className="bd-settings__avatar" iconSize={28} />
                <div className="bd-settings__guest-text">
                    <h2 className="bd-settings__card-name">{strings.guest}</h2>
                    <p className="bd-settings__account-note">{settingsStrings.guestDescription}</p>
                </div>
            </div>
            <ButtonLink
                {...(ref ? { ref } : {})}
                to={routes.signIn()}
                variant="primary"
                className="bd-settings__guest-action"
            >
                {strings.signIn}
            </ButtonLink>
        </section>
    );
}

/** A titled card of rows, with the title outside it as a quiet label. */
function ListSection({ title, children }: { title: string; children: ReactNode }) {
    return (
        <section className="bd-settings__list-section" aria-label={title}>
            <h2 className="bd-settings__label">{title}</h2>
            {children}
        </section>
    );
}

function PartRow({ icon, title, detail, to }: { icon: IconName; title: string; detail: string; to: string }) {
    return (
        <Link to={to} className="bd-settings__part">
            <span className="bd-settings__tile" aria-hidden="true">
                <Icon name={icon} size={20} strokeWidth={1.7} />
            </span>
            <span className="bd-settings__part-text">
                <span className="bd-settings__part-title">{title}</span>
                <span className="bd-settings__row-detail">{detail}</span>
            </span>
            <Icon className="bd-settings__chevron" name="chevronRight" size={18} strokeWidth={2} />
        </Link>
    );
}

/** The pages about Braindance, then support and the legal pages, which open outside the app. */
function About() {
    const { links, routes } = useApp();
    const isNew = useNewRelease();
    return (
        <ListSection title={strings.about}>
            <div className="bd-settings__card bd-settings__list">
                <Link to={routes.about()} className="bd-settings__link">
                    <span className="bd-settings__link-label">{strings.aboutBraindance}</span>
                    <Icon className="bd-settings__chevron" name="chevronRight" size={18} strokeWidth={2} />
                </Link>
                <Link to={routes.changelog(null)} className="bd-settings__link">
                    <span className="bd-settings__link-label">{strings.whatsNew}</span>
                    <WhatsNewVersion />
                    {isNew && <NewTag />}
                    <Icon className="bd-settings__chevron" name="chevronRight" size={18} strokeWidth={2} />
                </Link>
                <Link to={routes.roadmap()} className="bd-settings__link">
                    <span className="bd-settings__link-label">{strings.roadmap}</span>
                    <Icon className="bd-settings__chevron" name="chevronRight" size={18} strokeWidth={2} />
                </Link>
                <ExternalRow href={links.supportMail} label={strings.contactSupport} />
                <ExternalRow href={links.privacyPolicy} label={strings.privacyPolicy} />
                <CookieSettingsRow />
                <ExternalRow href={links.terms} label={strings.termsOfUse} />
                <ExternalRow href={links.licenses} label={strings.licenses} />
            </div>
        </ListSection>
    );
}

function ExternalRow({ href, label }: { href: string; label: string }) {
    return (
        <ExternalLink href={href} className="bd-settings__link" arrow={false}>
            <span className="bd-settings__link-label">{label}</span>
            <Icon className="bd-settings__external" name="external" size={15} strokeWidth={2} />
        </ExternalLink>
    );
}

/** The version this build is, beside What's new. */
function WhatsNewVersion() {
    const { build } = useApp();
    return <span className="bd-settings__link-detail">{build.version}</span>;
}

/** YouTube as a wide row, and the other places as pills. */
function Community() {
    const { links } = useApp();
    const others = [
        { href: links.discord, name: strings.discord },
        { href: links.reddit, name: strings.reddit },
        { href: links.x, name: strings.x },
        { href: links.bluesky, name: strings.bluesky },
        { href: links.threads, name: strings.threads },
        { href: links.repository, name: strings.github },
    ];
    return (
        <ListSection title={strings.footerCommunity}>
            <ExternalLink href={links.youtube} className="bd-settings__youtube" arrow={false}>
                <span className="bd-settings__youtube-name">{strings.youtube}</span>
                <span className="bd-settings__link-detail">{settingsStrings.youtubeDetail}</span>
                <Icon className="bd-settings__external" name="external" size={15} strokeWidth={2} />
            </ExternalLink>
            <ul className="bd-settings__pills">
                {others.map((other) => (
                    <li key={other.name}>
                        <ExternalLink href={other.href} className="bd-settings__pill">
                            {other.name}
                        </ExternalLink>
                    </li>
                ))}
            </ul>
        </ListSection>
    );
}

/** The build's version and its status, as the footer shows them on a computer. */
function Version() {
    const { build } = useApp();
    const version =
        build.staging && build.sourceCommit
            ? strings.stagingVersion(build.version, build.sourceCommit)
            : strings.version(build.version);
    return (
        <p className="bd-settings__version">
            {version} · {strings.inDevelopment}
        </p>
    );
}
