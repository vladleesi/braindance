// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type ImgHTMLAttributes, type ReactNode, type SyntheticEvent, useState } from "react";

/** How many times a picture that fails to load is asked for again before something else takes its place. */
export const IMAGE_RETRIES = 1;

/**
 * Counts the failures of the picture at [src]. A new picture starts again with its own tries. `failed` is true once
 * the picture has failed more often than it may be asked for again, and `attempt` keys the element, so that each try
 * is a new element, which asks for the picture again.
 */
export function useImageFailures(src: string) {
    const [failures, setFailures] = useState({ src, count: 0 });
    const count = failures.src === src ? failures.count : 0;
    return {
        failed: count > IMAGE_RETRIES,
        attempt: count,
        fail: () => setFailures({ src, count: count + 1 }),
    };
}

export interface FallbackImageProps extends Omit<ImgHTMLAttributes<HTMLImageElement>, "src"> {
    src: string;
    /** What shows in the picture's place once it cannot be shown, such as a {@link FallbackPlate} in its box. */
    fallback: ReactNode;
}

/**
 * A picture that is asked for once more when it fails to load, and after that gives its place to [fallback], so the
 * browser's broken-picture icon never shows. Every picture the app shows goes through this or `CoverPicture`, which
 * does the same for a cover's sources.
 */
export function FallbackImage({ src, fallback, onError, ...imageProps }: FallbackImageProps) {
    const tries = useImageFailures(src);
    if (tries.failed) return <>{fallback}</>;
    const failed = (event: SyntheticEvent<HTMLImageElement>) => {
        tries.fail();
        onError?.(event);
    };
    return <img key={tries.attempt} {...imageProps} alt={imageProps.alt} src={src} onError={failed} />;
}
