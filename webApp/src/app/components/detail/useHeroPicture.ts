// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GamePage } from "braindance";
import { type CSSProperties, type SyntheticEvent, useLayoutEffect, useRef, useState } from "react";
import { usePhoneLayout } from "../browse/PageParts";
import { useImageFailures } from "../ui/FallbackImage";
import { imageSrc } from "../ui/images";
import { ownSize, PICTURE_MAX_WIDTH, type PicturePlacement, placePicture, plateRoom } from "./heroPicture";

/** Where the stylesheet stops the plate from growing, in em as its own query is. */
const GROWS_QUERY = "(width < 80em)";

/**
 * Where the picture goes in the hero's band, by the hero scaling guide: measured from the loaded file, the band's size
 * and whether the stylesheet lets the plate grow, and again when the window changes. That comes from the band's computed
 * custom property and not from a width in code, because the stylesheet switches it in em and a larger text size moves
 * the switch without moving the band. Until the picture loads there is no placement and the image stays hidden. A
 * retry's new image reports its own load.
 */
function usePicturePlacement(source: string, phone: boolean) {
    const band = useRef<HTMLDivElement>(null);
    const [natural, setNatural] = useState<{ source: string; width: number; height: number } | null>(null);
    const [size, setSize] = useState<{
        width: number;
        height: number;
        room: number;
        grows: boolean;
    } | null>(null);
    const hasArt = source !== "";
    useLayoutEffect(() => {
        const element = band.current;
        if (!element || !hasArt) return;
        const measure = () =>
            setSize((before) => {
                const next = {
                    width: element.clientWidth,
                    height: element.clientHeight,
                    room: plateRoom(window.innerHeight),
                    grows: getComputedStyle(element).getPropertyValue("--bd-game-grows").trim() === "1",
                };
                const same =
                    before?.width === next.width &&
                    before.height === next.height &&
                    before.room === next.room &&
                    before.grows === next.grows;
                return same ? before : next;
            });
        measure();
        // Every browser the app supports has it. The guard is for test runners without one.
        const observer = typeof ResizeObserver === "undefined" ? undefined : new ResizeObserver(measure);
        observer?.observe(element);
        const growing = window.matchMedia(GROWS_QUERY);
        growing.addEventListener("change", measure);
        // A taller window can give the picture more room without changing the band it has now.
        window.addEventListener("resize", measure);
        return () => {
            observer?.disconnect();
            growing.removeEventListener("change", measure);
            window.removeEventListener("resize", measure);
        };
    }, [hasArt]);
    const onLoad = (event: SyntheticEvent<HTMLImageElement>) => {
        const image = event.currentTarget;
        const drawnFor = Math.min(window.innerWidth, PICTURE_MAX_WIDTH);
        const { width, height } = image.srcset
            ? ownSize(image.naturalWidth, image.naturalHeight, drawnFor)
            : { width: image.naturalWidth, height: image.naturalHeight };
        setNatural({ source, width, height });
    };
    const loaded = natural?.source === source ? natural : null;
    const placement: PicturePlacement | null =
        loaded && size
            ? placePicture({
                  width: size.width,
                  band: size.height,
                  room: size.room,
                  pictureWidth: loaded.width,
                  pictureHeight: loaded.height,
                  phone,
                  grows: size.grows,
              })
            : null;
    return { band, placement, onLoad };
}

/**
 * A game's key art and its place in the hero. The page holds it and not the hero, because the side column beside the
 * hero starts under the same picture: [shown] and [style] go on the page's own element.
 */
export function useHeroPicture(backdrop: GamePage["backdrop"]) {
    const phone = usePhoneLayout();
    const tries = useImageFailures(backdrop ? imageSrc(backdrop) : "");
    const art = backdrop && !tries.failed ? backdrop : null;
    const { band, placement, onLoad } = usePicturePlacement(art ? imageSrc(art) : "", phone);
    return {
        art,
        band,
        placement,
        onLoad,
        attempt: tries.attempt,
        onError: tries.fail,
        // Until the picture has loaded the hero keeps its place, as most pictures fit. One that does not fit closes the
        // hero up as a failed one does.
        shown: art != null && placement?.mode !== "none",
        style: placement?.plateWidth
            ? ({ "--bd-game-plate": `${placement.plateWidth}px` } as CSSProperties)
            : undefined,
    };
}

export type HeroPicture = ReturnType<typeof useHeroPicture>;
