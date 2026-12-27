// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type DragEvent, type PointerEvent, useCallback, useEffect, useLayoutEffect, useRef, useState } from "react";
import { fittedSize, limited, type Point, STEP_IN_SCALE, type View, WHOLE, zoomedBy } from "./zoom";

/** A tap that starts this soon after the last one ended, and this near to it, makes a double tap. */
const DOUBLE_TAP_MS = 350;
const DOUBLE_TAP_REACH = 40;

/** A finger that moved less than this is still a tap. */
const TAP_SLOP = 10;

/** One wheel notch is about 100 pixels in browsers, which zooms by about a fifth. */
const WHEEL_ZOOM_PER_PIXEL = 0.002;

const middle = (points: Point[]): Point => ({
    x: points.reduce((sum, point) => sum + point.x, 0) / points.length,
    y: points.reduce((sum, point) => sum + point.y, 0) / points.length,
});

const spread = ([first, second]: Point[]) => (first && second ? Math.hypot(first.x - second.x, first.y - second.y) : 0);

/**
 * Zoom for the picture with [key] in the viewer's frame: pinch and drag with two fingers, drag with one finger or the
 * mouse once it is enlarged, double tap or double click, and the wheel with Ctrl, which is how browsers report a
 * trackpad's pinch. [frame] goes on the frame, [picture] on the element that is moved, and [gestures] on the frame too.
 *
 * The picture is moved straight in the DOM, because a pinch changes it with every frame, and only whether it is
 * enlarged is state. Another picture starts whole.
 */
export function useZoom(key: string | undefined) {
    const frame = useRef<HTMLDivElement>(null);
    const picture = useRef<HTMLDivElement>(null);
    const view = useRef<View>(WHOLE);
    const fingers = useRef(new Map<number, Point>());
    const press = useRef<{ at: number; start: Point; moved: boolean; several: boolean } | null>(null);
    const lastTap = useRef<{ at: number; point: Point } | null>(null);
    const [enlarged, setEnlarged] = useState(false);

    const sizes = useCallback(() => {
        const box = { width: frame.current?.clientWidth ?? 0, height: frame.current?.clientHeight ?? 0 };
        const image = picture.current?.querySelector("img");
        return { box, fitted: fittedSize({ width: image?.naturalWidth ?? 0, height: image?.naturalHeight ?? 0 }, box) };
    }, []);

    /** Draws [next]. A step glides there, and a gesture follows the fingers at once. */
    const show = useCallback((next: View, step: boolean) => {
        view.current = next;
        const element = picture.current;
        if (element) {
            element.classList.toggle("is-stepping", step);
            element.style.transform =
                next.scale === 1 ? "" : `translate(${next.x}px, ${next.y}px) scale(${next.scale})`;
        }
        setEnlarged(next.scale > 1);
    }, []);

    const zoomBy = useCallback(
        (factor: number, focus: Point = { x: 0, y: 0 }, step = true) => {
            const { fitted, box } = sizes();
            show(zoomedBy(view.current, factor, focus, fitted, box), step);
        },
        [show, sizes],
    );
    const reset = useCallback(() => show(WHOLE, true), [show]);
    /** The whole picture, or [STEP_IN_SCALE] times it around [focus]. */
    const toggle = useCallback(
        (focus?: Point) => (view.current.scale > 1 ? reset() : zoomBy(STEP_IN_SCALE, focus)),
        [reset, zoomBy],
    );
    /** Moves an enlarged picture by a share of its frame, for the arrow keys. */
    const moveBy = useCallback(
        (x: number, y: number) => {
            const { fitted, box } = sizes();
            const { scale, x: left, y: top } = view.current;
            show(limited({ scale, x: left + x * box.width, y: top + y * box.height }, fitted, box), true);
        },
        [show, sizes],
    );

    // biome-ignore lint/correctness/useExhaustiveDependencies: another picture is what starts the zoom again
    useLayoutEffect(() => {
        fingers.current.clear();
        lastTap.current = null;
        show(WHOLE, false);
    }, [key, show]);

    // Turning the phone changes the frame, and what was the picture's edge can then be inside it.
    useEffect(() => {
        const element = frame.current;
        if (!element || typeof ResizeObserver === "undefined") return;
        const observer = new ResizeObserver(() => {
            const { fitted, box } = sizes();
            show(limited(view.current, fitted, box), false);
        });
        observer.observe(element);
        return () => observer.disconnect();
    }, [show, sizes]);

    const pointIn = useCallback((event: { clientX: number; clientY: number }): Point => {
        const box = frame.current?.getBoundingClientRect();
        if (!box) return { x: 0, y: 0 };
        return { x: event.clientX - box.left - box.width / 2, y: event.clientY - box.top - box.height / 2 };
    }, []);

    // React listens to the wheel passively, and a passive listener cannot keep the browser from zooming the page.
    useEffect(() => {
        const element = frame.current;
        if (!element || key === undefined) return;
        const onWheel = (event: WheelEvent) => {
            if (!event.ctrlKey && !event.metaKey) return;
            event.preventDefault();
            zoomBy(Math.exp(-event.deltaY * WHEEL_ZOOM_PER_PIXEL), pointIn(event), false);
        };
        element.addEventListener("wheel", onWheel, { passive: false });
        return () => element.removeEventListener("wheel", onWheel);
    }, [key, pointIn, zoomBy]);

    const gestures = {
        // Not the browser's own drag, which carries a ghost of the image away and ends the gesture.
        onDragStart: (event: DragEvent<HTMLDivElement>) => event.preventDefault(),
        onPointerDown: (event: PointerEvent<HTMLDivElement>) => {
            if (event.button !== 0) return;
            const point = pointIn(event);
            // The frame keeps hearing a finger that leaves it.
            event.currentTarget.setPointerCapture?.(event.pointerId);
            fingers.current.set(event.pointerId, point);
            if (fingers.current.size === 1)
                press.current = { at: event.timeStamp, start: point, moved: false, several: false };
            else if (press.current) press.current.several = true;
        },
        onPointerMove: (event: PointerEvent<HTMLDivElement>) => {
            const down = fingers.current;
            if (!down.has(event.pointerId)) return;
            const before = [...down.values()];
            const point = pointIn(event);
            down.set(event.pointerId, point);
            const after = [...down.values()];
            const held = press.current;
            if (held && Math.hypot(point.x - held.start.x, point.y - held.start.y) > TAP_SLOP) held.moved = true;
            const { fitted, box } = sizes();
            const from = middle(before);
            const to = middle(after);
            const apart = spread(before);
            const zoomed =
                after.length === 2 && apart > 0
                    ? zoomedBy(view.current, spread(after) / apart, from, fitted, box)
                    : view.current;
            show(limited({ ...zoomed, x: zoomed.x + to.x - from.x, y: zoomed.y + to.y - from.y }, fitted, box), false);
        },
        onPointerUp: (event: PointerEvent<HTMLDivElement>) => {
            if (!fingers.current.delete(event.pointerId) || fingers.current.size > 0) return;
            const held = press.current;
            press.current = null;
            if (!held || held.moved || held.several) {
                lastTap.current = null;
                return;
            }
            const before = lastTap.current;
            const point = pointIn(event);
            const twice =
                before &&
                held.at - before.at < DOUBLE_TAP_MS &&
                Math.hypot(point.x - before.point.x, point.y - before.point.y) < DOUBLE_TAP_REACH;
            lastTap.current = twice ? null : { at: event.timeStamp, point };
            if (twice) toggle(point);
        },
        onPointerCancel: (event: PointerEvent<HTMLDivElement>) => {
            fingers.current.delete(event.pointerId);
            press.current = null;
            lastTap.current = null;
        },
    };

    return { frame, picture, gestures, enlarged, zoomBy, moveBy, reset, toggle: () => toggle() };
}
