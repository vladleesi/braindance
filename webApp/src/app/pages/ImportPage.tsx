// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder, ImportView } from "braindance";
import { type RefObject, useEffect, useRef, useState } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { usePhoneLayout } from "../components/browse/PageParts";
import { FileHelp, FilePick } from "../components/import/FilePick";
import { fileStrings } from "../components/import/fileStrings";
import { GamePicker } from "../components/import/GamePicker";
import { ImportDone } from "../components/import/ImportDone";
import { ImportLookUp } from "../components/import/ImportLookUp";
import { ImportMatch } from "../components/import/ImportMatch";
import { ImportQuestions } from "../components/import/ImportQuestions";
import { ImportReview } from "../components/import/ImportReview";
import { ImportSaving, ImportStopped } from "../components/import/ImportSaving";
import { ImportSteps } from "../components/import/ImportSteps";
import { ImportUndo, undoPhase } from "../components/import/ImportUndo";
import { importStrings as words } from "../components/import/importStrings";
import { type ListDraft, listDraft } from "../components/import/listDraft";
import { PasteList } from "../components/import/PasteList";
import { PlatformList } from "../components/import/PlatformList";
import { Question } from "../components/import/Question";
import { RecentImports } from "../components/import/RecentImports";
import { WhereQuestion } from "../components/import/WhereQuestion";
import { EmptyBlock } from "../components/library/EmptyBlock";
import { ButtonLink, IconButton } from "../components/ui/Button";
import { Loader } from "../components/ui/Loader";
import { RunningHead } from "../components/ui/RunningHead";
import { PageHeading } from "../router/PageHeading";
import { useCloseOnBack, useRouter } from "../router/RouterContext";
import { usePageTitle } from "../router/title";
import "../components/import/import.css";

const guarded = new WeakSet<ImportHolder>();

/**
 * Has the browser ask before the tab closes while the import has something to lose, wherever in the app the player is
 * by then. The listener is there only that long, so the browser keeps its back and forward cache the rest of the time.
 */
function warnBeforeClosing(holder: ImportHolder) {
    if (guarded.has(holder)) return;
    guarded.add(holder);
    const ask = (event: BeforeUnloadEvent) => {
        if (holder.warnsBeforeClosing()) event.preventDefault();
    };
    const follow = () => {
        if (holder.warnsBeforeClosing()) window.addEventListener("beforeunload", ask);
        else window.removeEventListener("beforeunload", ask);
    };
    holder.state.subscribe(follow);
    follow();
}

/** Takes the browser's Back while a step has a step before it. */
function BackStep({ onBack }: { onBack: () => void }) {
    useCloseOnBack(onBack);
    return null;
}

/** Moves focus to the new step's heading, at the top of the page. */
function useStepFocus(content: RefObject<HTMLDivElement | null>, screen: string) {
    const shown = useRef(screen);
    useEffect(() => {
        if (shown.current === screen) return;
        shown.current = screen;
        window.scrollTo(0, 0);
        content.current?.querySelector<HTMLElement>("h1")?.focus({ preventScroll: true });
    }, [content, screen]);
}

/** What the page holds beside the picks: a chosen file, typed text, or neither. */
type Held = "file" | "list" | null;

/** What a switched off import says, with how far a run got and that the picks are still there. */
function closedBody(view: ImportView, holds: Held): string {
    const stopped = view.step === "Stopped" && view.saved + view.unsureCount > 0;
    const listKept = holds === "file" ? fileStrings.listKept : holds === "list" ? words.listKept : "";
    const kept = view.picks.length > 0 ? words.picksKept : listKept;
    return [words.closedBody, stopped ? words.closedSaved(view) : "", kept].filter(Boolean).join(" ");
}

/** The screen for a visitor the import cannot go on for now, or nothing while it can. */
function Gate({ holder, view, holds }: { holder: ImportHolder; view: ImportView; holds: Held }) {
    const app = useApp();
    if (view.gate === "Loading") return <Loader label={words.title} />;
    const signIn = (
        <ButtonLink to={app.routes.signIn()} variant="primary" size="lg">
            {words.signIn}
        </ButtonLink>
    );
    // A finished import saves nothing more: what a stop gave up is not offered again.
    const unanswered = view.step === "Done" ? 0 : view.total - view.saved;
    const unsavedHeld = holds === "file" ? fileStrings.signedOutList : words.signedOutList;
    const unsaved = view.step === "Done" ? words.signedOutStopped : holds ? unsavedHeld : words.signedOutUnsaved;
    const [title, body] =
        view.gate === "Guest"
            ? [words.guestTitle, words.guestBody]
            : view.gate === "SignedOut"
              ? [
                    words.signedOutTitle,
                    view.saved + view.unsureCount === 0 ? unsaved : words.signedOutSaved(view, unanswered),
                ]
              : [words.closedTitle, closedBody(view, holds)];
    return (
        <>
            <PageHeading className="bd-title">{words.title}</PageHeading>
            <EmptyBlock
                title={title ?? ""}
                titleId="bd-import-gate"
                icon={view.gate === "Closed" ? "pause" : "user"}
                actions={
                    view.gate === "Closed" ? (
                        <ButtonLink to={app.routes.library()} variant="primary" size="lg">
                            {words.backToLibrary}
                        </ButtonLink>
                    ) : (
                        signIn
                    )
                }
            >
                {body}
            </EmptyBlock>
            {view.gate === "Closed" && <RecentImports holder={holder} view={view} />}
        </>
    );
}

const heldBy = ({ file, text }: ListDraft): Held => (file ? "file" : text.trim() !== "" ? "list" : null);

/** `/library/import`: adding many games at once. Kotlin holds the draft and saves it; the page shows its steps. */
export default function ImportPage() {
    const app = useApp();
    const router = useRouter();
    const holder = app.gameImport;
    const view = useObservable(holder.state);
    const phone = usePhoneLayout();
    const content = useRef<HTMLDivElement>(null);
    const step = view.step;
    const undo = view.undo;
    // A run, a result or an undo stays on screen when imports close meanwhile.
    const stays = step === "Saving" || step === "Done" || undo != null;
    const gate = view.gate === "Closed" && stays ? null : view.gate;
    const screenName = gate ?? (undo ? `Undo ${undoPhase(undo)}` : step);
    const saving = step === "Saving";
    // The screen a question was asked on: it asks about that screen only, and goes when the page moves on.
    const [askedOn, setAskedOn] = useState<string | null>(null);
    if (askedOn !== null && askedOn !== screenName) setAskedOn(null);
    const ask = () => setAskedOn(screenName);
    const closeQuestion = () => setAskedOn(null);
    const picked = view.picks.length > 0;
    usePageTitle(words.title);
    useEffect(() => {
        holder.show();
        warnBeforeClosing(holder);
        return () => {
            holder.leftUndo();
            holder.leftDone();
        };
    }, [holder]);
    useStepFocus(content, screenName);

    const leave = () => {
        holder.leave();
        router.navigate(app.routes.library());
    };
    const askToLeave = () => (saving || picked || holder.warnsBeforeClosing() ? ask() : leave());
    const back = () => {
        if (saving || (step === "Pick" && picked)) ask();
        else holder.back();
    };
    const hasStepBefore = ["Pick", "File", "Paste", "Questions", "LookingUp", "Match", "Where", "Review"].includes(
        step,
    );
    const holdsBack = gate === null && !undo && (hasStepBefore || saving);
    const hasLeave = step !== "Done" && step !== "Stopped" && (step !== "Platform" || picked);

    const screen = () => {
        switch (step) {
            case "Platform":
                return (
                    <>
                        <RecentImports holder={holder} view={view} />
                        <PlatformList holder={holder} canMatch={view.canMatch} />
                    </>
                );
            case "Pick":
                return <GamePicker holder={holder} view={view} />;
            case "File":
                return <FilePick holder={holder} phone={phone} />;
            case "Paste":
                return <PasteList holder={holder} />;
            case "Questions":
                return <ImportQuestions holder={holder} />;
            case "LookingUp":
                return <ImportLookUp holder={holder} view={view} onLeave={askToLeave} />;
            case "Match":
                return <ImportMatch holder={holder} view={view} />;
            case "Where":
                return <WhereQuestion holder={holder} view={view} />;
            case "Review":
                return <ImportReview holder={holder} view={view} />;
            case "Saving":
                return <ImportSaving view={view} />;
            case "Stopped":
                return <ImportStopped holder={holder} view={view} onLeave={askToLeave} />;
            default:
                return <ImportDone holder={holder} view={view} />;
        }
    };

    return (
        <div className="bd-page bd-import">
            {holdsBack && <BackStep onBack={back} />}
            {phone && (
                <div className="bd-page-bar">
                    {step !== "Done" && !undo?.running && (
                        <IconButton
                            icon="chevronLeft"
                            label={words.back}
                            tone="filled"
                            iconStrokeWidth={2}
                            onClick={() => (holdsBack ? back() : router.navigate(app.routes.library()))}
                        />
                    )}
                    {gate === null && <span className="bd-page-bar__title">{words.title}</span>}
                </div>
            )}
            <RunningHead kicker={words.kicker} />
            <div ref={content} className={gate === null && !undo ? "bd-import__layout" : "bd-import__content"}>
                {gate === null && undo ? (
                    <ImportUndo holder={holder} view={view} undo={undo} />
                ) : gate === null ? (
                    <>
                        <div className="bd-import__side">
                            {!phone && <p className="bd-title">{words.title}</p>}
                            <ImportSteps step={step} phone={phone} />
                            {!phone && hasLeave && (
                                <button type="button" className="bd-import-link" onClick={askToLeave}>
                                    {words.leave}
                                </button>
                            )}
                        </div>
                        <div className="bd-import__content">{screen()}</div>
                        {step === "Platform" && (
                            <aside className="bd-import__promises">
                                {words.promises.map((promise) => (
                                    <div key={promise.title}>
                                        <h2>{promise.title}</h2>
                                        <p>{promise.body}</p>
                                    </div>
                                ))}
                            </aside>
                        )}
                        {step === "File" && <FileHelp />}
                    </>
                ) : (
                    <Gate holder={holder} view={view} holds={heldBy(listDraft(holder))} />
                )}
            </div>
            {askedOn === screenName &&
                (saving ? (
                    <Question
                        title={words.stopTitle}
                        body={words.stopBody}
                        confirm={words.stopConfirm}
                        onClose={closeQuestion}
                        onConfirm={() => {
                            closeQuestion();
                            holder.stop();
                        }}
                    />
                ) : (
                    <Question
                        title={words.leaveTitle}
                        body={words.leaveBody}
                        confirm={words.leaveConfirm}
                        onClose={closeQuestion}
                        onConfirm={() => {
                            closeQuestion();
                            leave();
                        }}
                    />
                ))}
        </div>
    );
}
