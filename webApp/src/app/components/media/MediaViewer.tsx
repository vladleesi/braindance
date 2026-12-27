// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import "./media.css";
import type { MediaItem } from "braindance";
import { type KeyboardEvent, type Ref, useEffect, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { usePhoneLayout } from "../browse/PageParts";
import { PlayGlyph } from "../detail/DetailParts";
import { mediaStrings } from "../detail/detailStrings";
import { MediaThumb, mediaLabel } from "../detail/GameSections";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { Tag } from "../ui/Tag";
import { ExternalTextLink } from "../ui/TextLink";
import { MediaStill } from "./MediaStill";
import { useZoom } from "./useZoom";
import { KEY_ZOOM_STEP } from "./zoom";

export interface MediaViewerProps {
    gameName: string;
    items: MediaItem[];
    /** The item shown, which the page keeps so the gallery and the viewer agree. */
    index: number;
    onIndex: (index: number) => void;
    /** The user pressed play to open it, so the shown video starts at once. */
    autoplay: boolean;
    /** Closes the viewer through history, so the browser's Back does the same. */
    onClose: () => void;
}

const FOCUSABLE = 'a[href], button, iframe, [tabindex]:not([tabindex="-1"])';

/** Where an arrow key moves an enlarged picture, as a share of its frame: Right shows more of the right side. */
const ARROW_MOVES: Record<string, [number, number]> = {
    ArrowLeft: [0.2, 0],
    ArrowRight: [-0.2, 0],
    ArrowUp: [0, 0.2],
    ArrowDown: [0, -0.2],
};

/** The size a screenshot's file is picked for: its place in the viewer, or as large as there is once it is enlarged. */
const WHOLE_SIZES = "(width < 37.5em) 100vw, 1136px";
const ENLARGED_SIZES = "250vw";

/**
 * The full-screen media viewer: a modal dialog over the whole page. Focus stays inside it and returns to what opened
 * it; Escape closes it; the arrow keys move between items. A screenshot shows whole, and a pinch, a double tap, the
 * Zoom button or the + key enlarges it, after which a drag or the arrow keys move it. A video is a still with a play
 * button until the user presses it: only then does the privacy-enhanced YouTube player load, from the address Kotlin
 * built.
 */
export default function MediaViewer({ gameName, items, index, onIndex, autoplay, onClose }: MediaViewerProps) {
    const phone = usePhoneLayout();
    const dialog = useRef<HTMLDivElement>(null);
    const closeButton = useRef<HTMLButtonElement>(null);
    const strip = useRef<HTMLUListElement>(null);
    const [playing, setPlaying] = useState<string | null>(autoplay ? (items[index]?.key ?? null) : null);
    const [fullScreen, setFullScreen] = useState(false);
    const item = items[index] ?? items[0];
    const position = item ? items.indexOf(item) : 0;
    const video = item?.kind.name === "Video" && item.embedUrl != null;
    const isPlaying = video && playing === item?.key;
    const zoom = useZoom(video ? undefined : item?.key);

    // While open, the page behind is inert and still, and focus starts on Close. Closing returns focus to the opener.
    useEffect(() => {
        const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null;
        const root = document.getElementById("root");
        root?.setAttribute("inert", "");
        document.documentElement.classList.add("bd-scroll-locked");
        closeButton.current?.focus({ preventScroll: true });
        return () => {
            root?.removeAttribute("inert");
            document.documentElement.classList.remove("bd-scroll-locked");
            if (document.fullscreenElement) document.exitFullscreen().catch(() => undefined);
            if (opener?.isConnected) opener.focus({ preventScroll: true });
        };
    }, []);

    useEffect(() => {
        const onChange = () => setFullScreen(document.fullscreenElement === dialog.current);
        document.addEventListener("fullscreenchange", onChange);
        return () => document.removeEventListener("fullscreenchange", onChange);
    }, []);

    // The play button is gone once the player loads, so focus goes to the dialog: Escape and the arrow keys keep
    // working there, which they would not inside YouTube's frame, and Tab reaches the player next.
    useEffect(() => {
        if (isPlaying) dialog.current?.focus({ preventScroll: true });
    }, [isPlaying]);

    // The current thumbnail stays in view as the selection moves.
    useEffect(() => {
        const current = strip.current?.children[position]?.querySelector("button");
        current?.scrollIntoView?.({ block: "nearest", inline: "center" });
    }, [position]);

    if (!item) return null;

    const go = (next: number) => {
        if (next < 0 || next >= items.length || next === position) return;
        setPlaying(null);
        onIndex(next);
    };

    const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        if (event.key === "Escape") {
            event.preventDefault();
            onClose();
            return;
        }
        if (event.key === "Tab") {
            trapTab(event);
            return;
        }
        if (!video && !event.ctrlKey && !event.metaKey && !event.altKey && onZoomKey(event.key)) {
            event.preventDefault();
            return;
        }
        if (event.key === "ArrowRight" || event.key === "ArrowLeft") {
            event.preventDefault();
            go(position + (event.key === "ArrowRight" ? 1 : -1));
        }
    };

    /** + and − zoom the picture and 0 shows all of it. The arrows move an enlarged one, as a drag does. */
    const onZoomKey = (key: string): boolean => {
        const move = zoom.enlarged ? ARROW_MOVES[key] : undefined;
        if (move) zoom.moveBy(...move);
        else if (key === "+" || key === "=") zoom.zoomBy(KEY_ZOOM_STEP);
        else if (key === "-") zoom.zoomBy(1 / KEY_ZOOM_STEP);
        else if (key === "0") zoom.reset();
        else return false;
        return true;
    };

    const trapTab = (event: KeyboardEvent<HTMLDivElement>) => {
        const focusable = [...(dialog.current?.querySelectorAll<HTMLElement>(FOCUSABLE) ?? [])];
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        if (!first || !last) return;
        if (event.shiftKey && (document.activeElement === first || document.activeElement === dialog.current)) {
            event.preventDefault();
            last.focus();
        } else if (!event.shiftKey && document.activeElement === last) {
            event.preventDefault();
            first.focus();
        }
    };

    const toggleFullScreen = () => {
        if (document.fullscreenElement) {
            document.exitFullscreen().catch(() => undefined);
        } else {
            dialog.current?.requestFullscreen().catch(() => undefined);
        }
    };

    const label = mediaLabel(item);
    const imageAlt =
        item.kind.name === "Video"
            ? mediaStrings.videoOf(gameName, item.number, item.count)
            : mediaStrings.screenshotOf(gameName, item.number, item.count);
    const watch = item.watchUrl && (
        <ExternalTextLink href={item.watchUrl} className="bd-text-link--right bd-viewer__watch">
            {mediaStrings.watchOnYouTube}
        </ExternalTextLink>
    );
    const zoomButton = !video && (
        <ViewerButton
            icon={zoom.enlarged ? "zoomOut" : "zoomIn"}
            label={zoom.enlarged ? mediaStrings.zoomOut : mediaStrings.zoomIn}
            title={zoom.enlarged ? mediaStrings.zoomOut : mediaStrings.zoomIn}
            onClick={zoom.toggle}
        />
    );
    const close = (
        <ViewerButton
            ref={closeButton}
            icon="close"
            label={mediaStrings.close}
            title={mediaStrings.closeHint}
            onClick={onClose}
        />
    );
    const titles = (
        <div className="bd-viewer__titles">
            <h2 className="bd-viewer__title">{gameName}</h2>
            <span className="bd-viewer__sub">
                {label} · {mediaStrings.position(position + 1, items.length)}
            </span>
        </div>
    );

    return createPortal(
        <div
            ref={dialog}
            role="dialog"
            aria-modal="true"
            aria-label={mediaStrings.dialog(gameName)}
            tabIndex={-1}
            className={classes("bd-viewer", phone && "bd-viewer--phone")}
            onKeyDown={onKeyDown}
        >
            <div className="bd-viewer__bar">
                {phone ? (
                    <>
                        {close}
                        {titles}
                        {zoomButton}
                    </>
                ) : (
                    <>
                        {titles}
                        {watch}
                        {zoomButton}
                        {document.fullscreenEnabled && (
                            <ViewerButton
                                icon={fullScreen ? "exitFullScreen" : "fullScreen"}
                                label={fullScreen ? mediaStrings.exitFullScreen : mediaStrings.enterFullScreen}
                                title={fullScreen ? mediaStrings.exitFullScreen : mediaStrings.enterFullScreen}
                                onClick={toggleFullScreen}
                            />
                        )}
                        {close}
                    </>
                )}
            </div>
            <div className="bd-viewer__stage">
                {!phone && (
                    <ViewerButton
                        icon="chevronLeft"
                        label={mediaStrings.previous}
                        disabled={position === 0}
                        onClick={() => go(position - 1)}
                    />
                )}
                <div className="bd-viewer__center">
                    <div
                        ref={zoom.frame}
                        className={classes(
                            "bd-viewer__media",
                            !video && "bd-viewer__media--picture",
                            zoom.enlarged && "is-enlarged",
                        )}
                        {...(video ? undefined : zoom.gestures)}
                    >
                        {isPlaying && item.embedUrl ? (
                            <iframe
                                src={item.embedUrl}
                                title={imageAlt}
                                allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
                                sandbox="allow-scripts allow-same-origin allow-presentation allow-popups"
                                referrerPolicy="strict-origin-when-cross-origin"
                            />
                        ) : (
                            <>
                                <div ref={zoom.picture} className="bd-viewer__picture">
                                    <MediaStill
                                        key={item.key}
                                        item={item}
                                        sizes={zoom.enlarged ? ENLARGED_SIZES : WHOLE_SIZES}
                                        alt={imageAlt}
                                        width={1920}
                                        height={1080}
                                    />
                                </div>
                                {video && (
                                    <button
                                        type="button"
                                        className="bd-play"
                                        aria-label={mediaStrings.play(item.number, item.count)}
                                        onClick={() => setPlaying(item.key)}
                                    >
                                        <PlayGlyph size={phone ? 22 : 26} />
                                    </button>
                                )}
                                {video && !phone && (
                                    <Tag tone="ink" decorative className="bd-media-source">
                                        {mediaStrings.youTube}
                                    </Tag>
                                )}
                            </>
                        )}
                    </div>
                </div>
                {!phone && (
                    <ViewerButton
                        icon="chevronRight"
                        label={mediaStrings.next}
                        disabled={position === items.length - 1}
                        onClick={() => go(position + 1)}
                    />
                )}
            </div>
            <div className="bd-viewer__foot">
                {phone && watch}
                <ul ref={strip} className="bd-viewer__strip">
                    {items.map((thumb, at) => (
                        <li key={thumb.key}>
                            <MediaThumb item={thumb} current={at === position} onClick={() => go(at)} />
                        </li>
                    ))}
                </ul>
            </div>
        </div>,
        document.body,
    );
}

/**
 * A round control of the viewer. One that cannot act is marked, not disabled, so it keeps focus and Tab's order when it
 * reaches the first or last item.
 */
function ViewerButton({
    icon,
    label,
    title,
    disabled = false,
    onClick,
    ref,
}: {
    icon: IconName;
    label: string;
    title?: string;
    disabled?: boolean;
    onClick: () => void;
    ref?: Ref<HTMLButtonElement>;
}) {
    return (
        <button
            ref={ref}
            type="button"
            className="bd-viewer__button"
            aria-label={label}
            title={title}
            aria-disabled={disabled || undefined}
            onClick={disabled ? undefined : onClick}
        >
            <Icon name={icon} size={18} strokeWidth={2} />
        </button>
    );
}
