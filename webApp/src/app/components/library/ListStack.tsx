// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImageSources } from "braindance";
import { FallbackImage } from "../ui/FallbackImage";
import { FallbackPlate } from "../ui/FallbackPlate";
import { Icon } from "../ui/Icon";
import { imageSrc } from "../ui/images";

/** Up to four covers stacked, as a list's card draws them, or a library icon for a list with none. */
export function ListStack({ covers }: { covers: readonly ImageSources[] }) {
    return (
        <span className={`bd-lib-stack bd-lib-stack--${covers.length}`} aria-hidden="true">
            {covers.length === 0 && (
                <span className="bd-lib-stack__empty">
                    <Icon name="library" size={20} strokeWidth={1.7} />
                </span>
            )}
            {covers.map((cover, index) => (
                <FallbackImage
                    key={cover.src}
                    className={`bd-lib-stack__cover bd-lib-stack__cover--${index + 1}`}
                    src={imageSrc(cover)}
                    fallback={
                        <FallbackPlate
                            seed={cover.src}
                            className={`bd-lib-stack__cover bd-lib-stack__cover--${index + 1}`}
                        />
                    }
                    alt=""
                    loading="lazy"
                    decoding="async"
                />
            ))}
        </span>
    );
}
