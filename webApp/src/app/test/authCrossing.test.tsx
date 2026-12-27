// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { SignInStageKind } from "braindance";
import { describe, expect, it } from "vitest";
import { authStrings } from "../components/auth/authStrings";
import { type FakeApp, fakeApp, signInView } from "../testing/fakes";
import { media } from "../testing/media";
import { renderApp } from "../testing/render";

const SECRET = "correct horse battery staple";

/** Opens sign-in at [stage] on a computer. */
async function openAt(stage: SignInStageKind) {
    const fake: FakeApp = fakeApp();
    await renderApp("/sign-in", fake);
    const holder = fake.signIns[fake.signIns.length - 1];
    if (!holder) throw new Error("no sign-in holder");
    act(() => holder.state.set(signInView(stage)));
    return { fake, holder };
}

function main() {
    return within(screen.getByRole("main"));
}

describe("Sign-in across the phone width", () => {
    it("keeps a typed, revealed password, its input and focus when the window crosses 600px both ways", async () => {
        await openAt(SignInStageKind.EmailSignIn);
        const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
        const reveal = main().getByRole("button", { name: authStrings.auth.showPassword });
        await userEvent.type(password, SECRET);
        await userEvent.click(reveal);
        password.focus();
        expect(password.type).toBe("text");
        expect(document.querySelector(".bd-auth-bar")).toBeNull();

        act(() => media.set({ desktop: false }));
        expect(document.querySelector(".bd-auth-bar")).not.toBeNull();
        expect(main().getByLabelText(authStrings.auth.password)).toBe(password);
        expect(main().getByRole("button", { name: authStrings.auth.showPassword })).toBe(reveal);
        expect(password.isConnected).toBe(true);
        expect(password.value).toBe(SECRET);
        expect(password.type).toBe("text");
        expect(reveal.getAttribute("aria-pressed")).toBe("true");
        expect(document.activeElement).toBe(password);

        act(() => media.set({ desktop: true }));
        expect(document.querySelector(".bd-auth-bar")).toBeNull();
        expect(main().getByLabelText(authStrings.auth.password)).toBe(password);
        expect(password.isConnected).toBe(true);
        expect(password.value).toBe(SECRET);
        expect(password.type).toBe("text");
        expect(reveal.getAttribute("aria-pressed")).toBe("true");
        expect(document.activeElement).toBe(password);
    });

    it("keeps a half-typed code, its input and its focus when the window crosses 600 px both ways", async () => {
        await openAt(SignInStageKind.ConfirmEmail);
        const code = main().getByLabelText(authStrings.auth.code) as HTMLInputElement;
        await userEvent.type(code, "123");
        expect(code.value).toBe("123");

        act(() => media.set({ desktop: false }));
        expect(document.querySelector(".bd-auth-bar")).not.toBeNull();
        expect(main().getByLabelText(authStrings.auth.code)).toBe(code);
        expect(code.isConnected).toBe(true);
        expect(code.value).toBe("123");
        expect(document.activeElement).toBe(code);

        act(() => media.set({ desktop: true }));
        expect(main().getByLabelText(authStrings.auth.code)).toBe(code);
        expect(code.isConnected).toBe(true);
        expect(code.value).toBe("123");
        expect(document.activeElement).toBe(code);
    });

    it("keeps a half-typed username and a typed password, their inputs and focus when the window crosses 600 px", async () => {
        await openAt(SignInStageKind.EmailSignUp);
        const username = main().getByLabelText(authStrings.auth.username) as HTMLInputElement;
        const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
        await userEvent.type(password, SECRET);
        await userEvent.type(username, "ann_pl");

        for (const desktop of [false, true]) {
            act(() => media.set({ desktop }));
            expect(main().getByLabelText(authStrings.auth.username)).toBe(username);
            expect(main().getByLabelText(authStrings.auth.password)).toBe(password);
            expect(username.value).toBe("ann_pl");
            expect(password.value).toBe(SECRET);
            expect(document.activeElement).toBe(username);
        }
    });
});
