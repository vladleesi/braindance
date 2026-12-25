// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { MediaItem } from "braindance";
import { type SyntheticEvent, useState } from "react";
import { useImageFailures } from "../ui/FallbackImage";
import { FallbackPlate } from "../ui/FallbackPlate";
import { imageSrc, imageSrcSet, imageUrl } from "../ui/images";

/** The widest image YouTube sends in place of a poster it does not have. */
const YOUTUBE_PLACEHOLDER_WIDTH = 120;

/**
 * A gallery item's still for a large frame. A screenshot's sources let the browser pick the size the frame needs. A
 * video shows YouTube's 1280x720 poster, which only HD uploads have. For any other video YouTube answers with a small
 * placeholder, and the still falls back to the 480x360 poster, which every video has and the frame crops to 16:9.
 * A still that cannot be shown at all, after one more try, gives its place to the wide plate.
 * Give each item its own still with a `key`, so a fallback never carries over to the next one.
 */
export function MediaStill({
    item,
    sizes,
    alt,
    width,
    height,
    lazy = false,
}: {
    item: MediaItem;
    sizes: string;
    alt: string;
    width: number;
    height: number;
    lazy?: boolean;
}) {
    const [hdFailed, setHdFailed] = useState(false);
    const hd = item.hdPoster && !hdFailed ? imageUrl(item.hdPoster) : null;
    const previewSrcSet = imageSrcSet(item.preview);
    const preview = useImageFailures(imageSrc(item.preview));
    if (!hd && preview.failed) return <FallbackPlate shape="wide" seed={item.key} label={alt} />;
    const onLoad = (event: SyntheticEvent<HTMLImageElement>) => {
        if (hd && event.currentTarget.naturalWidth <= YOUTUBE_PLACEHOLDER_WIDTH) setHdFailed(true);
    };
    return (
        <img
            key={hd ? "hd" : preview.attempt}
            src={hd ?? imageSrc(item.preview)}
            srcSet={hd ? undefined : previewSrcSet}
            sizes={!hd && previewSrcSet ? sizes : undefined}
            alt={alt}
            width={width}
            height={height}
            loading={lazy ? "lazy" : undefined}
            decoding="async"
            onLoad={onLoad}
            onError={() => (hd ? setHdFailed(true) : preview.fail())}
        />
    );
}
