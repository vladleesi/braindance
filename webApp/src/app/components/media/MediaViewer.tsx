// SPDX-License-Identifier: MPL-2.0

import "./media.css";
import type { MediaItem } from "braindance";
import { type KeyboardEvent, type Ref, useEffect, useId, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { strings } from "../../strings";
import { usePhoneLayout } from "../browse/PageParts";
import { PlayGlyph } from "../detail/DetailParts";
import { MediaThumb, mediaLabel } from "../detail/GameSections";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { ExternalTextLink } from "../ui/TextLink";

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

const FOCUSABLE = 'a[href], button, input[type="radio"]:checked, iframe, [tabindex]:not([tabindex="-1"])';

/**
 * The full-screen media viewer: a modal dialog over the whole page. Focus stays inside it and returns to what opened
 * it; Escape closes it; the arrow keys move between items. A video is a still with a play button until the user
 * presses it: only then does the privacy-enhanced YouTube player load, from the address Kotlin built.
 */
export default function MediaViewer({ gameName, items, index, onIndex, autoplay, onClose }: MediaViewerProps) {
    const phone = usePhoneLayout();
    const dialog = useRef<HTMLDivElement>(null);
    const closeButton = useRef<HTMLButtonElement>(null);
    const strip = useRef<HTMLUListElement>(null);
    const fitName = useId();
    const [fill, setFill] = useState(false);
    const [playing, setPlaying] = useState<string | null>(autoplay ? (items[index]?.key ?? null) : null);
    const [fullScreen, setFullScreen] = useState(false);
    const item = items[index] ?? items[0];
    const position = item ? items.indexOf(item) : 0;
    const video = item?.kind.name === "Video" && item.embedUrl != null;
    const isPlaying = video && playing === item?.key;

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
        // The size radios take the arrow keys for themselves.
        if (event.target instanceof HTMLInputElement) return;
        if (event.key === "ArrowRight" || event.key === "ArrowLeft") {
            event.preventDefault();
            go(position + (event.key === "ArrowRight" ? 1 : -1));
        }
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
            ? strings.media.videoOf(gameName, item.number, item.count)
            : strings.media.screenshotOf(gameName, item.number, item.count);
    const watch = item.watchUrl && (
        <ExternalTextLink href={item.watchUrl} className="bd-text-link--right bd-viewer__watch">
            {strings.media.watchOnYouTube}
        </ExternalTextLink>
    );
    const sizes = (
        <fieldset className="bd-segmented">
            <legend className="bd-visually-hidden">{strings.media.imageSize}</legend>
            {(
                [
                    [false, strings.media.fit, strings.media.fitDescription],
                    [true, strings.media.fill, strings.media.fillDescription],
                ] as const
            ).map(([value, text, description]) => (
                <label key={text} title={description} className={classes(fill === value && "is-selected")}>
                    <input
                        type="radio"
                        className="bd-visually-hidden"
                        name={fitName}
                        checked={fill === value}
                        onChange={() => setFill(value)}
                    />
                    {text}
                </label>
            ))}
        </fieldset>
    );
    const close = (
        <ViewerButton
            ref={closeButton}
            icon="close"
            label={strings.media.close}
            title={strings.media.closeHint}
            onClick={onClose}
        />
    );
    const titles = (
        <div className="bd-viewer__titles">
            <h2 className="bd-viewer__title">{gameName}</h2>
            <span className="bd-viewer__sub">
                {label} · {strings.media.position(position + 1, items.length)}
            </span>
        </div>
    );

    return createPortal(
        <div
            ref={dialog}
            role="dialog"
            aria-modal="true"
            aria-label={strings.media.dialog(gameName)}
            tabIndex={-1}
            className={classes("bd-viewer", phone && "bd-viewer--phone")}
            onKeyDown={onKeyDown}
        >
            <div className="bd-viewer__bar">
                {phone ? (
                    <>
                        {close}
                        {titles}
                        {sizes}
                    </>
                ) : (
                    <>
                        {titles}
                        {watch}
                        {sizes}
                        {document.fullscreenEnabled && (
                            <ViewerButton
                                icon={fullScreen ? "exitFullScreen" : "fullScreen"}
                                label={fullScreen ? strings.media.exitFullScreen : strings.media.enterFullScreen}
                                title={fullScreen ? strings.media.exitFullScreen : strings.media.enterFullScreen}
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
                        label={strings.media.previous}
                        disabled={position === 0}
                        onClick={() => go(position - 1)}
                    />
                )}
                <div className="bd-viewer__center">
                    <div className={classes("bd-viewer__media", fill && "is-fill")}>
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
                                <img
                                    key={item.key}
                                    src={item.preview.src}
                                    srcSet={item.preview.srcSet ?? undefined}
                                    sizes={item.preview.srcSet ? "(width < 48em) 100vw, 1136px" : undefined}
                                    alt={imageAlt}
                                    width={1920}
                                    height={1080}
                                    decoding="async"
                                />
                                {video && (
                                    <button
                                        type="button"
                                        className="bd-play"
                                        aria-label={strings.media.play(item.number, item.count)}
                                        onClick={() => setPlaying(item.key)}
                                    >
                                        <PlayGlyph size={phone ? 22 : 26} />
                                    </button>
                                )}
                                {video && !phone && (
                                    <span className="bd-media-source" aria-hidden="true">
                                        {strings.media.youTube}
                                    </span>
                                )}
                            </>
                        )}
                    </div>
                </div>
                {!phone && (
                    <ViewerButton
                        icon="chevronRight"
                        label={strings.media.next}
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
