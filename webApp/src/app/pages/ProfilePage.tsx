// SPDX-License-Identifier: MPL-2.0

import { type ReactNode, useEffect, useRef } from "react";
import { useApp, usePreferences } from "../bridge/AppContext";
import { ThemeKind } from "../bridge/preferences";
import { useObservable } from "../bridge/useObservable";
import { BackBar, usePhoneLayout } from "../components/browse/PageParts";
import { initialOf } from "../components/shell/initialOf";
import { Wordmark } from "../components/shell/Logo";
import { Button, ButtonLink } from "../components/ui/Button";
import { classes } from "../components/ui/classes";
import { Icon, type IconName } from "../components/ui/Icon";
import { Skeleton } from "../components/ui/Skeleton";
import { Tag } from "../components/ui/Tag";
import { ExternalLink, ExternalTextLink } from "../components/ui/TextLink";
import { Link } from "../router/Link";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

const sections = {
    account: "profile-account",
    appearance: "profile-appearance",
    community: "profile-community",
    about: "profile-about",
} as const;

/** Profile: who is signed in, the theme, the community, and what Braindance is, with its links and version. */
export default function ProfilePage(_: PageProps) {
    const phone = usePhoneLayout();
    usePageTitle(strings.pages.Profile);
    const content = (
        <div className="bd-profile__content">
            <AccountCard phone={phone} />
            <Appearance phone={phone} />
            <Community />
            <About />
        </div>
    );
    if (phone) {
        return (
            <div className="bd-page bd-profile">
                <BackBar title={strings.pages.Profile} />
                {content}
            </div>
        );
    }
    return (
        <div className="bd-page bd-profile">
            <div className="bd-profile__aside">
                <PageHeading className="bd-title">{strings.pages.Profile}</PageHeading>
                <nav className="bd-profile__nav" aria-label={strings.profilePage.onThisPage}>
                    <a className="bd-row" href={`#${sections.account}`}>
                        {strings.profilePage.account}
                    </a>
                    <a className="bd-row" href={`#${sections.appearance}`}>
                        {strings.profilePage.appearance}
                    </a>
                    <a className="bd-row" href={`#${sections.community}`}>
                        {strings.profilePage.community}
                    </a>
                    <a className="bd-row" href={`#${sections.about}`}>
                        {strings.profilePage.about}
                    </a>
                </nav>
            </div>
            {content}
        </div>
    );
}

/**
 * The guest's invitation to sign in, or who is signed in with the way to Account and Sign out. The name is the
 * label Kotlin gives: a bar while it is read, and "Signed in" only when it cannot be.
 */
function AccountCard({ phone }: { phone: boolean }) {
    const app = useApp();
    const session = useObservable(app.session.state);
    const page = strings.profilePage;
    const signInLink = useRef<HTMLAnchorElement>(null);
    const focusSignIn = useRef(false);
    const card = useRef<HTMLElement>(null);
    // Sign out takes the button the focus was on, so the focus goes to what the card offers next.
    useEffect(() => {
        if (session.signedIn || !focusSignIn.current) return;
        focusSignIn.current = false;
        // Only when the focus was lost with the Sign out button, or is still in the card, never from elsewhere.
        const focused = document.activeElement;
        if (focused === document.body || card.current?.contains(focused ?? null)) signInLink.current?.focus();
    }, [session.signedIn]);
    let who: ReactNode;
    if (!session.signedIn) {
        who = (
            <div className="bd-account-card__text">
                <h2 className="bd-account-card__name">{strings.guest}</h2>
                <p className="bd-account-card__note">{phone ? page.guestDescriptionShort : strings.guestDescription}</p>
            </div>
        );
    } else if (session.label === null && !session.resolving) {
        who = (
            <div className="bd-account-card__text">
                <h2 className="bd-account-card__name">{strings.signedIn}</h2>
            </div>
        );
    } else {
        who = (
            <div className="bd-account-card__text">
                <p className="bd-account-card__eyebrow">{strings.signedInAs}</p>
                {session.label === null ? (
                    <h2 className="bd-account-card__name">
                        <Skeleton width="60%" />
                    </h2>
                ) : (
                    <h2 className="bd-account-card__name" title={session.label}>
                        {session.label}
                    </h2>
                )}
            </div>
        );
    }
    return (
        <section ref={card} id={sections.account} className="bd-account-card" aria-label={page.account}>
            <div className="bd-account-card__who">
                <span className="bd-account-card__avatar" aria-hidden="true">
                    {initialOf(session.label) ?? <Icon name="user" size={phone ? 26 : 30} strokeWidth={1.6} />}
                </span>
                {who}
            </div>
            <div className="bd-account-card__actions">
                {session.signedIn ? (
                    <>
                        <ButtonLink
                            to={app.routes.account()}
                            variant="primary"
                            icon="shield"
                            className="bd-account-card__account"
                        >
                            {strings.accountAndSecurity}
                        </ButtonLink>
                        <Button
                            variant="secondary"
                            className="bd-account-card__sign-out"
                            busy={session.signingOut}
                            onClick={() => {
                                focusSignIn.current = true;
                                app.session.signOut();
                            }}
                        >
                            {strings.signOut}
                        </Button>
                    </>
                ) : (
                    <ButtonLink
                        ref={signInLink}
                        to={app.routes.signIn()}
                        variant="primary"
                        size={phone ? "lg" : "md"}
                        block={phone}
                    >
                        {strings.signIn}
                    </ButtonLink>
                )}
            </div>
            <div className="bd-account-card__coming">
                <span className="bd-account-card__coming-label">
                    {session.signedIn ? page.comingSoon : page.comingWithAccounts}
                </span>
                <ul className="bd-account-card__tags">
                    {[page.statistics, page.activity, page.reviews, page.settings].map((feature) => (
                        <Tag key={feature} as="li" size="sm" strong>
                            {feature}
                        </Tag>
                    ))}
                </ul>
            </div>
        </section>
    );
}

const themeOptions: ReadonlyArray<{ kind: ThemeKind; label: string; look: "light" | "system" | "dark" }> = [
    { kind: ThemeKind.Light, label: strings.themeLight, look: "light" },
    { kind: ThemeKind.System, label: strings.themeSystem, look: "system" },
    { kind: ThemeKind.Dark, label: strings.themeDark, look: "dark" },
];

/** The theme, as three previews that are radios: they move with the arrow keys and apply at once. */
function Appearance({ phone }: { phone: boolean }) {
    const preferences = usePreferences();
    const { mode } = useObservable(preferences.theme.state);
    return (
        <section
            id={sections.appearance}
            className="bd-profile__section"
            aria-labelledby={`${sections.appearance}-title`}
        >
            <div className="bd-section-intro">
                <h2 id={`${sections.appearance}-title`} className="bd-section-header__title">
                    {strings.profilePage.appearance}
                </h2>
                <p className="bd-section-intro__text">
                    {phone ? strings.profilePage.appearanceDescriptionShort : strings.profilePage.appearanceDescription}
                </p>
            </div>
            <div className="bd-theme-cards" role="radiogroup" aria-labelledby={`${sections.appearance}-title`}>
                {themeOptions.map((option) => {
                    const kind = option.kind;
                    const checked = mode === kind;
                    return (
                        <label key={kind} className={classes("bd-theme-card", checked && "is-checked")}>
                            <input
                                className="bd-theme-card__input"
                                type="radio"
                                name="theme-profile"
                                value={kind}
                                checked={checked}
                                onChange={() => preferences.theme.choose(kind)}
                            />
                            <span
                                className={`bd-theme-card__preview bd-theme-card__preview--${option.look}`}
                                aria-hidden="true"
                            >
                                {option.look === "system" ? (
                                    <>
                                        <PreviewHalf look="light" />
                                        <PreviewHalf look="dark" />
                                    </>
                                ) : (
                                    <PreviewHalf look={option.look} />
                                )}
                            </span>
                            <span className="bd-theme-card__label">
                                <span className="bd-theme-card__dot" aria-hidden="true" />
                                {option.label}
                            </span>
                        </label>
                    );
                })}
            </div>
        </section>
    );
}

/** A miniature page in one theme: a side bar, a title line, a hero, and three tiles. */
function PreviewHalf({ look }: { look: "light" | "dark" }) {
    return (
        <span className={`bd-mini bd-mini--${look}`}>
            <span className="bd-mini__side" />
            <span className="bd-mini__main">
                <span className="bd-mini__line" />
                <span className="bd-mini__hero" />
                <span className="bd-mini__tiles">
                    <span />
                    <span />
                    <span />
                </span>
            </span>
        </span>
    );
}

interface CommunityLink {
    href: string;
    icon: IconName;
    name: string;
    detail: string;
}

/** Where the community is, each with its handle. */
function Community() {
    const { links } = useApp();
    const page = strings.profilePage;
    const items: CommunityLink[] = [
        { href: links.discord, icon: "chat", name: strings.discord, detail: page.discordDescription },
        { href: links.reddit, icon: "forum", name: strings.reddit, detail: page.redditHandle },
        { href: links.x, icon: "at", name: strings.x, detail: page.socialHandle },
        { href: links.bluesky, icon: "at", name: strings.bluesky, detail: page.blueskyHandle },
        { href: links.threads, icon: "at", name: strings.threads, detail: page.socialHandle },
        { href: links.repository, icon: "star", name: page.github, detail: page.githubDescription },
    ];
    return (
        <section
            id={sections.community}
            className="bd-profile__section"
            aria-labelledby={`${sections.community}-title`}
        >
            <h2 id={`${sections.community}-title`} className="bd-section-header__title">
                {page.community}
            </h2>
            <ul className="bd-community">
                {items.map((item) => (
                    <li key={item.name}>
                        <ExternalLink href={item.href} className="bd-community__link">
                            <span className="bd-icon-tile bd-icon-tile--small" aria-hidden="true">
                                <Icon name={item.icon} size={20} strokeWidth={1.7} />
                            </span>
                            <span className="bd-community__text">
                                <span className="bd-community__name">{item.name}</span>
                                <span className="bd-community__detail">{item.detail}</span>
                            </span>
                        </ExternalLink>
                    </li>
                ))}
            </ul>
        </section>
    );
}

/**
 * Braindance itself: the wordmark and version, its pages about Braindance, support, and the legal pages. The data
 * credits show here only on a phone, which has no footer: on a computer the footer under the page carries them.
 */
function About() {
    const { links, routes, build } = useApp();
    const phone = usePhoneLayout();
    const version =
        build.staging && build.sourceCommit
            ? strings.stagingVersion(build.version, build.sourceCommit)
            : strings.version(build.version);
    const pages: Array<{ to: string; label: string }> = [
        { to: routes.about(), label: strings.aboutBraindance },
        { to: routes.changelog(null), label: strings.whatsNew },
        { to: routes.roadmap(), label: strings.roadmap },
    ];
    const rows: Array<{ href: string; label: string; detail?: string }> = [
        { href: links.supportMail, label: strings.contactSupport, detail: links.supportEmail },
        { href: links.privacyPolicy, label: strings.privacyPolicy },
        { href: links.terms, label: strings.termsOfUse },
        { href: links.licenses, label: strings.licenses },
    ];
    return (
        <section id={sections.about} className="bd-profile__section" aria-labelledby={`${sections.about}-title`}>
            <h2 id={`${sections.about}-title`} className="bd-section-header__title">
                {strings.profilePage.about}
            </h2>
            <div className="bd-about">
                <div className="bd-about__brand">
                    <Wordmark alt={strings.appName} />
                    <span className="bd-about__version">
                        {version}
                        <span className="bd-footer__status">{strings.inDevelopment}</span>
                    </span>
                </div>
                <ul className="bd-about__rows">
                    {pages.map((page) => (
                        <li key={page.label}>
                            <Link to={page.to} className="bd-about__row">
                                <span className="bd-about__label">{page.label}</span>
                                <Icon className="bd-arrow" name="chevronRight" size={16} strokeWidth={2} />
                            </Link>
                        </li>
                    ))}
                    {rows.map((row) => (
                        <li key={row.label}>
                            <ExternalLink href={row.href} className="bd-about__row">
                                <span className="bd-about__label">{row.label}</span>
                                {row.detail && <span className="bd-about__detail">{row.detail}</span>}
                            </ExternalLink>
                        </li>
                    ))}
                </ul>
            </div>
            {phone && (
                <p className="bd-about__credits">
                    {strings.gameDataBy}{" "}
                    <ExternalTextLink href={links.igdb} arrow={false} className="bd-credit">
                        {strings.igdb}
                    </ExternalTextLink>{" "}
                    · {strings.giveawaysBy}{" "}
                    <ExternalTextLink href={links.gamerPower} arrow={false} className="bd-credit">
                        {strings.gamerPower}
                    </ExternalTextLink>
                </p>
            )}
        </section>
    );
}
