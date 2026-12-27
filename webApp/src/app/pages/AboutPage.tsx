// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { ListKind } from "braindance";
import { type ReactNode, useEffect, useId, useRef, useState } from "react";
import { linkKind } from "../analytics/linkOpens";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { InfoPage, InfoSection, ReleaseStrip, SlantTag, Strap } from "../components/about/AboutParts";
import { type FaqId, faqQuestions, aboutStrings as text } from "../components/about/aboutStrings";
import { dayLabel } from "../components/about/changelog";
import { LatestReleaseCard, UpNextCard } from "../components/about/NextCards";
import { latestRelease, releases } from "../components/about/releases";
import { MediaStill } from "../components/media/MediaStill";
import { ButtonLink, ExternalButtonLink } from "../components/ui/Button";
import { Icon, type IconName } from "../components/ui/Icon";
import { LastScene } from "../components/ui/LastScene";
import { PosterHeading } from "../components/ui/PosterHeading";
import { ExternalLink } from "../components/ui/TextLink";
import { Link } from "../router/Link";
import type { PageProps } from "../router/pages";
import { usePageHolder } from "../router/RouterContext";
import { strings } from "../strings";

/**
 * What Braindance is (WebAbout, WebMAbout): the hero with the facts at a glance, what it does, who makes it, the
 * community, the FAQ at #faq, and the cards that lead to the changelog and the roadmap.
 */
export default function AboutPage(_: PageProps) {
    const { links } = useApp();
    return (
        <InfoPage
            tab="about"
            title={text.tabsLabel}
            sections
            posterHeading
            head={<Hero />}
            aside={
                <a href="#faq" className="bd-text-link bd-text-link--down">
                    {text.jumpToFaq}
                    <Icon name="chevronDown" size={16} strokeWidth={2} />
                </a>
            }
        >
            <WhatItDoes />
            <WhoMakesIt />
            <Community />
            <Faq supportMail={links.supportMail} supportEmail={links.supportEmail} />
            <KeepReading />
            <LastScene />
        </InfoPage>
    );
}

function Hero() {
    const { routes, links, build } = useApp();
    const first = releases.at(-1) ?? latestRelease;
    const since = text.releasesSince(releases.length, dayLabel(first.isoDate));
    return (
        <section className="bd-info-hero bd-about-hero" aria-label={text.tabsLabel}>
            <div className="bd-about-hero__main">
                <div className="bd-info-tags">
                    <SlantTag>{strings.inDevelopment}</SlantTag>
                    <SlantTag tone="outline">{strings.version(build.version)}</SlantTag>
                </div>
                <PosterHeading lines={text.heroTitleLines} className="bd-about-hero__title" />
                <p className="bd-about-hero__lead">{text.heroLead}</p>
                <div className="bd-about-hero__actions">
                    <ButtonLink to={routes.discover()} variant="primary">
                        {text.exploreGames}
                    </ButtonLink>
                    <ExternalButtonLink href={links.discord} variant="ink" trailingIcon="external">
                        {text.joinAndroidAlpha}
                    </ExternalButtonLink>
                </div>
                <span className="bd-about-hero__fine">{text.noAccountNeeded}</span>
            </div>
            <div className="bd-about-hero__glance">
                <Strap onInk>{text.atAGlance}</Strap>
                <dl className="bd-glance">
                    {text.glance.map((row) => (
                        <div key={row.label} className="bd-glance__row">
                            <dt>{row.label}</dt>
                            <dd>{row.value}</dd>
                        </div>
                    ))}
                </dl>
                <Link
                    to={routes.changelog(null)}
                    className="bd-about-hero__history"
                    aria-label={text.releasesSinceLink(releases.length, dayLabel(first.isoDate))}
                >
                    <ReleaseStrip releases={releases} shown={latestRelease} className="bd-release-strip--short" />
                    <span className="bd-about-hero__history-row" aria-hidden="true">
                        <span>{since}</span>
                        <span className="bd-about-hero__history-link">
                            {text.tabChangelog}
                            <Icon className="bd-about-hero__nudge" name="chevronRight" size={14} strokeWidth={2} />
                        </span>
                    </span>
                </Link>
            </div>
        </section>
    );
}

function WhatItDoes() {
    const { routes } = useApp();
    const features: Array<{ number: string; to: string; copy: { title: string; body: string; action: string } }> = [
        { number: "01", to: routes.discover(), copy: text.features.popular },
        { number: "02", to: routes.list(ListKind.Anticipated), copy: text.features.upcoming },
        { number: "03", to: routes.discover(), copy: text.features.similar },
        { number: "04", to: routes.list(ListKind.Giveaways), copy: text.features.giveaways },
    ];
    return (
        <InfoSection strap={text.whatItDoes} title={text.whatItDoesTitle}>
            <ul className="bd-info-grid bd-info-grid--four">
                {features.map(({ number, to, copy }) => (
                    <li key={number} className="bd-info-card bd-feature">
                        <span className="bd-info-numeral" aria-hidden="true">
                            {number}
                        </span>
                        <span className="bd-feature__text">
                            <h3 className="bd-info-card__title">{copy.title}</h3>
                            <p className="bd-info-card__body">{copy.body}</p>
                        </span>
                        <Link to={to} className="bd-text-link bd-text-link--right bd-feature__action">
                            {copy.action}
                            <Icon name="chevronRight" size={16} strokeWidth={2} />
                        </Link>
                    </li>
                ))}
            </ul>
        </InfoSection>
    );
}

function WhoMakesIt() {
    const { links } = useApp();
    const rows: Array<{ icon: IconName; label: string; detail: string; href: string }> = [
        { icon: "user", label: text.github, detail: text.developerName, href: links.developerGithub },
        { icon: "mail", label: text.email, detail: links.supportEmail, href: links.supportMail },
    ];
    return (
        <InfoSection strap={text.whoMakesIt} title={text.whoMakesItTitle}>
            <div className="bd-info-split">
                <div className="bd-info-card bd-developer">
                    <div className="bd-developer__who">
                        <span className="bd-developer__initial" aria-hidden="true">
                            {text.developerInitial}
                        </span>
                        <span className="bd-developer__name-block">
                            <span className="bd-info-heading">{text.developerName}</span>
                            <span className="bd-developer__role">{text.developerRole}</span>
                        </span>
                    </div>
                    <ul className="bd-developer__rows">
                        {rows.map((row) => (
                            <li key={row.label}>
                                <ExternalLink href={row.href} arrow={false} className="bd-developer__row">
                                    <Icon className="bd-developer__icon" name={row.icon} size={18} />
                                    <span className="bd-developer__row-label">{row.label}</span>
                                    <span className="bd-developer__row-detail">{row.detail}</span>
                                    <Icon className="bd-developer__nudge" name="external" size={14} strokeWidth={2} />
                                </ExternalLink>
                            </li>
                        ))}
                    </ul>
                </div>
                <div className="bd-developer-note">
                    <h3 className="bd-info-heading">{text.noteTitle}</h3>
                    {text.note.map((paragraph) => (
                        <p key={paragraph} className="bd-developer-note__paragraph">
                            {paragraph}
                        </p>
                    ))}
                    <span className="bd-developer-note__signature">{text.developerName}</span>
                </div>
            </div>
        </InfoSection>
    );
}

function Community() {
    const app = useApp();
    const { links } = app;
    const about = usePageHolder("about", () => app.openAbout());
    const video = useObservable(about.latestVideo);
    const channelCard = useRef<HTMLDivElement>(null);
    // The page never waits for the video: it is asked for once, when the card comes within a window's height of the
    // window, so a visit that stops higher up asks for nothing. Asking again does nothing, in Kotlin.
    useEffect(() => {
        const card = channelCard.current;
        if (!card) return;
        const watcher = new IntersectionObserver(
            (entries) => {
                if (!entries.some((entry) => entry.isIntersecting)) return;
                about.loadLatestVideo();
                watcher.disconnect();
            },
            { rootMargin: "100% 0px" },
        );
        watcher.observe(card);
        return () => watcher.disconnect();
    }, [about]);
    const elsewhere: Array<{ label: string; href: string }> = [
        { label: strings.x, href: links.x },
        { label: strings.bluesky, href: links.bluesky },
        { label: strings.threads, href: links.threads },
        { label: strings.github, href: links.repository },
    ];
    return (
        <InfoSection strap={text.community} title={text.communityTitle} lead={text.communityLead}>
            <div className="bd-community-block">
                <div ref={channelCard} className="bd-info-card bd-youtube">
                    <div className="bd-youtube__main">
                        <SlantTag>{text.mainChannel}</SlantTag>
                        <div className="bd-youtube__text">
                            <h3 className="bd-info-section__title">{text.youtubeTitle}</h3>
                            <p className="bd-info-card__body">{text.youtubeBody}</p>
                        </div>
                        <div className="bd-youtube__actions">
                            <ExternalButtonLink href={links.youtube} variant="inverse" trailingIcon="external">
                                {text.watchOnYoutube}
                            </ExternalButtonLink>
                            <span className="bd-developer__role">{text.handle}</span>
                        </div>
                    </div>
                    {video?.media.watchUrl && (
                        <div className="bd-youtube__latest">
                            <ExternalLink
                                href={video.media.watchUrl}
                                arrow={false}
                                className="bd-youtube__still"
                                {...linkKind("youtube")}
                            >
                                <MediaStill
                                    item={video.media}
                                    sizes="400px"
                                    alt={`${text.latestVideo}: ${video.title}`}
                                    width={400}
                                    height={225}
                                    lazy
                                />
                            </ExternalLink>
                            <div className="bd-youtube__caption" aria-hidden="true">
                                <b>{text.latestVideo}</b> · {video.title}
                            </div>
                        </div>
                    )}
                </div>
                <ul className="bd-info-grid bd-info-grid--three">
                    <CommunityCard
                        eyebrow={text.discordEyebrow}
                        title={text.discordTitle}
                        body={text.discordBody}
                        action={
                            <ExternalButtonLink href={links.discord} variant="outline" trailingIcon="external">
                                {text.joinDiscord}
                            </ExternalButtonLink>
                        }
                    />
                    <CommunityCard
                        eyebrow={text.redditEyebrow}
                        title={text.redditTitle}
                        body={text.redditBody}
                        action={
                            <ExternalButtonLink href={links.reddit} variant="outline" trailingIcon="external">
                                {text.visitReddit}
                            </ExternalButtonLink>
                        }
                    />
                    <CommunityCard
                        eyebrow={text.elsewhereEyebrow}
                        title={text.elsewhereTitle}
                        body={text.elsewhereBody}
                        action={
                            <span className="bd-community-card__links">
                                {elsewhere.map((item) => (
                                    <ExternalButtonLink
                                        key={item.label}
                                        href={item.href}
                                        variant="outline"
                                        trailingIcon="external"
                                        className="bd-community-card__pill"
                                    >
                                        {item.label}
                                    </ExternalButtonLink>
                                ))}
                            </span>
                        }
                    />
                </ul>
            </div>
        </InfoSection>
    );
}

function CommunityCard({
    eyebrow,
    title,
    body,
    action,
}: {
    eyebrow: string;
    title: string;
    body: string;
    action: ReactNode;
}) {
    return (
        <li className="bd-info-card bd-community-card">
            <span className="bd-feature__text">
                <span className="bd-info-eyebrow">{eyebrow}</span>
                <h3 className="bd-info-heading">{title}</h3>
                <p className="bd-info-card__body">{body}</p>
            </span>
            {action}
        </li>
    );
}

function Faq({ supportMail, supportEmail }: { supportMail: string; supportEmail: string }) {
    const [open, setOpen] = useState<ReadonlySet<FaqId>>(() => new Set<FaqId>(["what"]));
    const baseId = useId();
    const toggle = (id: FaqId) =>
        setOpen((current) => {
            const next = new Set(current);
            if (next.has(id)) next.delete(id);
            else next.add(id);
            return next;
        });
    return (
        <InfoSection id="faq" strap={text.faq} title={text.faqTitle}>
            <div className="bd-info-split">
                <div className="bd-faq__aside">
                    <p className="bd-faq__lead">{text.faqLead}</p>
                    <p className="bd-faq__else">
                        {text.somethingElse}{" "}
                        <ExternalLink href={supportMail} arrow={false} className="bd-faq__mail">
                            {supportEmail}
                        </ExternalLink>
                    </p>
                </div>
                <div className="bd-faq">
                    {faqQuestions.map(({ id, question }) => {
                        const expanded = open.has(id);
                        const answerId = `${baseId}-${id}`;
                        return (
                            <div key={id} className="bd-faq__item">
                                <h3 className="bd-faq__question">
                                    <button
                                        type="button"
                                        className="bd-faq__toggle"
                                        aria-expanded={expanded}
                                        aria-controls={answerId}
                                        onClick={() => toggle(id)}
                                    >
                                        <span className="bd-faq__question-text">{question}</span>
                                        <span className="bd-faq__mark" aria-hidden="true">
                                            <Icon name={expanded ? "minus" : "plus"} size={16} strokeWidth={2} />
                                        </span>
                                    </button>
                                </h3>
                                <div id={answerId} className="bd-faq__answer" hidden={!expanded}>
                                    <FaqAnswer id={id} />
                                </div>
                            </div>
                        );
                    })}
                </div>
            </div>
        </InfoSection>
    );
}

/** The answers, with their links from Kotlin's project links. */
function FaqAnswer({ id }: { id: FaqId }) {
    const { links, routes } = useApp();
    switch (id) {
        case "what":
            return (
                <p>
                    It’s an app for finding your next game. You can see what’s popular and what’s coming out, look up
                    games similar to ones you like, and keep an eye on free game giveaways.
                </p>
            );
        case "when":
            return (
                <p>
                    Braindance is still in development. Version 1.0 is planned for Q2 2027, but that’s a target, not a
                    fixed date, and work continues after it. The <Link to={routes.roadmap()}>roadmap</Link> shows what
                    comes before it. You can already use the web app, right here.
                </p>
            );
        case "account":
            return (
                <p>
                    No. You can browse games, giveaways and events without one. To keep a library of your games, sign
                    in, and it is there on every device you sign in on.
                </p>
            );
        case "phone":
            return (
                <p>
                    Yes. The web app works in an up-to-date Chrome, Edge, Firefox or Safari, on a phone or a computer.
                    Older browser versions can’t run it. The Android and iOS apps already work too. The Android alpha is
                    open to testers now, so join the <ExternalLink href={links.discord}>Discord</ExternalLink> to get
                    it. iOS testing comes after Android.
                </p>
            );
        case "data":
            return (
                <p>
                    Game data is powered by <ExternalLink href={links.igdb}>IGDB</ExternalLink>, and giveaways come from{" "}
                    <ExternalLink href={links.gamerPower}>GamerPower</ExternalLink>. Braindance isn’t affiliated with or
                    endorsed by IGDB, Twitch or GamerPower.
                </p>
            );
        case "source":
            return (
                <p>
                    Not anymore. You can read the code of the apps on{" "}
                    <ExternalLink href={links.repository}>GitHub</ExternalLink>, but all rights are reserved, so using
                    it needs permission. Older versions keep the licenses they were published with.
                </p>
            );
        case "help":
            return (
                <p>
                    Join the Braindance <ExternalLink href={links.discord}>Discord</ExternalLink> or{" "}
                    <ExternalLink href={links.reddit}>r/BraindanceGG</ExternalLink> on Reddit to try early versions,
                    share feedback and suggest features. You don’t need any technical knowledge. You can also report
                    bugs on <ExternalLink href={links.repository}>GitHub</ExternalLink>.
                </p>
            );
    }
}

function KeepReading() {
    return (
        <InfoSection strap={text.keepReading} title={text.keepReadingTitle}>
            <div className="bd-info-grid bd-info-grid--two">
                <LatestReleaseCard />
                <UpNextCard />
            </div>
        </InfoSection>
    );
}
