// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ReactNode } from "react";
import { useApp } from "../bridge/AppContext";
import { linksStrings as text } from "../components/about/aboutStrings";
import { usePhoneLayout } from "../components/browse/PageParts";
import "../components/browse/links.css";
import { ButtonLink } from "../components/ui/Button";
import { Icon } from "../components/ui/Icon";
import { RunningHead } from "../components/ui/RunningHead";
import { Tag } from "../components/ui/Tag";
import { ExternalLink } from "../components/ui/TextLink";
import { PageHeading } from "../router/PageHeading";
import type { PageProps } from "../router/pages";
import { usePageTitle } from "../router/title";

/**
 * Every place Braindance posts (WebLinks, WebMLinks): the page a printed or filmed QR code opens, so most people
 * arrive on a phone. A phone has no header or tab bar here, so its "Open Braindance" button is the way into the app.
 * From 600 px the header is on the page and leads there, so the button is not drawn. The addresses come from Kotlin.
 */
export default function LinksPage(_: PageProps) {
    const app = useApp();
    const { links, routes } = app;
    const phone = usePhoneLayout();
    usePageTitle(text.title);
    return (
        <div className="bd-page bd-links">
            <div className="bd-links__column">
                <RunningHead kicker={text.kicker} />
                <div className="bd-links__intro">
                    <PageHeading className="bd-title bd-links__title">{text.title}</PageHeading>
                    <p className="bd-links__lead">{text.lead}</p>
                </div>
                {phone && (
                    <ButtonLink
                        to={routes.home()}
                        variant="primary"
                        block
                        trailingIcon="arrowRight"
                        className="bd-links__open"
                    >
                        {text.openBraindance}
                    </ButtonLink>
                )}
                <ul className="bd-links__list">
                    <LinkRow
                        href={links.youtube}
                        name={text.youtube.name}
                        line={text.youtube.line}
                        tag={<Tag tone="yellow">{text.mainChannel}</Tag>}
                    />
                    <LinkRow
                        href={links.discord}
                        name={text.discord.name}
                        line={text.discord.line}
                        tag={<Tag tone="outline">{text.alphaOpen}</Tag>}
                    />
                    <LinkRow href={links.reddit} name={text.reddit.name} line={text.reddit.line} />
                    <LinkRow href={links.x} name={text.x.name} line={text.x.line} />
                    <LinkRow href={links.bluesky} name={text.bluesky.name} line={text.bluesky.line} />
                    <LinkRow href={links.threads} name={text.threads.name} line={text.threads.line} />
                    <LinkRow href={links.repository} name={text.github.name} line={text.github.line} />
                    <LinkRow href={links.supportMail} name={text.email.name} line={links.supportEmail} />
                </ul>
            </div>
        </div>
    );
}

/**
 * One place: its name, an optional tag, a line under them that wraps anywhere, and an arrow. A service opens in a new
 * tab with its own hidden words, and the email address opens the mail app in place.
 */
function LinkRow({ href, name, line, tag }: { href: string; name: string; line: string; tag?: ReactNode }) {
    return (
        <li>
            <ExternalLink href={href} className="bd-links__row" arrow={false}>
                <span className="bd-links__text">
                    <span className="bd-links__name-row">
                        <span className="bd-links__name">{name}</span> {tag}
                    </span>{" "}
                    <span className="bd-links__line">{line}</span>
                </span>
                <Icon className="bd-links__arrow" name="external" size={18} strokeWidth={2} />
            </ExternalLink>
        </li>
    );
}
