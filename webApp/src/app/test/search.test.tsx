// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { fireEvent, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { strings } from "../strings";
import { fakeApp } from "../testing/fakes";
import { renderApp } from "../testing/render";

function searchBox(): HTMLInputElement {
    return screen.getByRole("searchbox", { name: strings.searchPlaceholder }) as HTMLInputElement;
}

describe("Header search", () => {
    it("takes focus on / when no field has focus", async () => {
        await renderApp("/");
        await userEvent.keyboard("/");
        expect(document.activeElement).toBe(searchBox());
        expect(searchBox().value).toBe("");
    });

    it("leaves / to the field someone is typing in", async () => {
        await renderApp("/");
        const other = document.createElement("input");
        document.body.append(other);
        other.focus();
        await userEvent.keyboard("/");
        expect(document.activeElement).toBe(other);
        expect(other.value).toBe("/");
        other.remove();
    });

    it("takes focus on Ctrl+K and ⌘K from anywhere, even another field", async () => {
        await renderApp("/");
        const other = document.createElement("input");
        document.body.append(other);
        for (const modifier of [{ ctrlKey: true }, { metaKey: true }]) {
            other.focus();
            const notCancelled = fireEvent.keyDown(other, { key: "k", ...modifier });
            expect(notCancelled).toBe(false);
            expect(document.activeElement).toBe(searchBox());
        }
        other.remove();
    });

    it("searches as you type, and Enter opens the results on Discover", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        await userEvent.type(searchBox(), "blade");
        expect(fake.searchCalls.setText).toHaveBeenLastCalledWith("blade");
        expect(screen.getByRole("button", { name: strings.searchClear })).toBeTruthy();

        await userEvent.keyboard("{Enter}");
        expect(fake.searchCalls.submit).toHaveBeenCalledTimes(1);
        expect(window.location.pathname).toBe("/discover");
        expect(searchBox().value).toBe("blade");
    });

    it("clears and leaves the field on Escape", async () => {
        const fake = fakeApp();
        await renderApp("/", fake);
        await userEvent.type(searchBox(), "zelda");
        await userEvent.keyboard("{Escape}");
        expect(searchBox().value).toBe("");
        expect(fake.searchCalls.setText).toHaveBeenLastCalledWith("");
        expect(document.activeElement).not.toBe(searchBox());
    });

    it("keeps its text within the facade's limit", async () => {
        await renderApp("/");
        expect(searchBox().maxLength).toBe(128);
    });
});
