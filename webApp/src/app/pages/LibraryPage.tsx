// SPDX-License-Identifier: MPL-2.0

import { Panel } from "../components/browse/ComingSoon";
import { SoonButton } from "../components/browse/PageParts";
import { Icon, type IconName } from "../components/ui/Icon";
import type { PageProps } from "../router/pages";
import { strings } from "../strings";
import { PlannedPage } from "./PlannedParts";

/** The library's preview: the four lists every player will have, and custom lists to come. */
export default function LibraryPage(_: PageProps) {
    const library = strings.library;
    const statuses: Array<{ icon: IconName; label: string }> = [
        { icon: "play", label: library.playing },
        { icon: "check", label: library.completed },
        { icon: "library", label: library.backlog },
        { icon: "heart", label: library.wishlist },
    ];
    return (
        <PlannedPage
            title={strings.pages.Library}
            action={<SoonButton icon="plus" label={library.createList} note={library.createListComingSoon} />}
            phoneAction={
                <SoonButton
                    round
                    tone="bare"
                    icon="plus"
                    label={library.createList}
                    note={library.createListComingSoon}
                />
            }
        >
            <section className="bd-library-section" aria-labelledby="bd-your-games">
                <div className="bd-section-intro">
                    <h2 id="bd-your-games" className="bd-section-header__title">
                        {library.yourGames}
                    </h2>
                    <p className="bd-section-intro__text">{library.yourGamesDescription}</p>
                </div>
                <ul className="bd-status-tiles">
                    {statuses.map((status) => (
                        <li key={status.label} className="bd-status-tile">
                            <span className="bd-icon-tile" aria-hidden="true">
                                <Icon name={status.icon} size={22} strokeWidth={1.7} />
                            </span>
                            <span className="bd-status-tile__text">
                                <span className="bd-status-tile__name">{status.label}</span>
                                <span className="bd-status-tile__count">{library.noGamesYet}</span>
                            </span>
                        </li>
                    ))}
                </ul>
            </section>
            <section className="bd-library-section" aria-labelledby="bd-custom-lists">
                <div className="bd-section-intro">
                    <h2 id="bd-custom-lists" className="bd-section-header__title">
                        {library.customLists}
                    </h2>
                    <p className="bd-section-intro__text">{library.customListsDescription}</p>
                </div>
                <Panel
                    icon="library"
                    soon
                    headingLevel={3}
                    title={library.noListsYet}
                    description={library.noListsHint}
                />
            </section>
        </PlannedPage>
    );
}
