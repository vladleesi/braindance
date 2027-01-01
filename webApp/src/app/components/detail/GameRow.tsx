// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameListLink, GameScreen, ImageSources } from "braindance";
import { Fragment, type ReactNode, useEffect, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { strings } from "../../strings";
import { usePhoneLayout } from "../browse/PageParts";
import { statusIcons } from "../library/CardParts";
import { GameLogLine } from "../library/GameLogLine";
import { libraryStrings } from "../library/libraryStrings";
import { PickerHost, type PickerPart, type Standing, usePickerTarget } from "../library/PickerParts";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { gameStrings } from "./detailStrings";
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
            {gameStrings.onLists}{" "}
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
 * - Before a choice and on the wishlist: the sliced "Add to collection", the Wishlist pill, "Add to list". The Wishlist
 *   pill is one button in both states and toggles in place: an outline heart and "Wishlist", or a pink heart and
 *   "On wishlist", pressed.
 * - In the collection: the status in the white button, plain, "Add to list", the line of the player's log, and the
 *   lists the game is on. There is no Wishlist pill.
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
    const page = useObservable(screen.state);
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

    // A game that enters the collection takes the Wishlist pill away. If the pill had the focus, the white button
    // takes it, so a keyboard user is not dropped to the page. The pill is still there when Kotlin announces the
    // change, which is before the page draws it, so that is where its focus is read. Focus anywhere else stays, and so
    // does a pill that goes for another reason, such as the end of the session.
    const wishlist = useRef<HTMLButtonElement>(null);
    const wishlistHadFocus = useRef(false);
    useEffect(
        () =>
            screen.library.subscribe(() => {
                wishlistHadFocus.current = !!wishlist.current && document.activeElement === wishlist.current;
            }),
        [screen.library],
    );
    useEffect(() => {
        if (kind === "InCollection" && wishlistHadFocus.current && document.activeElement === document.body) {
            white.current?.focus();
        }
        wishlistHadFocus.current = false;
    }, [kind]);

    // Another tab or device may have changed the game while this one was hidden, so the standing is read again on
    // return. Kotlin reads a game at most once a minute and a guest has nothing to read.
    const collectionPicker = screen.picker;
    useEffect(() => {
        const onVisible = () => {
            if (document.visibilityState === "visible") collectionPicker.prefetch(gameId);
        };
        document.addEventListener("visibilitychange", onVisible);
        return () => document.removeEventListener("visibilitychange", onVisible);
    }, [collectionPicker, gameId]);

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
                        {gameStrings.libraryUnavailable}
                    </button>
                </div>
            </div>
        );
    }
    const signIn = app.routes.signIn();
    const signedOut = kind === "SignedOut";
    const inCollection = kind === "InCollection";
    const statusLabel = status ? strings.libraryNotice.status[status] : gameStrings.addToCollection;
    // Only a choice not yet made is sliced. A state is never, and being on the wishlist is not a choice of status.
    let choiceIcon: IconName = "plus";
    let choiceText: string = gameStrings.addToCollection;
    let choiceName: string = words.chooseStatus;
    if (inCollection) {
        choiceIcon = status ? statusIcons[status] : "check";
        choiceText = statusLabel;
        choiceName = words.inCollection(statusLabel);
    }
    const choiceClass = classes("bd-game-pill", "bd-game-pill--inverse", !inCollection && "bd-game-pill--add");
    const wished = kind === "OnWishlist";
    const choiceContent = (
        <>
            <Icon name={choiceIcon} size={18} strokeWidth={choiceIcon === "plus" ? 2 : 1.8} />
            <span>{choiceText}</span>
            <Icon name="chevronDown" size={16} strokeWidth={2} />
        </>
    );
    return (
        <div className="bd-game-row">
            <div className="bd-game-row__pills">
                {signedOut ? (
                    <Link to={signIn} className={choiceClass}>
                        {choiceContent}
                    </Link>
                ) : (
                    <button
                        ref={white}
                        type="button"
                        className={choiceClass}
                        aria-label={choiceName}
                        aria-haspopup="dialog"
                        aria-expanded={isOpen("status")}
                        onClick={(event) => open(event.currentTarget, "status")}
                        {...intent}
                    >
                        {choiceContent}
                    </button>
                )}
                {!inCollection &&
                    (signedOut ? (
                        <Link to={signIn} className="bd-game-pill bd-game-pill--wish">
                            <Icon name="heart" size={16} strokeWidth={2} />
                            {gameStrings.wishlist}
                        </Link>
                    ) : (
                        <button
                            ref={wishlist}
                            type="button"
                            className="bd-game-pill bd-game-pill--wish"
                            // The visible words name it when it is on, so speech control can say them. Off, "Wishlist"
                            // is part of the longer name.
                            aria-label={wished ? undefined : gameStrings.addToWishlist}
                            aria-pressed={wished}
                            onClick={() => screen.toggleWishlist()}
                            {...intent}
                        >
                            <Icon name="heart" size={16} strokeWidth={2} />
                            {wished ? gameStrings.onWishlist : gameStrings.wishlist}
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
                <GameLogLine
                    holder={screen.log}
                    fallbackFocus={white}
                    expected={inCollection && (page.phase.name === "Loading" || page.switchingVersion)}
                />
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
