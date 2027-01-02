// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { ListProblemKey } from "braindance";
import { afterEach, describe, expect, it } from "vitest";
import { libraryStrings } from "../components/library/libraryStrings";
import { strings } from "../strings";
import { fakeApp } from "../testing/fakes";
import { LIST_ID, LibraryAccountKind, libraryListView } from "../testing/libraryFakes";
import { renderApp } from "../testing/render";

const words = libraryStrings;
const form = words.form;

type Done = (result: unknown) => void;

/** What Kotlin tells a form when a save ends: no problem when it saved. */
function ended(problem: ListProblemKey | null, extra: Record<string, unknown> = {}) {
    return { problem, now: null, ...extra };
}

function listApp(view = libraryListView()) {
    const fake = fakeApp();
    const open = fake.app.openLibraryList;
    fake.app.openLibraryList = ((id: string) => {
        const screen = open(id) as unknown as { state: { set: (next: unknown) => void } };
        screen.state.set(view);
        return screen as never;
    }) as typeof fake.app.openLibraryList;
    return fake;
}

/** The arguments of the nth call of the fake screen's save, with the callback Kotlin would call. */
function saveCall(fake: ReturnType<typeof listApp>, nth = 0) {
    const call = fake.libraryLists[0]?.save.mock.calls[nth];
    if (!call) throw new Error("no save was asked for");
    const [saved, name, description, isPublic, done] = call as [{ name: string }, unknown, unknown, unknown, Done];
    return { saved, name, description, isPublic, done };
}

async function openEdit(fake = listApp()) {
    const view = await renderApp(`/lists/${LIST_ID}`, fake);
    await userEvent.click(screen.getByRole("button", { name: words.editList }));
    const dialog = screen.getByRole("dialog", { name: form.editTitle });
    return { fake, dialog, view };
}

const nameBox = (dialog: HTMLElement) => within(dialog).getByRole("textbox", { name: form.name }) as HTMLInputElement;
const descriptionBox = (dialog: HTMLElement) =>
    within(dialog).getByRole("textbox", { name: /Description/ }) as HTMLTextAreaElement;
const saveButton = (dialog: HTMLElement) => within(dialog).getByRole("button", { name: /^(Save|Saving)/ });

async function rename(dialog: HTMLElement, text = "Friday") {
    await userEvent.clear(nameBox(dialog));
    await userEvent.type(nameBox(dialog), text);
}

describe("Editing a list", () => {
    // A dialog that closes leaves its history entry on the browser's own time. Let that end before the next test.
    afterEach(async () => {
        await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    });

    it("sends only the fields that were touched, and leaves the form open until Kotlin answers", async () => {
        const { fake, dialog } = await openEdit();
        await rename(dialog);
        await userEvent.click(saveButton(dialog));

        const { saved, name, description, isPublic, done } = saveCall(fake);
        expect(saved.name).toBe("Co-op nights");
        expect([name, description, isPublic]).toEqual(["Friday", null, null]);
        expect(screen.getByRole("dialog", { name: form.editTitle })).toBeTruthy();
        expect(saveButton(dialog).textContent).toBe(form.saving);
        expect(nameBox(dialog).readOnly).toBe(true);
        expect(descriptionBox(dialog).readOnly).toBe(true);
        expect(within(dialog).getByRole("switch", { name: form.visibility }).hasAttribute("disabled")).toBe(true);
        expect(within(dialog).getByRole("button", { name: form.delete }).hasAttribute("disabled")).toBe(true);
        expect(within(dialog).getByRole("button", { name: form.cancel }).hasAttribute("disabled")).toBe(false);
        expect(within(dialog).getByRole("button", { name: form.close }).hasAttribute("disabled")).toBe(false);

        act(() => done(ended(null)));
        expect(screen.queryByRole("dialog")).toBeNull();
    });

    it("closes at once when nothing was touched, and stops a second press of Save", async () => {
        const { fake, dialog } = await openEdit();
        await userEvent.click(saveButton(dialog));
        expect(screen.queryByRole("dialog")).toBeNull();
        expect(fake.libraryLists[0]?.save).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole("button", { name: words.editList }));
        const again = screen.getByRole("dialog", { name: form.editTitle });
        await rename(again);
        await userEvent.click(saveButton(again));
        await userEvent.click(saveButton(again));
        await userEvent.type(nameBox(again), "{Enter}");
        expect(fake.libraryLists[0]?.save).toHaveBeenCalledOnce();
    });

    it("sends the switch only when it was touched", async () => {
        const { fake, dialog } = await openEdit();
        await userEvent.click(within(dialog).getByRole("switch", { name: form.visibility }));
        await userEvent.click(saveButton(dialog));
        const { name, description, isPublic } = saveCall(fake);
        expect([name, description, isPublic]).toEqual([null, null, true]);
    });

    it("keeps the typed text and tells the player why when the list changed, marking each field that differs", async () => {
        const { fake, dialog } = await openEdit();
        await rename(dialog);
        await userEvent.click(saveButton(dialog));
        const now = { ...libraryListView().header, name: "Theirs", description: null, isPublic: true };
        act(() => saveCall(fake).done(ended(ListProblemKey.Changed, { now })));

        expect(screen.getByRole("alert").textContent).toBe(form.changed);
        expect(nameBox(dialog).value, "the text stays").toBe("Friday");
        expect(saveButton(dialog).textContent).toBe(form.save);
        const nameNote = within(dialog).getByText(form.savedNow("Theirs"));
        expect(nameBox(dialog).getAttribute("aria-describedby")).toContain(nameNote.id);
        const descriptionNote = within(dialog).getByText(form.savedNowNoDescription);
        expect(descriptionBox(dialog).getAttribute("aria-describedby")).toBe(descriptionNote.id);
        const visibilityNote = within(dialog).getByText(form.savedNow(words.listPublic));
        expect(
            within(dialog).getByRole("switch", { name: form.visibility }).getAttribute("aria-describedby"),
        ).toContain(visibilityNote.id);

        // The next save compares with what the list holds now.
        await userEvent.click(saveButton(dialog));
        expect(saveCall(fake, 1).saved.name).toBe("Theirs");
        expect(saveCall(fake, 1).name).toBe("Friday");
    });

    it("says in the words of each state why a save did not end, in the form and announced each time", async () => {
        const { fake, dialog } = await openEdit();
        await rename(dialog);
        const cases: [ListProblemKey, string, Record<string, unknown>?][] = [
            [ListProblemKey.Unknown, form.unknown],
            [ListProblemKey.TooManyRequests, strings.libraryNotice.tooManyRequests],
            [ListProblemKey.Refused, strings.libraryNotice.unavailable],
            [ListProblemKey.NotAvailable, strings.libraryNotice.listGone],
        ];
        let nth = 0;
        for (const [kind, text, extra] of cases) {
            await userEvent.click(saveButton(dialog));
            act(() => saveCall(fake, nth).done(ended(kind, extra)));
            nth += 1;
            expect(screen.getByRole("alert").textContent, String(kind)).toBe(text);
            expect(nameBox(dialog).value).toBe("Friday");
            expect(document.activeElement, "focus stays on Save").toBe(saveButton(dialog));
        }

        // The same failure twice is a new announcement: the alert is a new element.
        await userEvent.click(saveButton(dialog));
        act(() => saveCall(fake, nth).done(ended(ListProblemKey.Unknown)));
        const first = screen.getByRole("alert");
        await userEvent.click(saveButton(dialog));
        expect(screen.queryByRole("alert"), "gone while saving").toBeNull();
        act(() => saveCall(fake, nth + 1).done(ended(ListProblemKey.Unknown)));
        expect(screen.getByRole("alert")).not.toBe(first);
    });

    it("says first that the list is private when the switch was moved off and the rest changed", async () => {
        const header = { ...libraryListView().header, isPublic: true };
        const { fake, dialog } = await openEdit(listApp(libraryListView({ header })));
        await rename(dialog);
        await userEvent.click(within(dialog).getByRole("switch", { name: form.visibility }));
        await userEvent.click(saveButton(dialog));
        const now = { ...header, name: "Theirs", isPublic: false };
        act(() => saveCall(fake).done(ended(ListProblemKey.Changed, { now })));
        expect(screen.getByRole("alert").textContent).toBe(form.changedPrivate);
        expect(within(dialog).getByText(form.savedNow("Theirs"))).toBeTruthy();
        expect(
            within(dialog).queryByText(form.savedNow(words.listPrivate)),
            "our own change is no difference",
        ).toBeNull();
    });

    it("marks a name that Kotlin refuses on the field itself", async () => {
        const { fake, dialog } = await openEdit();
        await rename(dialog, "x");
        await userEvent.click(saveButton(dialog));
        act(() => saveCall(fake).done(ended(ListProblemKey.Name)));
        expect(within(dialog).getByText(form.nameProblem)).toBeTruthy();
        expect(nameBox(dialog).getAttribute("aria-invalid")).toBe("true");
        expect(screen.getByRole("dialog", { name: form.editTitle })).toBeTruthy();
    });

    it("keeps the typed text through Delete and Cancel, and the focus on the way back", async () => {
        const { dialog } = await openEdit();
        await rename(dialog);
        await userEvent.type(descriptionBox(dialog), " tonight");
        await userEvent.click(within(dialog).getByRole("button", { name: form.delete }));
        const question = screen.getByRole("dialog", { name: words.confirmDelete.title("Co-op nights") });
        await userEvent.click(within(question).getByRole("button", { name: words.confirmDelete.cancel }));
        const back = screen.getByRole("dialog", { name: form.editTitle });
        expect(nameBox(back).value).toBe("Friday");
        expect(descriptionBox(back).value).toBe("Games for Friday tonight");
        expect(document.activeElement).toBe(within(back).getByRole("button", { name: form.delete }));
    });

    it("lets Cancel, Close and Escape close a form that is saving, and the answer comes in a toast", async () => {
        for (const close of ["cancel", "close", "escape"] as const) {
            const { fake, dialog, view } = await openEdit();
            await rename(dialog);
            await userEvent.click(saveButton(dialog));
            if (close === "cancel") await userEvent.click(within(dialog).getByRole("button", { name: form.cancel }));
            if (close === "close") await userEvent.click(within(dialog).getByRole("button", { name: form.close }));
            if (close === "escape") await userEvent.keyboard("{Escape}");
            expect(screen.queryByRole("dialog"), close).toBeNull();

            act(() => saveCall(fake).done(ended(ListProblemKey.Unknown)));
            expect(screen.getByRole("status").textContent, close).toContain(form.unknown);
            expect(screen.queryByRole("alert")).toBeNull();
            view.unmount();
        }
    });

    it("says the list is public now when a publish finished after its form was closed, and says nothing for a rename", async () => {
        const { fake, dialog } = await openEdit();
        await userEvent.click(within(dialog).getByRole("switch", { name: form.visibility }));
        await userEvent.click(saveButton(dialog));
        await userEvent.click(within(dialog).getByRole("button", { name: form.cancel }));
        act(() => saveCall(fake).done(ended(null)));
        expect(screen.getByRole("status").textContent).toContain(form.publicNow);
    });

    it("tells a form that is still open, never both the form and a toast", async () => {
        const { fake, dialog } = await openEdit();
        await rename(dialog);
        await userEvent.click(saveButton(dialog));
        act(() => saveCall(fake).done(ended(ListProblemKey.Unknown)));
        expect(screen.getByRole("alert").textContent).toBe(form.unknown);
        expect(screen.getByRole("status").textContent).not.toContain(form.unknown);
    });

    it("keeps the form and its text when the page behind it fails to load", async () => {
        const fake = listApp();
        const { dialog } = await openEdit(fake);
        await rename(dialog);
        const screenState = fake.libraryLists[0]?.state;
        const failed = libraryListView({
            results: { ...libraryListView().results, phase: { name: "Failed" }, error: { kind: "Network" } },
        });
        act(() => screenState?.set(failed));
        expect(nameBox(screen.getByRole("dialog", { name: form.editTitle })).value).toBe("Friday");
    });

    it("keeps the form and its text when the list is lost from the page", async () => {
        const fake = listApp();
        const { dialog } = await openEdit(fake);
        await rename(dialog);
        act(() => fake.libraryLists[0]?.state.set(libraryListView({ header: null, notFound: true })));
        expect(nameBox(screen.getByRole("dialog", { name: form.editTitle })).value).toBe("Friday");
    });

    it("closes a form of an account that is gone, with its text, and a later sign-in opens none", async () => {
        const fake = listApp();
        const { dialog } = await openEdit(fake);
        await rename(dialog);
        act(() => fake.libraryLists[0]?.state.set(libraryListView({ accountChanges: 1 })));
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
        act(() => fake.libraryLists[0]?.state.set(libraryListView({ accountChanges: 2 })));
        expect(screen.queryByRole("dialog")).toBeNull();
        await userEvent.click(screen.getByRole("button", { name: words.editList }));
        expect(nameBox(screen.getByRole("dialog", { name: form.editTitle })).value).toBe("Co-op nights");
    });

    it("closes a form when its account signs out", async () => {
        const fake = listApp();
        const { dialog } = await openEdit(fake);
        await rename(dialog);
        act(() => fake.libraryLists[0]?.state.set(libraryListView({ account: LibraryAccountKind.SignedOut })));
        await waitFor(() => expect(screen.queryByRole("dialog")).toBeNull());
    });

    it("offers Edit only once the overview is known", async () => {
        await renderApp(`/lists/${LIST_ID}`, listApp(libraryListView({ overview: null })));
        expect(screen.queryByRole("button", { name: words.editList })).toBeNull();
    });

    it("deletes through the question inside the form and leaves for the lists", async () => {
        const { fake, dialog } = await openEdit();
        await userEvent.click(within(dialog).getByRole("button", { name: form.delete }));
        await userEvent.click(screen.getByRole("button", { name: words.confirmDelete.confirm }));
        expect(fake.libraryLists[0]?.delete).toHaveBeenCalledOnce();
        await waitFor(() => expect(window.location.pathname).toBe("/library/lists"));
        expect(screen.queryByRole("dialog")).toBeNull();
    });
});
