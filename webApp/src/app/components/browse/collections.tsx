// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ErrorKind, LoadStatus, MoreKind } from "braindance";
import { type ReactNode, useId } from "react";
import { strings } from "../../strings";
import { Button } from "../ui/Button";
import { type CardShape, CardSkeleton } from "../ui/CardSkeleton";
import { classes } from "../ui/classes";
import { SectionHeader } from "../ui/SectionHeader";
import { EmptySection, FailedSection } from "../ui/SectionNotice";
import { useSideScroll } from "../ui/SideScroll";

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
    /** A link to another page that shows more, with "View all" in place of "See all". */
    viewAll?: string;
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
    viewAll,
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
    const { rowRef, controls } = useSideScroll(strings.scrollRow);
    return (
        <section className="bd-shelf" aria-labelledby={id} data-shelf-status={status.name}>
            <SectionHeader
                id={id}
                title={title}
                {...(seeAll ? { seeAll } : {})}
                {...(viewAll ? { viewAll } : {})}
                controls={controls}
            />
            {status.name === "Loading" && (
                <div
                    className={classes("bd-shelf__row", "bd-edge-scroll", `bd-shelf__row--${size}`)}
                    aria-hidden="true"
                >
                    <Placeholders shape={shape} count={placeholders} />
                </div>
            )}
            {status.name === "Failed" && <FailedSection error={error} onRetry={onRetry} />}
            {status.name === "Empty" && <EmptySection />}
            {status.name === "Ready" && (
                <ul ref={rowRef} className={classes("bd-shelf__row", "bd-edge-scroll", `bd-shelf__row--${size}`)}>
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
