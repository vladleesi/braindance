// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { DetailPhase } from "braindance";
import { type FakeApp, fakeApp, gamePage, gameView } from "./fakes";
import { type GameLibraryKind, gameLibraryView } from "./libraryFakes";

/** A started app whose game 42 is a loaded Hades page in the library state [kind], with [status] when it has one. */
export function gameApp(kind: GameLibraryKind, status: string | null = null): FakeApp {
    const fake = fakeApp();
    const open = fake.app.openGame;
    fake.app.openGame = ((id: number) => {
        const screen = open(id) as unknown as FakeApp["games"][number];
        screen.state.set(gameView(DetailPhase.Ready, gamePage("Hades")));
        screen.library.set(gameLibraryView(kind, status));
        return screen as never;
    }) as typeof fake.app.openGame;
    return fake;
}
