// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Line icons from the web design: 24-unit paths drawn with round caps in the current text colour.
const paths = {
    search: "M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14M20 20l-4-4",
    bell: "M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 20h4",
    user: "M12 4a4 4 0 1 0 0 8a4 4 0 1 0 0-8M5 20c1.2-3.5 4-5 7-5s5.8 1.5 7 5",
    close: "M6 6l12 12M18 6L6 18",
    chevronRight: "M9 5l7 7-7 7",
    chevronLeft: "M15 5l-7 7 7 7",
    external: "M8 16L16 8M9 8h7v7",
    arrowRight: "M5 12h14M13 6l6 6-6 6",
    // A four-pointed star with a small plus, for "What’s new".
    sparkle: "M12 3l1.9 5.1L19 10l-5.1 1.9L12 17l-1.9-5.1L5 10l5.1-1.9zM19 16v4M17 18h4",
    sun: "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5L19 19M19 5l-1.5 1.5M6.5 17.5L5 19",
    monitor: "M4 5h16v11H4zM9 20h6M12 16v4",
    moon: "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5z",
    home: "M3 11l9-8 9 8M5 10v10h14V10",
    compass: "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M15.5 8.5l-2 5-5 2 2-5z",
    calendar: "M4 6h16v14H4zM4 10h16M8 3v4M16 3v4",
    news: "M5 4h11v16H5zM16 8h3v10a2 2 0 0 1-2 2M8 8h5M8 12h5M8 16h5",
    library: "M5 4v16M9 4v16M13 5l4 15",
    file: "M14 3H6v18h12V7zM14 3v4h4",
    download: "M12 4v11M7 10l5 5 5-5M5 20h14",
    check: "M5 12.5l4.5 4.5L19 7.5",
    clock: "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 7v5l3 2",
    info: "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 11v6M12 7.5h.01",
    alert: "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M12 7.5v6M12 16.5h.01",
    retry: "M4 12a8 8 0 1 0 2.6-5.9M4 4v4h4",
    chevronDown: "M6 9l6 6 6-6",
    star: "M12 3l2.6 5.6 6.1.7-4.5 4.2 1.2 6L12 16.6 6.6 19.5l1.2-6L3.3 9.3l6.1-.7z",
    share: "M12 15V4M8 8l4-4 4 4M5 13v6h14v-6",
    shield: "M12 3l7 3v5c0 4.6-3 8.2-7 10-4-1.8-7-5.4-7-10V6z",
    signOut: "M10 4H5v16h5M15 8l4 4-4 4M19 12H9",
    helpCircle: "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M9.5 9.5a2.5 2.5 0 1 1 3.6 2.2c-.7.4-1.1.9-1.1 1.8M12 16.8h.01",
    link: "M10 14a4 4 0 0 0 5.66 0l3-3a4 4 0 0 0-5.66-5.66l-1 1M14 10a4 4 0 0 0-5.66 0l-3 3a4 4 0 0 0 5.66 5.66l1-1",
    shareNodes:
        "M18 3a3 3 0 1 0 0 6a3 3 0 1 0 0-6M6 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6M18 15a3 3 0 1 0 0 6a3 3 0 1 0 0-6M8.6 13.5l6.8 4M15.4 6.5l-6.8 4",
    zoomIn: "M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14M20 20l-4-4M11 8v6M8 11h6",
    zoomOut: "M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14M20 20l-4-4M8 11h6",
    fullScreen: "M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5",
    exitFullScreen: "M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5",
    filter: "M4 7h10M18 7h2M4 17h4M12 17h8M14 4v6M8 14v6",
    rss: "M5 19h.01M5 12a7 7 0 0 1 7 7M5 5a14 14 0 0 1 14 14",
    plus: "M12 5v14M5 12h14",
    minus: "M5 12h14",
    square: "M5 5h14v14H5z",
    mail: "M4 6h16v12H4zM4 7l8 6 8-6",
    // Three dots, drawn as zero-length strokes that the round caps make into dots.
    more: "M5 12h.01M12 12h.01M19 12h.01",
    // A list of lines, for a custom list, and a grid of four squares, for the covers view.
    list: "M5 7h14M5 12h14M5 17h14",
    grid: "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z",
    play: "M8 5v14l11-7z",
    heart: "M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.5A4 4 0 0 1 19 10c0 5.5-7 10-7 10z",
    chat: "M4 5h16v11H9l-5 4z",
    forum: "M7 8h10M7 12h10M7 16h6M3 4h18v16H3z",
    at: "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8M16 12v1.5a2.5 2.5 0 0 0 5 0V12a9 9 0 1 0-4 7.5",
    offline: "M3 9a14 14 0 0 1 18 0M6.5 12.5a9 9 0 0 1 11 0M10 16a4 4 0 0 1 4 0M12 19.5h.01M4 4l16 16",
    // The sign-in artboards' passkey and show-password icons.
    key: "M8 11a4 4 0 1 0 0-8a4 4 0 1 0 0 8M11 9h10M18 9v3M15 9v2",
    eye: "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6",
    // Paused: two plain bars. Dropped: a circle with a slash through it.
    edit: "M4 20h4L19 9l-4-4L4 16zM13 7l4 4",
    pause: "M9 5v14M15 5v14",
    dropped: "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M5.6 5.6l12.8 12.8",
    eyeOff: "M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6M4 4l16 16",
    trash: "M4 7h16M10 11v6M14 11v6M6 7l1 12a1 1 0 0 0 1 1h8a1 1 0 0 0 1-1l1-12M9 7V4h6v3",
    lock: "M5 11h14v10H5zM8 11V7a4 4 0 0 1 8 0v4",
    minusCircle: "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18M8 12h8",
} as const;

export type IconName = keyof typeof paths;

export interface IconProps {
    name: IconName;
    /** Width and height in CSS pixels. */
    size?: number;
    strokeWidth?: number;
    className?: string;
}

/** A decorative icon: the control or text next to it carries the meaning. */
export function Icon({ name, size = 20, strokeWidth = 1.7, className }: IconProps) {
    return (
        <svg
            className={className}
            width={size}
            height={size}
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth={strokeWidth}
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
            focusable="false"
        >
            <path d={paths[name]} />
        </svg>
    );
}
