// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useApp } from "../../bridge/AppContext";
import { strings } from "../../strings";
import { ExternalButtonLink, IconButton } from "../ui/Button";
import { Mascot } from "../ui/Mascot";
import { Tag } from "../ui/Tag";
import { TextLink } from "../ui/TextLink";
import { developmentNoteStrings as words } from "./developmentNoteStrings";
import "./developmentNote.css";

/**
 * The note under Home's banner: the app is still being built, and the Android alpha is open. BD stands in it, still.
 * On a phone the two messages stack and use the shorter words. [onHide] closes it, and the page decides what that
 * keeps.
 */
export function DevelopmentNote({ phone, onHide }: { phone: boolean; onHide: () => void }) {
    const app = useApp();
    return (
        <aside className="bd-dev-note" aria-label={words.label}>
            <Mascot pose="still" size={112} className="bd-dev-note__mascot" />
            <div className="bd-dev-note__status">
                <Tag tone="yellow" className="bd-dev-note__tag">
                    {words.tag}
                </Tag>
                <h2 className="bd-dev-note__title">{words.title}</h2>
                <p className="bd-dev-note__text">{phone ? words.textShort : words.text}</p>
                <div className="bd-dev-note__links">
                    <TextLink to={app.routes.roadmap()} chevron>
                        {words.roadmap}
                    </TextLink>
                    <TextLink to={app.routes.changelog(null)} chevron>
                        {strings.whatsNew}
                    </TextLink>
                </div>
            </div>
            <div className="bd-dev-note__alpha">
                <span className="bd-dev-note__strap">{words.alphaStrap}</span>
                <h3 className="bd-dev-note__subtitle">{words.alphaTitle}</h3>
                <p className="bd-dev-note__text">{phone ? words.alphaTextShort : words.alphaText}</p>
                <ExternalButtonLink
                    href={app.links.discord}
                    variant="outline"
                    trailingIcon="external"
                    className="bd-dev-note__join"
                >
                    {words.join}
                </ExternalButtonLink>
            </div>
            <IconButton
                icon="close"
                label={words.hide}
                title={words.hide}
                tone="bare"
                iconSize={18}
                onClick={onHide}
                className="bd-dev-note__close"
            />
        </aside>
    );
}
