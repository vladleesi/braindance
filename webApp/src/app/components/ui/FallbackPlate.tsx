// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** A cover's plate is 3:4, for game covers. A wide one is 16:9, for giveaway and event art. */
export type PlateShape = "cover" | "wide";

type Tone = "a" | "b" | "c";

interface CoverVariant {
    fills: [Tone, Tone, Tone];
    /** Where the slices meet at the top and at the bottom, from the left. */
    top: [number, number];
    bottom: [number, number];
    /** The left of the first slash's top. */
    slash: number;
}

/** The cover's three versions, which differ in where the slices lean and in which tone each slice takes. */
const COVER_VARIANTS: readonly [CoverVariant, CoverVariant, CoverVariant] = [
    { fills: ["a", "b", "c"], top: [164.4, 260.4], bottom: [75.6, 171.6], slash: 151.6 },
    { fills: ["b", "c", "a"], top: [134.4, 224.4], bottom: [45.6, 135.6], slash: 118.6 },
    { fills: ["c", "a", "b"], top: [188.4, 284.4], bottom: [99.6, 195.6], slash: 175.6 },
];

const COVER_WIDTH = 300;
const COVER_HEIGHT = 400;
const WIDE_WIDTH = 640;
const WIDE_HEIGHT = 360;

/** The fixed digits of a key that names a game, such as `/games/1942`, or a sum of its characters otherwise. */
function seedOf(key: string): number {
    const digits = /\d+/.exec(key);
    if (digits) return Number(digits[0].slice(-6));
    let sum = 0;
    for (const character of key) sum += character.codePointAt(0) ?? 0;
    return sum;
}

/** Which of the cover's versions a game gets: always the same one, so a row of failures is not a row of copies. */
export function plateVariant(key: string): number {
    return seedOf(key) % COVER_VARIANTS.length;
}

const tone = (name: Tone | "mark") => `var(--bd-plate-${name})`;

function points(...pairs: [number, number][]): string {
    // Rounded to a tenth, as the design draws them, so sums such as 151.6 + 17 never print their float error.
    return pairs.map(([x, y]) => `${Math.round(x * 10) / 10},${Math.round(y * 10) / 10}`).join(" ");
}

/** A crop mark in each corner: two strokes of [length] that meet [inset] in from the corner. */
function cornerMarks(width: number, height: number, inset: number, length: number, stroke: number) {
    const right = width - inset;
    const bottom = height - inset;
    const marks: [number, number][][] = [
        [
            [inset, inset + length],
            [inset, inset],
            [inset + length, inset],
        ],
        [
            [right - length, inset],
            [right, inset],
            [right, inset + length],
        ],
        [
            [right, bottom - length],
            [right, bottom],
            [right - length, bottom],
        ],
        [
            [inset + length, bottom],
            [inset, bottom],
            [inset, bottom - length],
        ],
    ];
    return marks.map((mark) => (
        <polyline
            key={points(...mark)}
            points={points(...mark)}
            fill="none"
            stroke={tone("mark")}
            strokeWidth={stroke}
        />
    ));
}

/** Three slashes that lean like the slices, each [width] wide at the top and [lean] further left at the bottom. */
function slashes(left: number, top: number, bottom: number, width: number, lean: number, step: number) {
    return [0, 1, 2].map((index) => {
        const x = left + index * step;
        return (
            <polygon
                key={index}
                points={points([x, top], [x + width, top], [x + width - lean, bottom], [x - lean, bottom])}
                fill={tone("mark")}
            />
        );
    });
}

function CoverArt({ variant }: { variant: CoverVariant }) {
    const [fill1, fill2, fill3] = variant.fills;
    const [top1, top2] = variant.top;
    const [bottom1, bottom2] = variant.bottom;
    return (
        <>
            <polygon
                points={points([0, 0], [top1, 0], [bottom1, COVER_HEIGHT], [0, COVER_HEIGHT])}
                fill={tone(fill1)}
            />
            <polygon
                points={points([top1, 0], [top2, 0], [bottom2, COVER_HEIGHT], [bottom1, COVER_HEIGHT])}
                fill={tone(fill2)}
            />
            <polygon
                points={points([top2, 0], [COVER_WIDTH, 0], [COVER_WIDTH, COVER_HEIGHT], [bottom2, COVER_HEIGHT])}
                fill={tone(fill3)}
            />
            {slashes(variant.slash, 177, 223, 9, 10.2, 17)}
            {cornerMarks(COVER_WIDTH, COVER_HEIGHT, 14, 12, 2)}
        </>
    );
}

function WideArt() {
    return (
        <>
            <polygon points={points([0, 0], [270.4, 0], [190.4, WIDE_HEIGHT], [0, WIDE_HEIGHT])} fill={tone("a")} />
            <polygon
                points={points([270.4, 0], [462.4, 0], [382.4, WIDE_HEIGHT], [190.4, WIDE_HEIGHT])}
                fill={tone("b")}
            />
            <polygon
                points={points([462.4, 0], [WIDE_WIDTH, 0], [WIDE_WIDTH, WIDE_HEIGHT], [382.4, WIDE_HEIGHT])}
                fill={tone("c")}
            />
            {slashes(311.6, 159.3, 200.7, 8.2, 9.2, 15.3)}
            {cornerMarks(WIDE_WIDTH, WIDE_HEIGHT, 12.6, 10.8, 1.8)}
        </>
    );
}

export interface FallbackPlateProps {
    shape?: PlateShape;
    /** What picks the cover's version, such as the game's path: the same key always gets the same version. */
    seed: string;
    /** The picture's text. Empty for a picture whose title is next to it, which leaves the plate to decoration. */
    label?: string;
    /** The picture's own class, so the plate takes the box the picture would have. */
    className?: string | undefined;
}

/**
 * What a picture box shows when its picture cannot be shown: an unprinted plate of three leaning slices in quiet tones,
 * three slashes, and a crop mark in each corner. It fills the box the picture would have, so nothing moves, and it has
 * no colour, which belongs to real covers. It is not a loading state.
 */
export function FallbackPlate({ shape = "cover", seed, label = "", className }: FallbackPlateProps) {
    const wide = shape === "wide";
    const named = label.length > 0;
    return (
        <svg
            className={className ? `bd-plate ${className}` : "bd-plate"}
            viewBox={wide ? `0 0 ${WIDE_WIDTH} ${WIDE_HEIGHT}` : `0 0 ${COVER_WIDTH} ${COVER_HEIGHT}`}
            preserveAspectRatio="xMidYMid slice"
            role={named ? "img" : undefined}
            aria-label={named ? label : undefined}
            aria-hidden={named ? undefined : true}
            focusable="false"
        >
            {wide ? <WideArt /> : <CoverArt variant={COVER_VARIANTS[plateVariant(seed)] ?? COVER_VARIANTS[0]} />}
        </svg>
    );
}
