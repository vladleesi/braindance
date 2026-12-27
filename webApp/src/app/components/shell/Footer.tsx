// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { ListKind } from "braindance";
import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { CookieSettingsButton } from "../cookies/CookieSettingsLinks";
import { ExternalTextLink, TextLink } from "../ui/TextLink";
import { Wordmark } from "./Logo";
import { navItems } from "./navigation";

/**
 * The desktop footer (WebFooter): what Braindance is, every page, the community, the pages about Braindance,
 * then the credits, the legal pages, and the version, which opens the changelog, as "In development" opens the roadmap.
 */
export function Footer() {
    const app = useApp();
    const { routes, links, build } = app;
    const version =
        build.staging && build.sourceCommit
            ? strings.stagingVersion(build.version, build.sourceCommit)
            : strings.version(build.version);
    return (
        <footer className="bd-footer">
            <div className="bd-footer__inner">
                <div className="bd-footer__columns">
                    <div className="bd-footer__brand">
                        <Wordmark alt={strings.appName} />
                        <p className="bd-footer__tagline">{strings.footerTagline}</p>
                    </div>
                    <nav className="bd-footer__column" aria-label={strings.footerBrowse}>
                        <h2 className="bd-footer__heading">{strings.footerBrowse}</h2>
                        {navItems(routes).map((item) => (
                            <TextLink key={item.tab} to={item.path} className="bd-footer__link">
                                {item.label}
                            </TextLink>
                        ))}
                    </nav>
                    <nav className="bd-footer__column" aria-label={strings.footerMore}>
                        <h2 className="bd-footer__heading">{strings.footerMore}</h2>
                        <TextLink to={routes.list(ListKind.Popular)} className="bd-footer__link">
                            {strings.popularRightNow}
                        </TextLink>
                        <TextLink to={routes.list(ListKind.Anticipated)} className="bd-footer__link">
                            {strings.mostAnticipated}
                        </TextLink>
                        <TextLink to={routes.list(ListKind.AllTime)} className="bd-footer__link">
                            {strings.popularAllTime}
                        </TextLink>
                        <TextLink to={routes.list(ListKind.Giveaways)} className="bd-footer__link">
                            {strings.giveaways}
                        </TextLink>
                        <TextLink to={routes.events()} className="bd-footer__link">
                            {strings.gamingEvents}
                        </TextLink>
                    </nav>
                    <nav className="bd-footer__column" aria-label={strings.footerCommunity}>
                        <h2 className="bd-footer__heading">{strings.footerCommunity}</h2>
                        <ExternalTextLink href={links.youtube} className="bd-footer__link">
                            {strings.youtube}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.discord} className="bd-footer__link">
                            {strings.discord}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.reddit} className="bd-footer__link">
                            {strings.reddit}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.x} className="bd-footer__link">
                            {strings.x}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.bluesky} className="bd-footer__link">
                            {strings.bluesky}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.threads} className="bd-footer__link">
                            {strings.threads}
                        </ExternalTextLink>
                    </nav>
                    <nav className="bd-footer__column" aria-label={strings.footerBraindance}>
                        <h2 className="bd-footer__heading">{strings.footerBraindance}</h2>
                        <TextLink to={routes.about()} className="bd-footer__link">
                            {strings.about}
                        </TextLink>
                        <TextLink to={routes.changelog(null)} className="bd-footer__link">
                            {strings.changelog}
                        </TextLink>
                        <TextLink to={routes.roadmap()} className="bd-footer__link">
                            {strings.roadmap}
                        </TextLink>
                        <TextLink to={`${routes.about()}#faq`} className="bd-footer__link">
                            {strings.faq}
                        </TextLink>
                        <ExternalTextLink href={links.supportMail} className="bd-footer__link">
                            {strings.contactSupport}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.repository} className="bd-footer__link">
                            {strings.github}
                        </ExternalTextLink>
                    </nav>
                </div>
                <div className="bd-footer__bottom">
                    <span>
                        {strings.gameDataBy}{" "}
                        <ExternalTextLink href={links.igdb} arrow={false} className="bd-credit">
                            {strings.igdb}
                        </ExternalTextLink>{" "}
                        · {strings.giveawaysBy}{" "}
                        <ExternalTextLink href={links.gamerPower} arrow={false} className="bd-credit">
                            {strings.gamerPower}
                        </ExternalTextLink>
                    </span>
                    <nav className="bd-footer__legal" aria-label={strings.footerLegal}>
                        <ExternalTextLink href={links.privacyPolicy} arrow={false}>
                            {strings.privacyPolicy}
                        </ExternalTextLink>
                        <CookieSettingsButton />
                        <ExternalTextLink href={links.terms} arrow={false}>
                            {strings.termsOfUse}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.licenses} arrow={false}>
                            {strings.footerLicenses}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.thirdPartyNotices} arrow={false}>
                            {strings.thirdPartyNotices}
                        </ExternalTextLink>
                    </nav>
                    <span className="bd-footer__version">
                        <Link to={routes.changelog(null)} className="bd-credit">
                            {version}
                        </Link>
                        <Link to={routes.roadmap()} className="bd-footer__status">
                            {strings.inDevelopment}
                        </Link>
                    </span>
                </div>
            </div>
        </footer>
    );
}
