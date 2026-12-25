// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameListLink, GameScreen, ImageSources } from "braindance";
import { Fragment, type ReactNode, useEffect, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { usePhoneLayout } from "../browse/PageParts";
import { statusIcons } from "../library/CardParts";
import { libraryStrings } from "../library/libraryStrings";
import { PickerHost, type PickerPart, type Standing, usePickerTarget } from "../library/PickerParts";
import { Icon, type IconName } from "../ui/Icon";
import { MoreToggle } from "./MoreToggle";

const words = libraryStrings.hero;

/** How many lists "On your lists" names before "+N more". */
const NAMED_LISTS = 2;

/**
 * The player's lists the game is on, under the row: the first two by name, each a link to its list, then "+N more",
 * which opens the rest in place, and "Show less", which closes them. The focus stays on the pill.
 */
function OnYourLists({ lists }: { lists: GameListLink[] }) {
    const [open, setOpen] = useState(false);
    const hidden = lists.length - NAMED_LISTS;
    const named = open || hidden <= 0 ? lists : lists.slice(0, NAMED_LISTS);
    return (
        <p className="bd-game-lists">
            {strings.game.onLists}{" "}
            {named.map((list, index) => (
                <Fragment key={list.id}>
                    <Link to={list.path}>{list.name}</Link>
                    {index < named.length - 1 && ", "}
                </Fragment>
            ))}
            {hidden > 0 && (
                <MoreToggle
                    hidden={hidden}
                    expanded={open}
                    label={words.moreLists(hidden)}
                    onToggle={() => setOpen(!open)}
                />
            )}
        </p>
    );
}

/**
 * Your row, under the editions: one white button that opens the status part of the collection picker, then tonal
 * pills for the wishlist, the lists part of the picker, and Share on a computer. Phones keep Share in the top bar.
 *
 * - Before a choice: "Add to collection", "Wishlist", "Add to list".
 * - On the wishlist: "On wishlist", "Add to list".
 * - In the collection: the status, "Add to list", and the lists the game is on.
 * - Signed out: the same pills lead to sign-in, with a line saying so.
 *
 * Each picker part hangs from the left edge of its button, and a press on the same button closes it. A guest's
 * pills never open a picker.
 */
export function GameRow({
    screen,
    name,
    image,
    share,
}: {
    screen: GameScreen;
    name: string;
    image: ImageSources | null | undefined;
    share?: ReactNode;
}) {
    const app = useApp();
    const phone = usePhoneLayout();
    const library = useObservable(screen.library);
    const lists = useObservable(screen.lists);
    const picker = usePickerTarget(screen.picker);
    const white = useRef<HTMLButtonElement>(null);
    const gameId = screen.libraryGameId;
    const kind = library.kind.name;
    const standing: Standing = kind === "InCollection" || kind === "OnWishlist" ? kind : "NotInLibrary";
    const status = kind === "InCollection" ? (library.status?.name ?? null) : null;
    const known = kind !== "Unknown" && kind !== "Failed" && kind !== "SignedOut";

    // The picker belongs to the edition and the account it opened for: another edition, or an end of the session,
    // closes it, so it never shows one game while the row shows another.
    const opened = picker.target;
    const closePicker = picker.close;
    useEffect(() => {
        if (opened && (opened.gameId !== gameId || !known)) closePicker();
    }, [opened, gameId, known, closePicker]);

    // A game put on the wishlist swaps the Wishlist pill for "On wishlist", which takes the focus the pill had.
    const wished = useRef(false);
    useEffect(() => {
        if (kind === "OnWishlist" && wished.current) white.current?.focus();
        wished.current = false;
    }, [kind]);

    const intent = picker.prefetch(gameId);
    const open = (opener: HTMLButtonElement, part: PickerPart) =>
        picker.toggle({
            gameId,
            name,
            opener,
            image,
            standing,
            status,
            part,
            align: "start",
            partInSheet: true,
            anchored: true,
            wishlistNote: part === "status",
        });
    const isOpen = (part: PickerPart) => opened?.part === part;

    if (kind === "Unknown") {
        return (
            <div className="bd-game-row" aria-hidden="true">
                <div className="bd-game-row__pills">
                    <span className="bd-skeleton bd-game-wait" />
                    <span className="bd-skeleton bd-game-wait bd-game-wait--short" />
                </div>
            </div>
        );
    }
    if (kind === "Failed") {
        return (
            <div className="bd-game-row">
                <div className="bd-game-row__pills">
                    <button type="button" className="bd-game-pill" onClick={() => screen.retryLibrary()}>
                        <Icon name="retry" size={18} strokeWidth={1.8} />
                        {strings.game.libraryUnavailable}
                    </button>
                </div>
            </div>
        );
    }
    const signIn = app.routes.signIn();
    const signedOut = kind === "SignedOut";
    const picked = kind === "InCollection" || kind === "OnWishlist";
    const statusLabel = status ? strings.libraryNotice.status[status] : strings.game.addToCollection;
    let whiteIcon: IconName = "plus";
    let whiteText: string = strings.game.addToCollection;
    let whiteName: string = words.chooseStatus;
    if (kind === "InCollection") {
        whiteIcon = status ? statusIcons[status] : "check";
        whiteText = statusLabel;
        whiteName = words.inCollection(statusLabel);
    } else if (kind === "OnWishlist") {
        whiteIcon = "heart";
        whiteText = strings.game.onWishlist;
        whiteName = words.onWishlistChange;
    }
    const whiteContent = (
        <>
            <Icon name={whiteIcon} size={18} strokeWidth={whiteIcon === "plus" ? 2 : 1.8} />
            <span>{whiteText}</span>
            <Icon name="chevronDown" size={16} strokeWidth={2} />
        </>
    );
    return (
        <div className="bd-game-row">
            <div className="bd-game-row__pills">
                {signedOut ? (
                    <Link to={signIn} className="bd-game-pill bd-game-pill--white">
                        {whiteContent}
                    </Link>
                ) : (
                    <button
                        ref={white}
                        type="button"
                        className="bd-game-pill bd-game-pill--white"
                        aria-label={whiteName}
                        aria-haspopup="dialog"
                        aria-expanded={isOpen("status")}
                        onClick={(event) => open(event.currentTarget, "status")}
                        {...intent}
                    >
                        {whiteContent}
                    </button>
                )}
                {!picked &&
                    (signedOut ? (
                        <Link to={signIn} className="bd-game-pill">
                            <Icon name="heart" size={16} strokeWidth={1.8} />
                            {strings.game.wishlist}
                        </Link>
                    ) : (
                        <button
                            type="button"
                            className="bd-game-pill"
                            aria-label={strings.game.addToWishlist}
                            aria-pressed={false}
                            onClick={() => {
                                wished.current = true;
                                screen.toggleWishlist();
                            }}
                        >
                            <Icon name="heart" size={16} strokeWidth={1.8} />
                            {strings.game.wishlist}
                        </button>
                    ))}
                {signedOut ? (
                    <Link to={signIn} className="bd-game-pill">
                        <Icon name="plus" size={18} strokeWidth={2} />
                        {words.addToList}
                    </Link>
                ) : (
                    <button
                        type="button"
                        className="bd-game-pill"
                        aria-haspopup="dialog"
                        aria-expanded={isOpen("lists")}
                        onClick={(event) => open(event.currentTarget, "lists")}
                        {...intent}
                    >
                        <Icon name="plus" size={18} strokeWidth={2} />
                        {words.addToList}
                    </button>
                )}
                {!phone && share}
            </div>
            {signedOut && (
                <p className="bd-game-note">
                    <Icon className="bd-game-note__icon" name="info" size={15} strokeWidth={1.8} />
                    <span>
                        {words.signedOut} <Link to={signIn}>{words.signIn}</Link> {words.signInTail}
                    </span>
                </p>
            )}
            {lists.length > 0 && !signedOut && <OnYourLists key={gameId} lists={lists} />}
            <PickerHost picker={screen.picker} commit={picker.commit} target={picker.target} onClose={picker.close} />
        </div>
    );
}
