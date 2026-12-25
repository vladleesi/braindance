// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { Panel } from "../components/browse/ComingSoon";
import { SoonButton } from "../components/browse/PageParts";
import { useToast } from "../components/shell/Toast";
import { Chip } from "../components/ui/Chip";
import type { PageProps } from "../router/pages";
import { strings } from "../strings";
import { PlannedPage } from "./PlannedParts";

/** The news feed's preview: the sources to come, its categories, and where the stories will be. */
export default function NewsPage(_: PageProps) {
    const toast = useToast();
    const news = strings.news;
    return (
        <PlannedPage
            title={strings.pages.News}
            action={<SoonButton icon="rss" label={news.customizeSources} note={news.sourcesComingSoon} />}
            phoneAction={
                <SoonButton round tone="bare" icon="rss" label={news.customizeSources} note={news.sourcesComingSoon} />
            }
        >
            <div className="bd-chips">
                {[news.forYou, news.latest, news.saved].map((label, index) => (
                    <Chip
                        key={label}
                        selected={index === 0}
                        onClick={index === 0 ? undefined : () => toast(strings.library.comingSoon(label))}
                    >
                        {label}
                    </Chip>
                ))}
            </div>
            <Panel icon="news" soon title={news.feedTitle} description={news.feedDescription} />
        </PlannedPage>
    );
}
