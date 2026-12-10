// SPDX-License-Identifier: MPL-2.0

import { ThemeKind } from "braindance";
import type { ReactNode } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { BackBar, usePhoneLayout } from "../components/browse/PageParts";
import { Wordmark } from "../components/shell/Logo";
import { ButtonLink } from "../components/ui/Button";
import { classes } from "../components/ui/classes";
import { Icon, type IconName } from "../components/ui/Icon";
import { Skeleton } from "../components/ui/Skeleton";
import { ExternalLink, ExternalTextLink } from "../components/ui/TextLink";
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

/** The guest's invitation to sign in, or the signed-in person's name and a way to Account. */
function AccountCard({ phone }: { phone: boolean }) {
    const app = useApp();
    const session = useObservable(app.session.state);
    const page = strings.profilePage;
    let name: ReactNode;
    let note: string;
    if (!session.signedIn) {
        name = strings.guest;
        note = phone ? page.guestDescriptionShort : strings.guestDescription;
    } else {
        name = session.name ?? (session.resolving ? <Skeleton width="60%" /> : strings.signedIn);
        note = page.signedInDescription;
    }
    return (
        <section id={sections.account} className="bd-account-card" aria-label={page.account}>
            <div className="bd-account-card__who">
                <span className="bd-account-card__avatar" aria-hidden="true">
                    <Icon name="user" size={phone ? 26 : 30} strokeWidth={1.6} />
                </span>
                <div className="bd-account-card__text">
                    <h2 className="bd-account-card__name">{name}</h2>
                    <p className="bd-account-card__note">{note}</p>
                </div>
            </div>
            <div className="bd-account-card__actions">
                {session.signedIn ? (
                    <ButtonLink to={app.routes.account()} variant="secondary" size={phone ? "lg" : "md"} block={phone}>
                        {page.openAccount}
                    </ButtonLink>
                ) : (
                    <ButtonLink to={app.routes.signIn()} variant="primary" size={phone ? "lg" : "md"} block={phone}>
                        {strings.signIn}
                    </ButtonLink>
                )}
            </div>
            <div className="bd-account-card__coming">
                <span className="bd-account-card__coming-label">{page.comingWithAccounts}</span>
                <ul className="bd-account-card__tags">
                    {[page.statistics, page.activity, page.reviews, page.settings].map((feature) => (
                        <li key={feature} className="bd-tag bd-tag--sm bd-tag--strong">
                            {feature}
                        </li>
                    ))}
                </ul>
            </div>
        </section>
    );
}

const themeOptions: ReadonlyArray<{ kind: () => ThemeKind; label: string; look: "light" | "system" | "dark" }> = [
    { kind: () => ThemeKind.Light, label: strings.themeLight, look: "light" },
    { kind: () => ThemeKind.System, label: strings.themeSystem, look: "system" },
    { kind: () => ThemeKind.Dark, label: strings.themeDark, look: "dark" },
];

/** The theme, as three previews that are radios: they move with the arrow keys and apply at once. */
function Appearance({ phone }: { phone: boolean }) {
    const app = useApp();
    const { mode } = useObservable(app.theme.state);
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
                    const kind = option.kind();
                    const checked = mode.name === kind.name;
                    return (
                        <label key={kind.name} className={classes("bd-theme-card", checked && "is-checked")}>
                            <input
                                className="bd-theme-card__input"
                                type="radio"
                                name="theme-profile"
                                value={kind.name}
                                checked={checked}
                                onChange={() => app.theme.choose(kind)}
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

/** Braindance itself: the wordmark and version, support, the legal pages, and the data credits. */
function About() {
    const { links, build } = useApp();
    const version =
        build.staging && build.sourceCommit
            ? strings.stagingVersion(build.version, build.sourceCommit)
            : strings.version(build.version);
    const rows: Array<{ href: string; label: string; detail?: string }> = [
        { href: links.supportMail, label: strings.contactSupport, detail: links.supportEmail },
        { href: links.releaseNotes, label: strings.releaseNotes },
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
        </section>
    );
}
