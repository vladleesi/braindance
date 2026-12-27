// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useApp } from "../../bridge/AppContext";
import { strings } from "../../strings";
import { ButtonLink } from "./Button";
import { Mascot } from "./Mascot";
import "./lastScene.css";

/**
 * The part that closes Home and About, as the design's section 3 and its board "The last scene" draw it: a panel with
 * the word PLAY behind a card that holds two lines, one button to Discover, and BD standing on the card's edge. It
 * takes nothing from its page: the words, the button and BD are the same wherever it stands. The word is decoration,
 * so screen readers skip it. It is the last block of a page, so on a computer the page's own bottom space separates
 * it from the footer, and on a phone it is the last block above the bottom bar. No other page has it.
 */
export function LastScene() {
    const { routes } = useApp();
    const words = strings.lastScene;
    return (
        <section className="bd-last-scene" aria-label={words.label}>
            <span className="bd-last-scene__word" aria-hidden="true">
                {words.word}
            </span>
            <div className="bd-last-scene__card">
                <Mascot pose="still" size={76} className="bd-last-scene__bd" />
                <p className="bd-last-scene__title">{words.title}</p>
                <p className="bd-last-scene__text">{words.text}</p>
                <ButtonLink to={routes.discover()} variant="inverse" trailingIcon="arrowRight">
                    {words.explore}
                </ButtonLink>
            </div>
        </section>
    );
}
