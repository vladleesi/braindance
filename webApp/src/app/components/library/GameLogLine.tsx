// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { GameLogHolder } from "braindance";
import { type RefObject, Suspense, useEffect, useRef } from "react";
import { useObservable } from "../../bridge/useObservable";
import { retryableLazy } from "../../router/retryableLazy";
import { ErrorBoundary } from "../shell/ErrorBoundary";
import { useToast } from "../shell/Toast";
import { Icon } from "../ui/Icon";
import { gameLogStrings } from "./gameLogStrings";
import { LogIcon, type VerdictName } from "./logIcons";

const words = gameLogStrings;

// The editor is its own chunk, loaded when the pointer or the focus reaches the line, or else when it opens.
const logEditor = retryableLazy(() => import("./GameLogEditor"));

/**
 * The line of the player's row that sums up their log and opens the editor, only for a game in the collection, with the
 * editor itself and the "Saved" notice. [fallbackFocus] takes the focus when the line has gone, as after a removal. While
 * the game's details are on their way there is no line yet, and [expected] keeps its place.
 */
export function GameLogLine({
    holder,
    fallbackFocus,
    expected,
}: {
    holder: GameLogHolder;
    fallbackFocus: RefObject<HTMLElement | null>;
    expected: boolean;
}) {
    const line = useObservable(holder.line);
    const view = useObservable(holder.state);
    const toast = useToast();
    const button = useRef<HTMLButtonElement>(null);
    const announced = useRef(view.savedCount);

    useEffect(() => {
        if (view.kind !== "Closed") return;
        if (view.savedCount > announced.current) toast(words.saved, "check");
        announced.current = view.savedCount;
    }, [view.kind, view.savedCount, toast]);

    const parts = line
        ? [
              line.verdict ? words.verdicts[line.verdict as VerdictName] : null,
              line.hours ? words.hoursShort(line.hours) : null,
              line.platform,
          ].filter((part): part is string => !!part)
        : [];
    const summary = parts.join(" \u00B7 ");
    const prefetch = () => void logEditor.preload();
    // An editor whose code could not load closes, and the next press loads it again.
    const failed = () => {
        logEditor.retry();
        holder.discard();
        toast(words.notLoaded, "info");
    };
    return (
        <>
            {!line && expected && (
                <span className="bd-skeleton bd-log-line bd-log-line--place" aria-hidden="true">
                    {words.add}
                    <Icon name="plus" size={16} strokeWidth={1.8} />
                </span>
            )}
            {line && (
                <button
                    ref={button}
                    type="button"
                    className={parts.length > 0 ? "bd-log-line" : "bd-log-line bd-log-line--empty"}
                    aria-haspopup="dialog"
                    aria-label={parts.length > 0 ? words.edit(summary) : undefined}
                    onPointerEnter={prefetch}
                    onFocus={prefetch}
                    onClick={() => holder.open()}
                >
                    {line.verdict && <LogIcon name={line.verdict as VerdictName} size={18} />}
                    <span className="bd-log-line__text">
                        {parts.length === 0 && words.add}
                        {parts[0] && <strong>{parts[0]}</strong>}
                        {parts[1] && <span className="bd-log-line__more">{` \u00B7 ${parts[1]}`}</span>}
                    </span>
                    <Icon name={parts.length > 0 ? "edit" : "plus"} size={16} strokeWidth={1.8} />
                </button>
            )}
            {view.kind !== "Closed" && (
                <ErrorBoundary fallback={() => null} onError={failed}>
                    <Suspense fallback={null}>
                        {/* Read only here: a component that was read counts as drawn, and no longer loads ahead. */}
                        <logEditor.component holder={holder} opener={button.current} fallbackFocus={fallbackFocus} />
                    </Suspense>
                </ErrorBoundary>
            )}
        </>
    );
}
