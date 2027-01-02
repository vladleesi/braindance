// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportView } from "braindance";
import { useEffect, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { PageHeading } from "../../router/PageHeading";
import { Button, ButtonLink } from "../ui/Button";
import { Mascot } from "../ui/Mascot";
import { importStrings as words } from "./importStrings";

/** How often what was looked up is read out, at most. */
const SAY_EVERY_MS = 10_000;

/** The minutes the rest of a run will take, at the rate seen on this page, or null before there is a rate. */
function useMinutesLeft(asked: number, asks: number, running: boolean): number | null {
    const from = useRef<{ at: number; asked: number } | null>(null);
    const [minutes, setMinutes] = useState<number | null>(null);
    useEffect(() => {
        if (!running) {
            from.current = null;
            setMinutes(null);
            return;
        }
        // The first count seen, and any count that goes back, starts the measuring over.
        if (!from.current || asked <= from.current.asked) {
            from.current = { at: Date.now(), asked };
            return;
        }
        const perTitle = (Date.now() - from.current.at) / (asked - from.current.asked);
        setMinutes(Math.round((perTitle * (asks - asked)) / 60_000));
    }, [asked, asks, running]);
    return minutes;
}

/** How far the look-up is: the count, its bar, and now and then the count read out. */
export function LookUpProgress({ asked, asks }: { asked: number; asks: number }) {
    const minutes = useMinutesLeft(asked, asks, true);
    const progress = words.lookUp.progress(asked, asks);
    const latest = useRef(progress);
    latest.current = progress;
    const [spoken, setSpoken] = useState("");
    useEffect(() => {
        const timer = setInterval(() => setSpoken(latest.current), SAY_EVERY_MS);
        return () => clearInterval(timer);
    }, []);
    if (asks === 0) return null;
    return (
        <>
            <p>{progress}</p>
            <progress max={asks} value={asked} aria-label={words.lookUp.title} aria-valuetext={progress} />
            {minutes !== null && minutes > 0 && <p>{words.lookUp.minutesLeft(minutes)}</p>}
            <p className="bd-visually-hidden" role="status">
                {spoken}
            </p>
        </>
    );
}

/** Whether the time [at] has come. It is told as soon as it does. */
function useTimeCome(at: number | null | undefined): boolean {
    const [come, setCome] = useState<number | null>(null);
    useEffect(() => {
        if (at == null) return;
        const timer = setTimeout(() => setCome(at), Math.max(0, at - Date.now()));
        return () => clearTimeout(timer);
    }, [at]);
    return at != null && (come === at || Date.now() >= at);
}

/** Why the look-up stopped, in words, and whether it is something that broke. */
function stopWords(view: ImportView, limitOver: boolean): { title: string; body: string; broken: boolean } {
    switch (view.stop) {
        case "Connection":
            return navigator.onLine
                ? { title: words.connectionTitle, body: words.lookUp.droppedBody, broken: true }
                : { title: words.offline, body: words.lookUp.offlineBody, broken: true };
        case "DailyLimit":
            return limitOver
                ? { title: words.lookUp.dayOverTitle, body: words.lookUp.dayOverBody, broken: false }
                : { title: words.lookUp.dayTitle, body: words.lookUp.dayBody, broken: false };
        case "Player":
        case "SignedOut":
            return { title: words.lookUp.stoppedTitle, body: words.lookUp.stoppedBody(view.asked), broken: false };
        default:
            return { title: words.lookUp.otherTitle, body: words.lookUp.otherBody, broken: true };
    }
}

/** What a stopped look-up says, and for a day's limit when it goes on and whether that time has come. */
export function useStopWords(view: ImportView) {
    const dayLimit = view.stop === "DailyLimit";
    const limitOver = useTimeCome(dayLimit ? view.retryAt : null);
    const goesOn = dayLimit && !limitOver && view.retryAt != null ? words.lookUp.goOnAfter(view.retryAt) : null;
    return { ...stopWords(view, limitOver), goesOn, limitOver };
}

/** A look-up that lost the connection goes on by itself once the device has it again. */
export function useLookUpWhenOnline(holder: ImportHolder, stop: string | null | undefined) {
    useEffect(() => {
        if (stop !== "Connection") return;
        const goOn = () => holder.lookUpAgain();
        window.addEventListener("online", goOn);
        return () => window.removeEventListener("online", goOn);
    }, [holder, stop]);
}

/** Step 3, the first part: the titles being looked up, or why that stopped. */
export function ImportLookUp({
    holder,
    view,
    onLeave,
}: {
    holder: ImportHolder;
    view: ImportView;
    onLeave: () => void;
}) {
    const app = useApp();
    const stopped = !view.looking && view.stop != null;
    useLookUpWhenOnline(holder, view.stop);
    const { title, body, broken, goesOn, limitOver } = useStopWords(view);
    const ways = useRef<HTMLDivElement>(null);

    // What stopped it, and the ways on, come where the player was not looking.
    useEffect(() => {
        if (stopped) ways.current?.scrollIntoView?.({ block: "nearest" });
    }, [stopped]);

    if (!stopped) {
        return (
            <div className="bd-import-card">
                <Mascot pose="still" size={112} />
                <PageHeading className="bd-import-card__title">
                    {view.waiting ? words.lookUp.waitingTitle : words.lookUp.title}
                </PageHeading>
                {view.waiting && <p>{words.lookUp.waitingBody}</p>}
                <LookUpProgress asked={view.asked} asks={view.asks} />
                <p>{words.lookUp.keepOpen}</p>
                <div className="bd-import-card__actions">
                    <Button onClick={() => holder.stopLookUp()}>{words.lookUp.stop}</Button>
                </div>
            </div>
        );
    }

    const dayLimit = view.stop === "DailyLimit";
    return (
        <div className="bd-import-card">
            {broken && <Mascot pose="error" size={112} />}
            <PageHeading className="bd-import-card__title">{title}</PageHeading>
            <div role="alert">
                <p>{body}</p>
                {goesOn && <p>{goesOn}</p>}
            </div>
            <div ref={ways} className="bd-import-card__actions">
                {dayLimit ? (
                    <>
                        {limitOver ? (
                            <Button variant="primary" onClick={() => holder.lookUpAgain()}>
                                {words.lookUp.goOn}
                            </Button>
                        ) : (
                            <ButtonLink to={app.routes.library()} variant="primary">
                                {words.goToLibrary}
                            </ButtonLink>
                        )}
                        <Button onClick={() => holder.next()}>{words.lookUp.useFound}</Button>
                    </>
                ) : (
                    <>
                        <Button variant="primary" onClick={() => holder.lookUpAgain()}>
                            {broken ? words.tryAgain : words.lookUp.goOn}
                        </Button>
                        <Button onClick={onLeave}>{words.leave}</Button>
                    </>
                )}
            </div>
        </div>
    );
}
