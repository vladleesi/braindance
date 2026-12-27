// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** A window wider than this has a plate that grows with it. An empty hero stops growing here. */
const LARGE_WIDTH = 1920;

/** The plate's height as a share of its width in a wider window: it keeps the 1920 × 520 shape. */
const LARGE_SHAPE = 520 / LARGE_WIDTH;

/** The most a picture is enlarged. One that would need more on this screen shows nowhere. */
const MAX_ENLARGED = 2;

/** How many times its own width a picture lets the plate grow to in a wider window. */
const MAX_GROWN = 1.5;

/** Browsers report a picture's size in whole pixels, so one drawn at exactly the limit can measure a little over it. */
const ROUNDING = 0.005;

/** The widest a picture's own file is: IGDB's 1080p, whose double holds the same picture. */
const FILE_WIDTH = 1920;

/** The widest a picture is drawn, which its `sizes` name. */
export const PICTURE_MAX_WIDTH = FILE_WIDTH * MAX_GROWN;

/** The shape most screenshots have. */
const WIDE_SHAPE = 16 / 9;

/** Where the picture's subject is assumed to sit, as a share of its width and height: IGDB gives no focal point. */
const SUBJECT_X = 0.5;
const SUBJECT_Y = 0.3;

/** How much lower the subject of a squarer screenshot is, for each 1.0 its shape is narrower than 16:9. */
const SUBJECT_DROP = 0.45;

/** How a picture shows in the hero's band: across it (full), or not at all. */
export type PictureMode = "full" | "none";

/** The tallest a plate may be in a window [windowHeight] tall, so the title and the buttons stay on its first screen. */
export function plateRoom(windowHeight: number): number {
    return Math.max(200, windowHeight - 349);
}

/**
 * A loaded file's width and height as its 1080p size has them. With a `srcset` the browser reports them for the place
 * that `sizes` names, [drawnFor] pixels wide, and not the file's own.
 */
export function ownSize(reportedWidth: number, reportedHeight: number, drawnFor: number) {
    const scale = FILE_WIDTH / drawnFor;
    return { width: reportedWidth * scale, height: reportedHeight * scale };
}

export interface PicturePlacement {
    mode: PictureMode;
    /** The width a grown band takes its height from. Null leaves the band as the stylesheet has it. */
    plateWidth: number | null;
    /** The picture's box, in CSS pixels, which spans the band's height. */
    boxLeft: number;
    boxWidth: number;
    boxHeight: number;
    /** The image in its box, which clips it. */
    left: number;
    top: number;
    width: number;
    height: number;
    /** A picture narrower than its window is hard-sided, with rounded corners at its bottom. */
    capped: boolean;
}

/** Whether a picture is enlarged no more than [MAX_ENLARGED] times to fill a box. How much is cropped does not matter. */
function fits(pictureWidth: number, pictureHeight: number, boxWidth: number, boxHeight: number): boolean {
    return Math.max(boxWidth / pictureWidth, boxHeight / pictureHeight) <= MAX_ENLARGED + ROUNDING;
}

/**
 * The widest a picture lets the plate grow: 1.5 times its own width. An old game's screenshot is 4:3 or squarer, so one
 * that is wider than tall but not as wide as 16:9 grows as a 16:9 one of its height does, up to [MAX_ENLARGED] times its
 * own width.
 */
function widestPlate(pictureWidth: number, pictureHeight: number): number {
    const own = MAX_GROWN * pictureWidth;
    if (pictureWidth <= pictureHeight) return own;
    return Math.max(own, Math.min(MAX_GROWN * pictureHeight * WIDE_SHAPE, MAX_ENLARGED * pictureWidth));
}

/**
 * How far under a 16:9 picture's subject a squarer one's is, as a share of the height. Old games' characters stand in
 * the lower half: it is half the height of a 4:3 screenshot, and 0.59 of a SNES game's 8:7. Compared on 20 old games.
 */
function subjectDrop(pictureWidth: number, pictureHeight: number): number {
    const shape = pictureWidth / pictureHeight;
    return shape > 1 && shape < WIDE_SHAPE ? SUBJECT_DROP * (WIDE_SHAPE - shape) : 0;
}

const clamp = (low: number, value: number, high: number) => Math.min(Math.max(value, low), high);

/**
 * Places a picture of [pictureWidth] × [pictureHeight] pixels in a hero [width] wide whose band is [band] tall, as the
 * hero scaling guide does. The picture fills the band from edge to edge, or the hero shows none when that would enlarge
 * it too much. The picture has no shade, fade or scrim on it.
 *
 * In a window wider than 1920 px a plate that [grows] keeps its 1920 × 520 shape, up to [room] tall, and is as wide as
 * the window or as [widestPlate] allows, whichever is less, but never under 1920 px. An empty hero keeps the band of a
 * 1920 px window. The band's height follows from the answer there, so [band] is not read. A larger text size gives a
 * wide window a smaller layout, whose plate does not grow.
 *
 * Cropped, its subject sits a little right of centre across the picture and near the top's third down the height, or
 * lower in a squarer screenshot, and the image never leaves a gap in its box.
 */
export function placePicture({
    width,
    band,
    room,
    pictureWidth,
    pictureHeight,
    phone,
    grows,
}: {
    width: number;
    band: number;
    room: number;
    pictureWidth: number;
    pictureHeight: number;
    phone: boolean;
    grows: boolean;
}): PicturePlacement {
    const grown = grows && width > LARGE_WIDTH;
    const boxWidth = grown
        ? Math.max(LARGE_WIDTH, Math.min(width, widestPlate(pictureWidth, pictureHeight)))
        : Math.min(width, LARGE_WIDTH);
    const boxHeight = grown ? Math.min(boxWidth * LARGE_SHAPE, room) : band;
    const valid = pictureWidth > 0 && pictureHeight > 0 && band > 0 && width > 0;
    const full = valid && fits(pictureWidth, pictureHeight, boxWidth, boxHeight);
    let left = 0;
    let top = 0;
    let drawnWidth = boxWidth;
    let drawnHeight = boxHeight;
    if (valid) {
        const ratio = pictureWidth / pictureHeight;
        const targetX = phone ? 0.5 : 0.6;
        const drop = subjectDrop(pictureWidth, pictureHeight);
        const targetY = (phone ? 0.35 : 0.3) + drop;
        if (ratio < boxWidth / boxHeight) {
            drawnHeight = boxWidth / ratio;
            top = clamp(boxHeight - drawnHeight, targetY * boxHeight - (SUBJECT_Y + drop) * drawnHeight, 0);
        } else {
            drawnWidth = boxHeight * ratio;
            left = clamp(boxWidth - drawnWidth, targetX * boxWidth - SUBJECT_X * drawnWidth, 0);
        }
    }
    return {
        mode: full ? "full" : "none",
        plateWidth: grown ? (full ? boxWidth : LARGE_WIDTH) : null,
        boxLeft: (width - boxWidth) / 2,
        boxWidth,
        boxHeight,
        left,
        top,
        width: drawnWidth,
        height: drawnHeight,
        capped: full && width > boxWidth,
    };
}
