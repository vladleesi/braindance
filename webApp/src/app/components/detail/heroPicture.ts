// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** The widest the picture is drawn: past it, the picture is centred, with hard sides and rounded bottom corners. */
export const PICTURE_MAX_WIDTH = 1920;

/** The widest the page's content is, as `--bd-page-width` says. A framed picture follows the content's left edge. */
const PAGE_WIDTH = 1360;

/** The width of the text block's column next to the cover, which a framed picture is as wide as. */
const TEXT_WIDTH = 720;

/** Where the picture's subject is assumed to sit, as a share of its width and height: IGDB gives no focal point. */
const SUBJECT_X = 0.5;
const SUBJECT_Y = 0.3;

/**
 * How a picture shows in the hero's band: across its width (full), as a frame above the text block that is as wide as
 * the block, or not at all. A frame is only for the wide layout.
 */
export type PictureMode = "full" | "frame" | "none";

/** What the band's computed custom properties say, in CSS pixels: the hero's side padding, cover and column gap. */
export interface HeroMeasures {
    padding: number;
    coverWidth: number;
    gap: number;
}

export interface PicturePlacement {
    mode: PictureMode;
    /** The picture's box in the band, in CSS pixels. A full picture's box spans the band's height. */
    boxLeft: number;
    boxTop: number;
    boxWidth: number;
    boxHeight: number;
    /** The image in its box, which clips it. */
    left: number;
    top: number;
    width: number;
    height: number;
    /** A full picture on a window wider than 1920 px is hard-sided, with rounded corners at its bottom. */
    capped: boolean;
}

/**
 * Whether a picture of [pictureWidth] × [pictureHeight] pixels can fill a box of [boxWidth] × [boxHeight]: at least a
 * third of it stays in view, and it is never enlarged more than 1.5 times.
 */
function fits(pictureWidth: number, pictureHeight: number, boxWidth: number, boxHeight: number): boolean {
    const picture = pictureWidth / pictureHeight;
    const box = boxWidth / boxHeight;
    const shown = picture < box ? picture / box : box / picture;
    return shown >= 1 / 3 && Math.max(boxWidth / pictureWidth, boxHeight / pictureHeight) <= 1.5;
}

const clamp = (low: number, value: number, high: number) => Math.min(Math.max(value, low), high);

/**
 * Places a picture of [pictureWidth] × [pictureHeight] pixels in a hero [width] wide whose band is [band] tall, as the
 * hero scaling guide does. The picture spans the band's width, up to 1920 px, when it fits that box. Otherwise a wide
 * layout shows it as a frame of the text block's width, [measures].padding from the band's top and the content's left
 * edge, when it fits that, and otherwise the hero shows no picture. The picture has no shade, fade or scrim on it.
 * Cropped, its subject sits a little right of centre across a full picture and near the top's third down the height,
 * and the image never leaves a gap in its box.
 */
export function placePicture({
    width,
    band,
    pictureWidth,
    pictureHeight,
    phone,
    measures,
}: {
    width: number;
    band: number;
    pictureWidth: number;
    pictureHeight: number;
    phone: boolean;
    measures: HeroMeasures;
}): PicturePlacement {
    const fullWidth = Math.min(width, PICTURE_MAX_WIDTH);
    const content = Math.min(width, PAGE_WIDTH);
    const frameWidth = Math.min(content - 2 * measures.padding, measures.coverWidth + measures.gap + TEXT_WIDTH);
    const frameHeight = band - measures.padding;
    const valid = pictureWidth > 0 && pictureHeight > 0 && band > 0 && width > 0;
    const mode: PictureMode = !valid
        ? "none"
        : fits(pictureWidth, pictureHeight, fullWidth, band)
          ? "full"
          : !phone && frameWidth > 0 && frameHeight > 0 && fits(pictureWidth, pictureHeight, frameWidth, frameHeight)
            ? "frame"
            : "none";
    const framed = mode === "frame";
    const boxWidth = framed ? frameWidth : fullWidth;
    const boxHeight = framed ? frameHeight : band;
    const boxLeft = framed ? (width - content) / 2 + measures.padding : (width - fullWidth) / 2;
    const boxTop = framed ? measures.padding : 0;
    let left = 0;
    let top = 0;
    let drawnWidth = boxWidth;
    let drawnHeight = boxHeight;
    if (valid) {
        const ratio = pictureWidth / pictureHeight;
        const targetX = framed || phone ? 0.5 : 0.6;
        const targetY = phone ? 0.35 : 0.3;
        if (ratio < boxWidth / boxHeight) {
            drawnHeight = boxWidth / ratio;
            top = clamp(boxHeight - drawnHeight, targetY * boxHeight - SUBJECT_Y * drawnHeight, 0);
        } else {
            drawnWidth = boxHeight * ratio;
            left = clamp(boxWidth - drawnWidth, targetX * boxWidth - SUBJECT_X * drawnWidth, 0);
        }
    }
    return {
        mode,
        boxLeft,
        boxTop,
        boxWidth,
        boxHeight,
        left,
        top,
        width: drawnWidth,
        height: drawnHeight,
        capped: mode === "full" && width > PICTURE_MAX_WIDTH,
    };
}
