// SPDX-License-Identifier: MPL-2.0

import type { ErrorKind, LoadStatus, MoreKind } from "braindance";
import { type ReactNode, useId } from "react";
import { strings } from "../../strings";
import { Button } from "../ui/Button";
import { classes } from "../ui/classes";
import { SectionHeader } from "../ui/SectionHeader";
import { EmptySection, FailedSection } from "../ui/SectionNotice";
import { Skeleton } from "../ui/Skeleton";

/**
 * The shape of a card while it loads. "cover" is a game cover with its title and label, "coverTitle" one with only a
 * title, "art" a 16:9 giveaway card with two title lines and a meta line, and "event" a 16:9 event card with one title
 * line and its date. Each takes the final card's height, so nothing below moves when the cards arrive.
 */
export type CardShape = "cover" | "coverTitle" | "art" | "event";

export function CardSkeleton({ shape }: { shape: CardShape }) {
    return (
        <span
            className={classes(
                "bd-card-skeleton",
                `bd-card-skeleton--${shape}`,
                shape === "event" && "bd-card-skeleton--art",
            )}
            aria-hidden="true"
        >
            <Skeleton shape={shape === "art" || shape === "event" ? "art" : "cover"} />
            <span className="bd-card-skeleton__text">
                <Skeleton className="bd-card-skeleton__title" />
                {shape !== "coverTitle" && <Skeleton className="bd-card-skeleton__meta" />}
            </span>
        </span>
    );
}

/** The width class of a shelf's cards: Popular's covers, Most anticipated's smaller ones, or 16:9 art. */
export type ShelfSize = "cover" | "coverSmall" | "art";

function Placeholders({ shape, count }: { shape: CardShape; count: number }) {
    return (
        <>
            {Array.from({ length: count }, (_, index) => `placeholder-${index}`).map((key) => (
                <CardSkeleton key={key} shape={shape} />
            ))}
        </>
    );
}

export interface ShelfProps<T> {
    title: string;
    seeAll?: string;
    status: LoadStatus;
    error: ErrorKind | null | undefined;
    items: readonly T[];
    itemKey: (item: T) => string | number;
    onRetry: () => void;
    size: ShelfSize;
    /** How many placeholders show while the shelf loads: enough to fill the row. */
    placeholders: number;
    shape: CardShape;
    children: (item: T, index: number) => ReactNode;
}

/**
 * A titled row of cards that scrolls sideways. It loads, empties and fails on its own, in the space it normally takes,
 * so one section never takes the page down.
 */
export function Shelf<T>({
    title,
    seeAll,
    status,
    error,
    items,
    itemKey,
    onRetry,
    size,
    placeholders,
    shape,
    children,
}: ShelfProps<T>) {
    const id = useId();
    return (
        <section className="bd-shelf" aria-labelledby={id} data-shelf-status={status.name}>
            <SectionHeader id={id} title={title} {...(seeAll ? { seeAll } : {})} />
            {status.name === "Loading" && (
                <div className={classes("bd-shelf__row", `bd-shelf__row--${size}`)} aria-hidden="true">
                    <Placeholders shape={shape} count={placeholders} />
                </div>
            )}
            {status.name === "Failed" && <FailedSection error={error} onRetry={onRetry} />}
            {status.name === "Empty" && <EmptySection />}
            {status.name === "Ready" && (
                <ul className={classes("bd-shelf__row", `bd-shelf__row--${size}`)}>
                    {items.map((item, index) => (
                        <li key={itemKey(item)} className="bd-shelf__item">
                            {children(item, index)}
                        </li>
                    ))}
                </ul>
            )}
        </section>
    );
}

/** A grid of cards: game covers in columns of at least 152 px, or art cards of at least 272 px. */
export function CardGrid<T>({
    items,
    itemKey,
    kind,
    label,
    children,
}: {
    items: readonly T[];
    itemKey: (item: T) => string | number;
    kind: "covers" | "art";
    label?: string;
    children: (item: T, index: number) => ReactNode;
}) {
    return (
        <ul className={classes("bd-grid", `bd-grid--${kind}`)} aria-label={label}>
            {items.map((item, index) => (
                <li key={itemKey(item)} className="bd-grid__item">
                    {children(item, index)}
                </li>
            ))}
        </ul>
    );
}

/** A grid of placeholders in the size of the cards that replace them. */
export function GridSkeleton({
    kind,
    count,
    shape = kind === "art" ? "art" : "cover",
}: {
    kind: "covers" | "art";
    count: number;
    shape?: CardShape;
}) {
    return (
        <div className={classes("bd-grid", `bd-grid--${kind}`)} aria-hidden="true">
            <Placeholders shape={shape} count={count} />
        </div>
    );
}

/**
 * The end of a list that loads page by page: how many are showing, with the total once everything is loaded, and Load
 * more while more are available. A failed page says why and offers Try again; the loaded items stay.
 */
export function MoreFooter({
    more,
    moreError,
    complete,
    countText,
    onLoadMore,
    onRetry,
}: {
    more: MoreKind;
    moreError: ErrorKind | null | undefined;
    complete: boolean;
    countText: string;
    onLoadMore: () => void;
    onRetry: () => void;
}) {
    return (
        <div className="bd-more">
            <p className="bd-more__count" aria-live="polite">
                {complete ? strings.showingAll(countText) : strings.showing(countText)}
            </p>
            {more.name === "Failed" && <FailedSection error={moreError} onRetry={onRetry} />}
            {(more.name === "Available" || more.name === "Loading") && (
                <Button
                    className="bd-more__button"
                    busy={more.name === "Loading"}
                    aria-label={more.name === "Loading" ? strings.loadingMore : undefined}
                    onClick={onLoadMore}
                >
                    {strings.loadMore}
                </Button>
            )}
        </div>
    );
}
