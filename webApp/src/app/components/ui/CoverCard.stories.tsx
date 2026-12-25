// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { ImageSize, type ImageSources } from "braindance";
import preview from "#storybook/preview";
import { CoverCard } from "./CoverCard";
import { Tag } from "./Tag";

/**
 * An IGDB cover, as Kotlin gives one: the 720p size with the addresses of IGDB's smaller sizes, from which the card
 * lists the compact sizes narrow screens use. ImageSources has a private constructor, so a plain object stands in.
 */
function igdbCover(id: string): ImageSources {
    const size = (name: string) => `https://images.igdb.com/igdb/image/upload/${name}/${id}.webp`;
    return {
        src: size("t_720p"),
        variants: [
            { size: ImageSize.CoverSmall2x, url: size("t_cover_small_2x") },
            { size: ImageSize.CoverBig, url: size("t_cover_big") },
            { size: ImageSize.CoverP720, url: size("t_720p") },
        ],
    } as ImageSources;
}

const meta = preview.meta({
    title: "UI/CoverCard",
    component: CoverCard,
    args: {
        to: "/games/1877",
        title: "Cyberpunk 2077: Collector's Edition",
        meta: "Dec 10, 2020",
        image: igdbCover("co2oqn"),
        sizes: "180px",
        lazy: false,
    },
    decorators: [
        (Story) => (
            <div className="sb-cards">
                <Story />
            </div>
        ),
    ],
});

/**
 * The image is the colour. On pointer devices the card lifts 3 px into the trail on hover and keyboard focus, and it
 * never wears the trail at rest or on touch. The image keeps its space before it loads.
 */
export const Cover = meta.story({});

/** A yellow tag hangs 6px over the left edge, and a kind tag sits 8px inside the right. */
export const WithTags = meta.story({
    args: {
        tags: (
            <>
                <Tag tone="yellow" rank className="bd-card__tag">
                    01
                </Tag>
                <Tag tone="ink" className="bd-card__tag bd-card__tag--end">
                    DLC
                </Tag>
            </>
        ),
    },
});

/** Two-line titles keep room for both lines, so cards in a row line up. */
export const TwoLineTitle = meta.story({
    args: { twoLineTitle: true },
});

/** Without an image the card shows the plate: the wide one for art, and one of three for covers. */
export const WithoutImage = meta.story({
    args: {
        image: null,
        title: "Summer Game Fest",
        meta: "Jun 5",
        aspect: "art",
        className: "bd-card--event",
    },
    decorators: [
        (Story) => (
            <div className="sb-cards sb-cards--art">
                <Story />
            </div>
        ),
    ],
});
