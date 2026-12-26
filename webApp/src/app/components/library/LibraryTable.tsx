// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { LibraryCard, LibrarySortKey } from "braindance";
import type { ComponentProps, ReactNode } from "react";
import { Link } from "../../router/Link";
import { Icon } from "../ui/Icon";
import { CardMedia, cardLabel, LabelMark, releaseLine } from "./CardParts";
import { libraryStrings } from "./libraryStrings";
import type { PickerIntent } from "./PickerParts";

const words = libraryStrings;
const table = words.table;

type DivProps = ComponentProps<"div">;

// The table is divs with the table roles, and not a table's own elements, because the rows are grids and the cells
// their items. Browsers drop the table roles of an element that is laid out as a grid. A table, a row, and a cell
// are not interactive, and nothing in them is reached through them.

function Table(props: DivProps) {
    // biome-ignore lint/a11y/useSemanticElements: see above.
    return <div role="table" {...props} />;
}

function Row(props: DivProps) {
    // biome-ignore lint/a11y/useSemanticElements: see above.
    // biome-ignore lint/a11y/useFocusableInteractive: a row is not a control.
    return <div role="row" {...props} />;
}

function Cell(props: DivProps) {
    // biome-ignore lint/a11y/useSemanticElements: see above.
    return <div role="cell" {...props} />;
}

function ColumnHeader(props: DivProps) {
    // biome-ignore lint/a11y/useSemanticElements: see above.
    // biome-ignore lint/a11y/useFocusableInteractive: a header marks the sort and is not a button.
    return <div role="columnheader" {...props} />;
}

/**
 * What the table's second column is: the status on the collection's pages, with a pill that changes it, the release on
 * the wishlist, and where a game stands in the library on a list.
 */
export type SecondColumn = "status" | "release" | "yours";

type Direction = "ascending" | "descending";

/** The column the page is sorted by, and which way, or nothing when the sort is not one of the columns. */
type Sorted = { column: "game" | "second" | "added"; direction: Direction } | null;

/**
 * The design's arrows: names go from A, a wishlist's releases from the soonest, and a list's games in the order they
 * were added. Anything else goes from the newest, which is the collection's own order. The status column is never
 * sorted by, and neither is any column by the release on a page that has none.
 */
function sortedColumn(second: SecondColumn, sort: LibrarySortKey["name"]): Sorted {
    if (sort === "Name") return { column: "game", direction: "ascending" };
    if (sort === "Added") return { column: "added", direction: second === "yours" ? "ascending" : "descending" };
    if (sort === "Release" && second === "release") return { column: "second", direction: "ascending" };
    return null;
}

const secondHeadings = { status: table.status, release: table.release, yours: table.yourStatus } as const;

function Heading({
    label,
    direction,
    className,
}: {
    label: ReactNode;
    direction: Direction | undefined;
    className?: string;
}) {
    return (
        <ColumnHeader aria-sort={direction} className={className ? `bd-lib-th ${className}` : "bd-lib-th"}>
            {label}
            {direction && <Icon className="bd-lib-th__arrow" name="chevronDown" size={14} strokeWidth={2} />}
        </ColumnHeader>
    );
}

/** The table's frame and its header row. Headers show what the page is sorted by, and sorting stays in the toolbar. */
export function TableFrame({
    heading,
    second,
    sort,
    children,
}: {
    heading: string;
    second: SecondColumn;
    sort: LibrarySortKey["name"];
    children: ReactNode;
}) {
    const sorted = sortedColumn(second, sort);
    const directionOf = (column: "game" | "second" | "added") =>
        sorted?.column === column ? sorted.direction : undefined;
    return (
        <Table aria-label={heading} className="bd-lib-table" data-second={second} tabIndex={-1} data-focus-fallback="">
            <Row className="bd-lib-tr bd-lib-tr--head">
                <Heading label={table.game} direction={directionOf("game")} />
                <Heading
                    label={secondHeadings[second]}
                    direction={directionOf("second")}
                    className="bd-lib-th--second"
                />
                <Heading
                    label={second === "yours" ? table.addedToList : table.added}
                    direction={directionOf("added")}
                />
                <ColumnHeader className="bd-lib-th">
                    <span className="bd-visually-hidden">{table.actions}</span>
                </ColumnHeader>
            </Row>
            {children}
            <span aria-hidden="true" className="bd-lib-table__end" />
        </Table>
    );
}

/** Which row button has the picker open, and for which game, so the button shows it pressed and its row tinted. */
export type OpenRowPicker = { gameId: number; kind: RowButton } | null;

/** The status pill, which opens the picker's statuses, or More, which opens the rest of it. */
export type RowButton = "status" | "more";

/** Opens the picker from a row's button [kind] for [card] under [button], or closes it when it is the one open. */
export type OnRowButton = (card: LibraryCard, button: HTMLButtonElement, kind: RowButton) => void;

/** The status pill: the game's status, which opens the picker's statuses under it, and takes the focus back after. */
function StatusPill({
    card,
    title,
    expanded,
    onRowButton,
    intent,
}: {
    card: LibraryCard;
    title: string;
    expanded: boolean;
    onRowButton: OnRowButton;
    intent: PickerIntent;
}) {
    const label = cardLabel(card, false);
    return (
        <button
            type="button"
            className="bd-lib-pill"
            aria-haspopup="dialog"
            aria-expanded={expanded}
            data-game-control={card.id}
            aria-label={label ? table.pillName(title, label) : table.pillNameUnset(title)}
            onClick={(event) => onRowButton(card, event.currentTarget, "status")}
            {...intent(card.id)}
        >
            <span className="bd-lib-pill__mark">
                <LabelMark card={card} onList={false} />
            </span>
            <span className="bd-lib-pill__label">{label ?? table.setStatus}</span>
            <Icon className="bd-lib-pill__chevron" name="chevronDown" size={14} strokeWidth={2} />
        </button>
    );
}

/** What the second column says for a game, as text: the pill's words, the release, or where the game stands. */
function secondText(card: LibraryCard, second: SecondColumn): string | null {
    if (second === "release") return releaseLine(card);
    return cardLabel(card, second === "yours");
}

function SecondCell({
    card,
    second,
    title,
    expanded,
    onRowButton,
    intent,
}: {
    card: LibraryCard;
    second: SecondColumn;
    title: string;
    expanded: boolean;
    onRowButton: OnRowButton;
    intent: PickerIntent;
}) {
    if (second === "status" && card.title != null && card.id != null) {
        return <StatusPill card={card} title={title} expanded={expanded} onRowButton={onRowButton} intent={intent} />;
    }
    const text = secondText(card, second);
    if (!text) return null;
    return (
        <span className="bd-lib-plain">
            {second !== "release" && <LabelMark card={card} onList={second === "yours"} />}
            {text}
        </span>
    );
}

/**
 * One game as a row of the table. The link is the cover and the title, and stretches over the whole row, so a click
 * anywhere on the row opens the game. The pill and More stand above it and open their menus, and they are beside the
 * link, never inside it. The pill changes the status, and More holds everything else, so a row never offers the
 * status twice. While a menu is open its row keeps the hover tint and its button shows pressed.
 */
function TableRow({
    card,
    second,
    open,
    onRowButton,
    intent,
    lazy,
}: {
    card: LibraryCard;
    second: SecondColumn;
    open: RowButton | null;
    onRowButton: OnRowButton;
    intent: PickerIntent;
    lazy: boolean;
}) {
    const title = card.title ?? words.unavailableGame;
    const fold = secondText(card, second);
    const year = card.title != null && card.releaseYear != null ? String(card.releaseYear) : null;
    const content = (
        <>
            <CardMedia card={card} title={title} sizes="48px" lazy={lazy} className="bd-lib-row__cover" />
            <span className="bd-lib-row__text">
                <span className="bd-card__title">{title}</span>
                {card.title == null ? (
                    <span className="bd-card__meta">{words.unavailableHint}</span>
                ) : (
                    (fold || year) && (
                        <span className="bd-card__meta bd-lib-row__line">
                            {fold && <span className="bd-lib-row__fold">{fold}</span>}
                            {year && <span className="bd-lib-row__year">{year}</span>}
                        </span>
                    )
                )}
            </span>
        </>
    );
    return (
        <Row className={open ? "bd-lib-tr bd-lib-row is-open" : "bd-lib-tr bd-lib-row"}>
            <Cell className="bd-lib-row__game">
                {card.path ? (
                    <Link to={card.path} className="bd-lib-row__link">
                        {content}
                    </Link>
                ) : (
                    <div className="bd-lib-row__link">{content}</div>
                )}
            </Cell>
            <Cell className="bd-lib-row__second">
                <SecondCell
                    card={card}
                    second={second}
                    title={title}
                    expanded={open === "status"}
                    onRowButton={onRowButton}
                    intent={intent}
                />
            </Cell>
            <Cell className="bd-lib-row__added">{card.addedText ?? ""}</Cell>
            <Cell className="bd-lib-row__actions">
                {card.id != null && (
                    <button
                        type="button"
                        className="bd-lib-row__more"
                        data-game-control={card.id}
                        aria-haspopup="dialog"
                        aria-expanded={open === "more"}
                        aria-label={card.title == null ? words.quickLabelUnavailable : words.row.moreName(title)}
                        title={words.row.more}
                        onClick={(event) => onRowButton(card, event.currentTarget, "more")}
                        {...intent(card.id)}
                    >
                        <Icon name="more" size={18} strokeWidth={3} />
                    </button>
                )}
            </Cell>
        </Row>
    );
}

/** The list view on a computer: a game to a row, with its status, when it was added, and what changes either. */
export function LibraryTable({
    cards,
    heading,
    second,
    sort,
    openPicker,
    onRowButton,
    intent,
    pending = 0,
}: {
    cards: LibraryCard[];
    heading: string;
    second: SecondColumn;
    sort: LibrarySortKey["name"];
    openPicker: OpenRowPicker;
    onRowButton: OnRowButton;
    intent: PickerIntent;
    /** Placeholder rows after the games, while the next page is read. */
    pending?: number;
}) {
    return (
        <TableFrame heading={heading} second={second} sort={sort}>
            {cards.map((card, index) => (
                <TableRow
                    key={card.id ?? `gone-${index}`}
                    card={card}
                    second={second}
                    open={openPicker && card.id === openPicker.gameId ? openPicker.kind : null}
                    onRowButton={onRowButton}
                    intent={intent}
                    lazy={index >= 12}
                />
            ))}
            {Array.from({ length: pending }, (_, index) => (
                // biome-ignore lint/suspicious/noArrayIndexKey: placeholders have no identity.
                <PlaceholderRow key={`pending-${index}`} index={index} second={second} />
            ))}
        </TableFrame>
    );
}

const titleWidths = ["72%", "54%", "86%", "62%"];
const metaWidths = ["40%", "32%", "46%"];

/** How many rows the first load shows, which fills a window at the loaded rows' pitch. */
export const PLACEHOLDER_ROWS = 12;

function PlaceholderLines({ index }: { index: number }) {
    return (
        <span className="bd-lib-skel-text">
            <span
                className="bd-lib-skel bd-lib-skel--title"
                style={{ width: titleWidths[index % titleWidths.length] as string }}
            />
            <span
                className="bd-lib-skel bd-lib-skel--meta"
                style={{ width: metaWidths[index % metaWidths.length] as string }}
            />
        </span>
    );
}

/**
 * The table while its games load: its header, and rows in the size of the ones that replace them. The cells have the
 * loaded rows' classes, so the style sheet that places a row's cells where a layout wants them, such as the touch fold's,
 * places these the same way.
 */
export function TableSkeleton({
    heading,
    second,
    sort,
}: {
    heading: string;
    second: SecondColumn;
    sort: LibrarySortKey["name"];
}) {
    return (
        <TableFrame heading={heading} second={second} sort={sort}>
            {Array.from({ length: PLACEHOLDER_ROWS }, (_, index) => (
                // biome-ignore lint/suspicious/noArrayIndexKey: placeholders have no identity.
                <PlaceholderRow key={index} index={index} second={second} />
            ))}
        </TableFrame>
    );
}

/** A row's place while its game is read, its cells in the loaded row's classes. */
function PlaceholderRow({ index, second }: { index: number; second: SecondColumn }) {
    return (
        <Row aria-hidden="true" className="bd-lib-tr">
            <Cell className="bd-lib-row__game bd-lib-skel-game">
                <span className="bd-lib-skel bd-lib-skel--cover" />
                <PlaceholderLines index={index} />
            </Cell>
            <Cell className="bd-lib-row__second">
                <span
                    className={second === "status" ? "bd-lib-skel bd-lib-skel--pill" : "bd-lib-skel bd-lib-skel--text"}
                />
            </Cell>
            <Cell className="bd-lib-row__added">
                <span className="bd-lib-skel bd-lib-skel--date" />
            </Cell>
            <Cell className="bd-lib-row__actions" />
        </Row>
    );
}

/** A phone's row while its game loads, in the size of the one that replaces it. */
export function PhoneRowPlaceholder({ index }: { index: number }) {
    return (
        <div className="bd-lib-skel-row">
            <span className="bd-lib-skel bd-lib-skel--cover" />
            <PlaceholderLines index={index} />
        </div>
    );
}

/**
 * A cover's place in the library's grid while its game loads: the cover, and the two lines the design draws for the
 * title and the line under it, in the height of a two-line title.
 */
export function CoverPlaceholder({ index }: { index: number }) {
    return (
        <div className="bd-lib-skel-card">
            <span className="bd-lib-skel bd-lib-skel--card-cover" />
            <span className="bd-lib-skel-card__text">
                <span
                    className="bd-lib-skel bd-lib-skel--card-title"
                    style={{ width: titleWidths[index % titleWidths.length] as string }}
                />
                <span
                    className="bd-lib-skel bd-lib-skel--meta"
                    style={{ width: metaWidths[index % metaWidths.length] as string }}
                />
            </span>
        </div>
    );
}

/** A phone's list while its games load: rows in the size of the ones that replace them. */
export function PhoneRowsSkeleton() {
    return (
        <div className="bd-lib-skeleton-rows" aria-hidden="true">
            {Array.from({ length: PLACEHOLDER_ROWS }, (_, index) => (
                // biome-ignore lint/suspicious/noArrayIndexKey: placeholders have no identity.
                <div key={index} className="bd-lib-skel-row">
                    <span className="bd-lib-skel bd-lib-skel--cover" />
                    <PlaceholderLines index={index} />
                </div>
            ))}
        </div>
    );
}
