// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** The widest the picture is drawn: past it, the picture is centred and fades out at both ends. */
export const PICTURE_MAX_WIDTH = 1920;

/** The fade at a side picture's left edge, and at both ends of a full picture on a window wider than 1920 px. */
export const SIDE_FADE = 200;
export const END_FADE = 120;

/** Where the picture's subject is assumed to sit, as a share of its width and height: IGDB gives no focal point. */
const SUBJECT_X = 0.5;
const SUBJECT_Y = 0.3;

/** How a picture shows in the hero's band: across its width, as a 16:9 picture at its right, or not at all. */
export type PictureMode = "full" | "side" | "none";

export interface PicturePlacement {
    mode: PictureMode;
    /** The picture's box in the band: its left edge and width, in CSS pixels. */
    boxLeft: number;
    boxWidth: number;
    /** The image in its box, which clips it. */
    left: number;
    top: number;
    width: number;
    height: number;
    fadeLeft: boolean;
    fadeRight: boolean;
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
 * Places a picture of [pictureWidth] × [pictureHeight] pixels in a hero [width] wide whose band is [band] tall, as
 * the hero scaling guide does. The picture spans the band's width, up to 1920 px, when it fits that box. Otherwise a
 * wide layout shows it as a 16:9 picture against the right edge, fading in from the left, when it fits that, and
 * otherwise the hero shows no picture. Cropped, its subject sits a little right of centre across the width and near the
 * top's third down the height, and the image never leaves a gap in its box.
 */
export function placePicture(
    width: number,
    band: number,
    pictureWidth: number,
    pictureHeight: number,
    phone: boolean,
): PicturePlacement {
    const fullWidth = Math.min(width, PICTURE_MAX_WIDTH);
    const sideWidth = Math.round((band * 16) / 9);
    const valid = pictureWidth > 0 && pictureHeight > 0 && band > 0 && width > 0;
    const mode: PictureMode = !valid
        ? "none"
        : fits(pictureWidth, pictureHeight, fullWidth, band)
          ? "full"
          : !phone && fits(pictureWidth, pictureHeight, sideWidth, band)
            ? "side"
            : "none";
    const boxWidth = mode === "side" ? sideWidth : fullWidth;
    const boxLeft = mode === "side" ? (width + fullWidth) / 2 - sideWidth : (width - fullWidth) / 2;
    let left = 0;
    let top = 0;
    let drawnWidth = boxWidth;
    let drawnHeight = band;
    if (valid) {
        const ratio = pictureWidth / pictureHeight;
        const targetX = mode === "side" || phone ? 0.5 : 0.6;
        const targetY = phone ? 0.35 : 0.3;
        if (ratio < boxWidth / band) {
            drawnHeight = boxWidth / ratio;
            top = clamp(band - drawnHeight, targetY * band - SUBJECT_Y * drawnHeight, 0);
        } else {
            drawnWidth = band * ratio;
            left = clamp(boxWidth - drawnWidth, targetX * boxWidth - SUBJECT_X * drawnWidth, 0);
        }
    }
    return {
        mode,
        boxLeft,
        boxWidth,
        left,
        top,
        width: drawnWidth,
        height: drawnHeight,
        fadeLeft: mode === "side" || (mode === "full" && width > PICTURE_MAX_WIDTH),
        fadeRight: mode === "full" && width > PICTURE_MAX_WIDTH,
    };
}
