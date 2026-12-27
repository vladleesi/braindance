// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The zoom arithmetic of the media viewer's pictures, with no state. The numbers are the Android and iOS viewer's.

/** The most a picture is enlarged, from the size at which all of it shows. */
const MAX_SCALE = 4;

/** How far a double tap or the Zoom button goes, about where a screenshot's own text can be read on a phone. */
export const STEP_IN_SCALE = 2.5;

/** One press of + or −. */
export const KEY_ZOOM_STEP = 1.25;

export interface Size {
    width: number;
    height: number;
}

/** A point in CSS pixels, from the centre of the frame. */
export interface Point {
    x: number;
    y: number;
}

/** How a picture is drawn in its frame: enlarged [scale] times about its centre, and then moved by [x] and [y]. */
export interface View extends Point {
    scale: number;
}

/** The whole picture, centred. */
export const WHOLE: View = { scale: 1, x: 0, y: 0 };

/** The size at which all of [picture] shows in [frame], or the frame's own while the picture's is not known. */
export function fittedSize(picture: Size, frame: Size): Size {
    if (picture.width <= 0 || picture.height <= 0) return frame;
    const factor = Math.min(frame.width / picture.width, frame.height / picture.height);
    return { width: picture.width * factor, height: picture.height * factor };
}

/** Adding 0 turns the minus zero of a picture that cannot move into 0. */
const clamp = (value: number, most: number) => Math.min(Math.max(value, -most), most) + 0;

/** [view] within the limits: no smaller than the whole picture, and never moved past an edge of the [fitted] one. */
export function limited(view: View, fitted: Size, frame: Size): View {
    const scale = Math.min(Math.max(view.scale, 1), MAX_SCALE);
    return {
        scale,
        x: clamp(view.x, Math.max(0, (fitted.width * scale - frame.width) / 2)),
        y: clamp(view.y, Math.max(0, (fitted.height * scale - frame.height) / 2)),
    };
}

/** [view] enlarged [factor] times more, with what is under [focus] staying there. */
export function zoomedBy(view: View, factor: number, focus: Point, fitted: Size, frame: Size): View {
    const { scale } = limited({ ...view, scale: view.scale * factor }, fitted, frame);
    const change = scale / view.scale;
    return limited(
        { scale, x: focus.x - (focus.x - view.x) * change, y: focus.y - (focus.y - view.y) * change },
        fitted,
        frame,
    );
}
