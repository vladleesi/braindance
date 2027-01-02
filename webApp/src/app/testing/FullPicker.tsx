// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { render } from "@testing-library/react";
import type { GameScreen } from "braindance";
import { AppProvider } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { PickerHost, type Standing, usePickerTarget } from "../components/library/PickerParts";
import { ToastProvider } from "../components/shell/Toast";
import { EntryProvider, RouterProvider } from "../router/RouterContext";
import { Router } from "../router/router";
import type { FakeApp } from "./fakes";

/**
 * The whole picker, which a library card opens, on a button named "Add to collection" for the game of a fake game
 * screen. The game page's buttons open its parts, so the tests of the whole picker open it from here.
 */
function FullPickerButton({ screen: game }: { screen: GameScreen }) {
    const library = useObservable(game.library);
    const picker = usePickerTarget(game.picker);
    const kind = library.kind.name;
    const standing: Standing = kind === "InCollection" || kind === "OnWishlist" ? kind : "NotInLibrary";
    return (
        <>
            <button
                type="button"
                aria-haspopup="dialog"
                onClick={(event) =>
                    picker.open({
                        gameId: game.libraryGameId,
                        name: "Hades",
                        opener: event.currentTarget,
                        standing,
                        status: kind === "InCollection" ? (library.status?.name ?? null) : null,
                    })
                }
            >
                Add to collection
            </button>
            <PickerHost picker={game.picker} commit={picker.commit} target={picker.target} onClose={picker.close} />
        </>
    );
}

/** Renders the whole picker's button for game 42 of [fake], and returns the render result. */
export function renderFullPicker(fake: FakeApp) {
    const game = fake.app.openGame(42);
    const router = new Router(fake.app.routes, window, "/", null);
    return render(
        <AppProvider app={fake.app}>
            <RouterProvider router={router}>
                <ToastProvider>
                    <EntryProvider entryKey={1}>
                        <FullPickerButton screen={game} />
                    </EntryProvider>
                </ToastProvider>
            </RouterProvider>
        </AppProvider>,
    );
}
