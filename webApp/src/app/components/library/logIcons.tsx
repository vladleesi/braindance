// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The log's own icons, kept out of the shared icon set, which every page downloads.

const paths = {
    NotForMe: "M9 9.2v1.6M15 9.2v1.6M8.2 16.4c1-1.4 2.3-2.1 3.8-2.1s2.8.7 3.8 2.1",
    Mixed: "M9 9.2v1.6M15 9.2v1.6M8.5 15.3h7",
    Liked: "M9 9.2v1.6M15 9.2v1.6M8.2 14.2c1 1.4 2.3 2.1 3.8 2.1s2.8-.7 3.8-2.1",
    Loved: "M7.9 10.4c.5-1 1.8-1 2.3 0M13.8 10.4c.5-1 1.8-1 2.3 0M7.8 13.6h8.4a4.2 4.2 0 0 1-8.4 0z",
    trophy: "M6 9H4.5a2.5 2.5 0 0 1 0-5H6M18 9h1.5a2.5 2.5 0 0 0 0-5H18M4 22h16M10 14.66V17c0 .55-.47.98-.97 1.21C7.85 18.75 7 20.24 7 22M14 14.66V17c0 .55.47.98.97 1.21C16.15 18.75 17 20.24 17 22M18 2H6v7a6 6 0 0 0 12 0V2Z",
};

const FACE = "M12 2.5a9.5 9.5 0 1 0 0 19a9.5 9.5 0 1 0 0-19";

export type LogIconName = keyof typeof paths;

export type VerdictName = Exclude<LogIconName, "trophy">;

/** A decorative icon: the words next to it carry the meaning. */
export function LogIcon({ name, size = 24 }: { name: LogIconName; size?: number }) {
    return (
        <svg
            width={size}
            height={size}
            viewBox="0 0 24 24"
            fill="none"
            stroke="currentColor"
            strokeWidth={1.9}
            strokeLinecap="round"
            strokeLinejoin="round"
            aria-hidden="true"
            focusable="false"
        >
            <path d={name === "trophy" ? paths.trophy : FACE + paths[name]} />
        </svg>
    );
}
