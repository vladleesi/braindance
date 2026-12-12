// SPDX-License-Identifier: MPL-2.0

import { ListKind } from "braindance";
import { useApp } from "../../bridge/AppContext";
import { strings } from "../../strings";
import { ExternalTextLink, TextLink } from "../ui/TextLink";
import { Wordmark } from "./Logo";
import { navItems } from "./navigation";
import { ThemeSwitch } from "./Theme";

/** The desktop footer: what Braindance is, the theme, every page, the community, the legal pages, and the version. */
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
                        <ThemeSwitch name="theme-footer" />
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
                        <ExternalTextLink href={links.repository} className="bd-footer__link">
                            {strings.github}
                        </ExternalTextLink>
                    </nav>
                    <nav className="bd-footer__column" aria-label={strings.footerAbout}>
                        <h2 className="bd-footer__heading">{strings.footerAbout}</h2>
                        <ExternalTextLink href={links.releaseNotes} className="bd-footer__link">
                            {strings.releaseNotes}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.supportMail} className="bd-footer__link">
                            {strings.contactSupport}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.privacyPolicy} className="bd-footer__link">
                            {strings.privacyPolicy}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.terms} className="bd-footer__link">
                            {strings.termsOfUse}
                        </ExternalTextLink>
                        <ExternalTextLink href={links.licenses} className="bd-footer__link">
                            {strings.licenses}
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
                    <span className="bd-footer__version">
                        {version}
                        <span className="bd-footer__status">{strings.inDevelopment}</span>
                    </span>
                </div>
            </div>
        </footer>
    );
}
