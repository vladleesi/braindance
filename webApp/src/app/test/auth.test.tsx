// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, cleanup, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import {
    AccountNoticeKind,
    AccountPanelKind,
    AccountPhase,
    AuthProblemCode,
    FormProblemKey,
    MethodActionKind,
    MethodDetailKind,
    MethodKind,
    MethodTitleKind,
    PasskeyAddKind,
    PasskeyKindKey,
    PasskeyNoteKind,
    PasskeyStepKind,
    SecondFactorKind,
    SignInStageKind,
} from "braindance";
import { describe, expect, it, vi } from "vitest";
import { App } from "../App";
import { authStrings } from "../components/auth/authStrings";
import { settingsStrings } from "../components/settings/settingsStrings";
import { accountRemoveNamed, accountSignOutDeviceNamed } from "../generated/resourceStrings.auth";
import { preloadPage } from "../router/pages";
import { Router } from "../router/router";
import { strings } from "../strings";
import {
    accountView,
    deviceRow,
    type FakeAccount,
    type FakeApp,
    type FakeSignIn,
    fakeApp,
    methodRow,
    panelView,
    passkeyRow,
    problem,
    sessionView,
    signInView,
} from "../testing/fakes";
import { media } from "../testing/media";
import { findPage, renderApp } from "../testing/render";

const SECRET = "correct horse battery staple";

/** The sign-in holder the page opened. */
function signIn(fake: FakeApp): FakeSignIn {
    const holder = fake.signIns[fake.signIns.length - 1];
    if (!holder) throw new Error("no sign-in holder");
    return holder;
}

function account(fake: FakeApp): FakeAccount {
    const holder = fake.accounts[fake.accounts.length - 1];
    if (!holder) throw new Error("no Account holder");
    return holder;
}

/** Opens sign-in at [stage], as Kotlin would show it. */
async function openSignIn(stage: SignInStageKind, overrides: Parameters<typeof signInView>[1] = {}) {
    const fake = fakeApp();
    const result = await renderApp("/sign-in", fake);
    const holder = signIn(fake);
    if (stage !== SignInStageKind.Options || Object.keys(overrides).length > 0) {
        act(() => holder.state.set(signInView(stage, overrides)));
    }
    return { ...result, fake, holder };
}

/** An app whose session is a signed-in one, which Settings needs to show the account. */
function signedInFake(): FakeApp {
    const fake = fakeApp();
    fake.session.set(sessionView({ signedIn: true, label: "player@example.com" }));
    return fake;
}

/** Waits for Sign-in and security, which Settings loads as its own chunk after the page. */
async function securityShown() {
    await screen.findByRole("heading", { level: 2, name: settingsStrings.security });
}

/** Waits until the page has opened its Account holder, whether it shows the list or a step. */
async function holderOpened(fake: FakeApp) {
    await waitFor(() => expect(fake.accounts.length).toBeGreaterThan(0));
}

/** Opens Sign-in and security with [view] already loaded. */
async function openAccount(view = accountView()) {
    const fake = signedInFake();
    const original = fake.app.openAccount;
    fake.app.openAccount = vi.fn(() => {
        const holder = original() as unknown as FakeAccount;
        holder.state.set(view);
        return holder as never;
    });
    const result = await renderApp("/settings/security", fake);
    await holderOpened(fake);
    return { ...result, fake, holder: account(fake) };
}

function main() {
    return within(screen.getByRole("main"));
}

/** Opens Settings from the account menu, then Sign-in and security from the list of parts. */
async function openSecurityFromTheMenu() {
    await userEvent.click(screen.getByRole("button", { name: strings.account }));
    await userEvent.click(screen.getByRole("link", { name: strings.settings }));
    await findPage(strings.pages.Settings);
    await userEvent.click(
        within(screen.getByRole("navigation", { name: settingsStrings.sections })).getByRole("link", {
            name: settingsStrings.security,
        }),
    );
    await securityShown();
}

function heading() {
    return screen.getByRole("heading", { level: 1 });
}

/** Every attribute of every element, inputs' value attributes included. */
function attributeText(): string {
    return [...document.querySelectorAll("*")]
        .flatMap((element) => [...element.attributes].map((a) => a.value))
        .join(" ");
}

describe("Sign-in", () => {
    it("opens on the first step with the address, Google and a passkey, and the Kotlin limits", async () => {
        const { fake } = await openSignIn(SignInStageKind.Options);
        expect(heading().textContent).toBe(authStrings.auth.titles.Options);
        await waitFor(() => expect(document.title).toBe(`${authStrings.auth.titles.Options}${strings.titleSuffix}`));
        expect(fake.app.openSignIn).toHaveBeenCalledWith(null);
        const email = main().getByLabelText(authStrings.auth.email) as HTMLInputElement;
        expect(email.type).toBe("email");
        expect(email.maxLength).toBe(254);
        expect(email.autocomplete).toBe("username");
        expect(email.getAttribute("autocapitalize")).toBe("none");
        expect(email.getAttribute("spellcheck")).toBe("false");
        expect(main().getByRole("button", { name: authStrings.auth.continueWithGoogle })).toBeTruthy();
        expect(main().getByRole("button", { name: authStrings.auth.signInWithPasskey })).toBeTruthy();
        // The minimal header: a way out and no navigation or footer.
        expect(screen.queryByRole("navigation", { name: strings.mainNavigation })).toBeNull();
        expect(screen.queryByRole("contentinfo")).toBeNull();
    });

    it("passes where the person came from as the page to return to", async () => {
        const fake = fakeApp();
        await renderApp("/popular", fake);
        await userEvent.click(screen.getByRole("button", { name: strings.account }));
        await userEvent.click(screen.getByRole("link", { name: strings.signIn }));
        await findPage(authStrings.auth.titles.Options);
        expect(fake.app.openSignIn).toHaveBeenCalledWith("/popular");
    });

    it("reports the address and continues once, however often Enter is pressed", async () => {
        const { holder } = await openSignIn(SignInStageKind.Options);
        const email = main().getByLabelText(authStrings.auth.email);
        await userEvent.type(email, "player@example.com");
        const form = email.closest("form");
        if (!form) throw new Error("no form");
        fireEvent.submit(form);
        fireEvent.submit(form);
        fireEvent.submit(form);
        expect(holder.setEmail).toHaveBeenCalledWith("player@example.com");
        expect(holder.continueWithEmail).toHaveBeenCalledTimes(1);
        // Busy: neither the button nor Enter starts another.
        act(() => holder.state.set(signInView(SignInStageKind.Options, { busy: true, email: "player@example.com" })));
        fireEvent.submit(form);
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.continue }));
        expect(holder.continueWithEmail).toHaveBeenCalledTimes(1);
    });

    it("never submits a form natively, since the page's policy allows no form action", async () => {
        await openSignIn(SignInStageKind.Options);
        for (const form of document.querySelectorAll("form")) {
            expect(form.getAttribute("action")).toBeNull();
            const event = new Event("submit", { bubbles: true, cancelable: true });
            form.dispatchEvent(event);
            expect(event.defaultPrevented).toBe(true);
        }
    });

    it("ties an invalid address to the field, announces it, and moves focus to the field", async () => {
        const { holder } = await openSignIn(SignInStageKind.Options);
        const email = main().getByLabelText(authStrings.auth.email);
        await userEvent.type(email, "not-an-address{Enter}");
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.continueWithGoogle }));
        act(() =>
            holder.state.set(
                signInView(SignInStageKind.Options, {
                    problem: problem(AuthProblemCode.InvalidEmail),
                    emailProblem: true,
                }),
            ),
        );
        // The click on Google moved focus away; the problem after the submit brings it back.
        act(() => holder.state.set(signInView(SignInStageKind.Options)));
        await userEvent.type(email, "{Enter}");
        act(() =>
            holder.state.set(
                signInView(SignInStageKind.Options, {
                    problem: problem(AuthProblemCode.InvalidEmail),
                    emailProblem: true,
                }),
            ),
        );
        expect(email.getAttribute("aria-invalid")).toBe("true");
        const describedBy = email.getAttribute("aria-describedby") ?? "";
        const error = document.getElementById(describedBy.split(" ").pop() ?? "");
        expect(error?.textContent).toBe(authStrings.authErrors.InvalidEmail);
        expect(error?.getAttribute("aria-live")).toBe("polite");
        await waitFor(() => expect(document.activeElement).toBe(email));
    });

    it("shows a problem that belongs to no field, such as an unfinished provider sign-in, as an alert", async () => {
        await openSignIn(SignInStageKind.Options, { problem: problem(AuthProblemCode.Unavailable) });
        expect(screen.getByRole("alert").textContent).toBe(authStrings.authErrors.Unavailable);
        // A problem that was there when the step opened leaves focus where it was.
        expect(document.activeElement?.tagName).not.toBe("INPUT");
    });

    it("starts Google and a passkey once each, and keeps the other buttons off while one runs", async () => {
        const { holder } = await openSignIn(SignInStageKind.Options);
        const google = main().getByRole("button", { name: authStrings.auth.continueWithGoogle });
        // Google's branding asks for its logo. It is decoration, so the button's name stays its label.
        expect(google.querySelector("img[alt='']")?.getAttribute("src")).toMatch(/ic_google_g/);
        await userEvent.dblClick(google);
        expect(holder.signInWithGoogle).toHaveBeenCalledTimes(1);
        act(() => holder.state.set(signInView(SignInStageKind.Options, { busy: true })));
        expect(google.getAttribute("aria-busy")).toBe("true");
        const passkey = main().getByRole("button", { name: authStrings.auth.signInWithPasskey }) as HTMLButtonElement;
        expect(passkey.disabled).toBe(true);
        await userEvent.click(google);
        expect(holder.signInWithGoogle).toHaveBeenCalledTimes(1);
        // Back from Google's page: Kotlin makes it idle again and the buttons work.
        act(() => holder.state.set(signInView(SignInStageKind.Options)));
        await userEvent.click(passkey);
        expect(holder.signInWithPasskey).toHaveBeenCalledTimes(1);
    });

    it("renders no Apple control on any step or in Account", async () => {
        const apple = /apple/i;
        const controls = () =>
            [...document.querySelectorAll("button, a, [role=button], input")].filter((element) =>
                apple.test(`${element.textContent} ${element.getAttribute("aria-label") ?? ""}`),
            );
        const { holder } = await openSignIn(SignInStageKind.Options);
        for (const stage of [SignInStageKind.Options, SignInStageKind.EmailSignIn, SignInStageKind.EmailSignUp]) {
            act(() => holder.state.set(signInView(stage)));
            expect(controls()).toEqual([]);
        }
        cleanup();
        await openAccount();
        await userEvent.click(screen.getByRole("button", { name: strings.account }));
        expect(controls()).toEqual([]);
    });

    it("moves focus to the heading when the step changes", async () => {
        const { holder } = await openSignIn(SignInStageKind.Options);
        main().getByLabelText(authStrings.auth.email).focus();
        act(() => holder.state.set(signInView(SignInStageKind.EmailSignIn)));
        expect(heading().textContent).toBe(authStrings.auth.titles.EmailSignIn);
        await waitFor(() => expect(document.activeElement).toBe(heading()));
        await waitFor(() =>
            expect(document.title).toBe(`${authStrings.auth.titles.EmailSignIn}${strings.titleSuffix}`),
        );
    });

    it("S12: the password step reads the same for every address and never says whether one has an account", async () => {
        const words =
            /no account|not found|doesn't exist|does not exist|isn't registered|unknown|already|we couldn't find/i;
        const { holder } = await openSignIn(SignInStageKind.EmailSignIn, { email: "unknown@example.com" });
        const unknown = screen.getByRole("main").textContent?.replace("unknown@example.com", "") ?? "";
        act(() => holder.state.set(signInView(SignInStageKind.EmailSignIn, { email: "player@example.com" })));
        const known = screen.getByRole("main").textContent?.replace("player@example.com", "") ?? "";
        expect(unknown).toBe(known);
        expect(unknown).not.toMatch(words);
        expect(main().getByRole("button", { name: authStrings.auth.newHere })).toBeTruthy();
        act(() => holder.state.set(signInView(SignInStageKind.EmailSignUp, { email: "unknown@example.com" })));
        expect(screen.getByRole("main").textContent?.replace("unknown@example.com", "")).not.toMatch(words);
        act(() => holder.state.set(signInView(SignInStageKind.ConfirmEmail)));
        expect(screen.getByRole("main").textContent).not.toMatch(words);
        act(() => holder.state.set(signInView(SignInStageKind.ForgotPassword)));
        expect(screen.getByRole("main").textContent).toContain(authStrings.auth.resetIntro);
    });

    it("sends the password once and clears it from the page on submit, step change, and unmount", async () => {
        const { holder, router } = await openSignIn(SignInStageKind.EmailSignIn);
        const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
        expect(password.type).toBe("password");
        expect(password.autocomplete).toBe("current-password");
        expect(password.maxLength).toBe(256);
        await userEvent.type(password, SECRET);
        // While it is typed, the password is only the input's live value: no attribute or markup has it.
        expect(password.getAttribute("value")).toBeNull();
        expect(attributeText()).not.toContain(SECRET);
        expect(new XMLSerializer().serializeToString(document.body)).not.toContain(SECRET);
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.showPassword }));
        expect(password.type).toBe("text");
        await userEvent.type(password, "{Enter}");
        await userEvent.type(password, "{Enter}");
        expect(holder.signIn).toHaveBeenCalledTimes(1);
        expect(holder.signIn).toHaveBeenCalledWith(SECRET);
        expect(password.value).toBe("");
        expect(password.type).toBe("password");
        // Nowhere else: not in an attribute, the address, the history entry, or the title.
        expect(attributeText()).not.toContain(SECRET);
        expect(window.location.href).not.toContain("horse");
        expect(JSON.stringify(window.history.state)).not.toContain("horse");
        expect(document.title).not.toContain("horse");

        // A step change drops what was typed.
        await userEvent.type(password, "half typed");
        act(() => holder.state.set(signInView(SignInStageKind.ForgotPassword)));
        act(() => holder.state.set(signInView(SignInStageKind.EmailSignIn)));
        expect((main().getByLabelText(authStrings.auth.password) as HTMLInputElement).value).toBe("");

        // Leaving drops it too: Back to the page before shows no field with it.
        await userEvent.type(main().getByLabelText(authStrings.auth.password), "half typed");
        // Loaded ahead, so Home draws at once: React holds a page that loads late back for a part of the wait.
        await preloadPage(router.pageAt("/"));
        act(() => router.navigate("/"));
        await screen.findByRole("heading", { level: 1 });
        expect([...document.querySelectorAll("input")].map((input) => input.value)).not.toContain("half typed");
    });

    it("shows a wrong password as the field's problem and moves focus back to the field", async () => {
        const { holder } = await openSignIn(SignInStageKind.EmailSignIn);
        const password = main().getByLabelText(authStrings.auth.password);
        await userEvent.type(password, `wrong{Enter}`);
        act(() => holder.state.set(signInView(SignInStageKind.EmailSignIn, { busy: true })));
        heading().focus();
        act(() =>
            holder.state.set(
                signInView(SignInStageKind.EmailSignIn, { problem: problem(AuthProblemCode.InvalidCredentials) }),
            ),
        );
        expect(password.getAttribute("aria-invalid")).toBe("true");
        expect(main().getByText(authStrings.authErrors.InvalidCredentials)).toBeTruthy();
        await waitFor(() => expect(document.activeElement).toBe(password));
    });

    it("shows the password through a button that is not a submit, keeps its name, and sends nothing", async () => {
        const { holder } = await openSignIn(SignInStageKind.EmailSignIn);
        const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
        const reveal = main().getByRole("button", { name: authStrings.auth.showPassword }) as HTMLButtonElement;
        expect(reveal.type).toBe("button");
        expect(reveal.getAttribute("aria-pressed")).toBe("false");
        expect(password.type).toBe("password");
        await userEvent.click(reveal);
        expect(reveal.getAttribute("aria-pressed")).toBe("true");
        expect(password.type).toBe("text");
        // The name stays the same while it is pressed, since aria-pressed carries the state.
        expect(main().getByRole("button", { name: authStrings.auth.showPassword })).toBe(reveal);
        await userEvent.click(reveal);
        expect(reveal.getAttribute("aria-pressed")).toBe("false");
        expect(password.type).toBe("password");
        expect(holder.signIn).not.toHaveBeenCalled();
        // The busy step makes the input read-only, not disabled, so the button stays usable.
        expect(reveal.disabled).toBe(false);
        act(() => holder.state.set(signInView(SignInStageKind.EmailSignIn, { busy: true })));
        expect(password.readOnly).toBe(true);
        expect(reveal.disabled).toBe(false);
    });

    it("names the username by its label, describes it by its rule, and describes the new password by its rule, then its problem", async () => {
        const { holder } = await openSignIn(SignInStageKind.EmailSignUp);
        const username = main().getByRole("textbox", { name: authStrings.auth.username });
        expect((username as HTMLInputElement).labels?.[0]?.textContent).toBe(authStrings.auth.username);
        const usernameRule = document.getElementById(username.getAttribute("aria-describedby") ?? "");
        expect(usernameRule?.textContent).toBe(authStrings.auth.usernameHint);
        const password = main().getByLabelText(authStrings.auth.password);
        const described = () =>
            (password.getAttribute("aria-describedby") ?? "")
                .split(" ")
                .map((id) => document.getElementById(id)?.textContent ?? `missing ${id}`);
        expect(described()).toHaveLength(1);
        expect(described()[0]).toContain(authStrings.auth.passwordRuleUnmet);
        act(() =>
            holder.state.set(signInView(SignInStageKind.EmailSignUp, { problem: problem(AuthProblemCode.Network) })),
        );
        const [rule, error, ...more] = described();
        expect(more).toEqual([]);
        expect(rule).toContain(authStrings.auth.passwordRuleHint);
        expect(error).toBe(authStrings.authErrors.Network);
    });

    it("has an empty polite region before any problem, outside the field's description", async () => {
        const { holder } = await openSignIn(SignInStageKind.EmailSignIn);
        const password = main().getByLabelText(authStrings.auth.password);
        const form = password.closest("form");
        const region = form?.querySelector('[aria-live="polite"]') as HTMLElement | null;
        if (!region) throw new Error("no polite region before the problem");
        expect(region.textContent).toBe("");
        expect(password.getAttribute("aria-invalid")).toBeNull();
        expect(password.getAttribute("aria-describedby")).toBeNull();
        act(() =>
            holder.state.set(
                signInView(SignInStageKind.EmailSignIn, { problem: problem(AuthProblemCode.InvalidCredentials) }),
            ),
        );
        // The same element gets the text, so the announcement is not lost to a new node.
        expect(form?.querySelector('[aria-live="polite"]')).toBe(region);
        expect(region.textContent).toBe(authStrings.authErrors.InvalidCredentials);
        expect(region.querySelector("svg")?.getAttribute("aria-hidden")).toBe("true");
        expect(password.getAttribute("aria-invalid")).toBe("true");
        expect(password.getAttribute("aria-describedby")?.split(" ").pop()).toBe(region.id);
    });

    it("names the password by its label alone, with Forgot password in the row outside it", async () => {
        const { holder } = await openSignIn(SignInStageKind.EmailSignIn);
        // An exact match fails if the action sat inside the label.
        const password = main().getByLabelText(authStrings.auth.password, { exact: true }) as HTMLInputElement;
        const label = password.labels?.[0];
        expect(label?.textContent).toBe(authStrings.auth.password);
        const forgot = main().getByRole("button", { name: authStrings.auth.forgotPassword });
        expect(label?.contains(forgot)).toBe(false);
        expect(forgot.closest("label")).toBeNull();
        await userEvent.click(forgot);
        expect(holder.showForgotPassword).toHaveBeenCalledTimes(1);
    });

    it("words a lockout and a wait apart", async () => {
        const { holder } = await openSignIn(SignInStageKind.EmailSignIn, {
            problem: problem(AuthProblemCode.TooManyAttempts),
        });
        expect(main().getByText(authStrings.authErrors.TooManyAttempts)).toBeTruthy();
        act(() =>
            holder.state.set(
                signInView(SignInStageKind.EmailSignIn, { problem: problem(AuthProblemCode.TooManyAttempts, true) }),
            ),
        );
        expect(main().getByText(authStrings.authErrors.Locked)).toBeTruthy();
    });

    it("creates an account with the new password's rule and Kotlin's limits", async () => {
        const { holder } = await openSignIn(SignInStageKind.EmailSignUp);
        const username = main().getByLabelText(authStrings.auth.username) as HTMLInputElement;
        const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
        expect(username.maxLength).toBe(30);
        expect(password.maxLength).toBe(255);
        expect(password.autocomplete).toBe("new-password");
        expect(screen.getByText(new RegExp(authStrings.auth.passwordRuleUnmet))).toBeTruthy();
        await userEvent.type(username, "player_one");
        await userEvent.type(password, SECRET);
        expect(screen.getByText(new RegExp(`${authStrings.auth.passwordRuleMet}$`))).toBeTruthy();
        expect(password.getAttribute("aria-describedby")).toBeTruthy();
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.createAccount }));
        expect(holder.signUp).toHaveBeenCalledWith(SECRET);
        expect(password.value).toBe("");
    });

    it("gives password managers the address on the password steps, out of sight, Tab, and screen readers", async () => {
        const { holder } = await openSignIn(SignInStageKind.EmailSignIn, { email: "player@example.com" });
        for (const stage of [SignInStageKind.EmailSignIn, SignInStageKind.EmailSignUp, SignInStageKind.ResetPassword]) {
            // The reset step names the account the code went to, whatever the address field holds by then.
            const typed = stage === SignInStageKind.ResetPassword ? "typed@example.com" : "player@example.com";
            act(() => holder.state.set(signInView(stage, { email: typed })));
            const fields = [...document.querySelectorAll<HTMLInputElement>('input[autocomplete="username"]')];
            expect(fields).toHaveLength(1);
            const [field] = fields as [HTMLInputElement];
            const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
            expect(field.form).toBe(password.form);
            expect(field.value).toBe("player@example.com");
            expect(field.readOnly).toBe(true);
            expect(field.tabIndex).toBe(-1);
            expect(field.getAttribute("aria-hidden")).toBe("true");
            expect(field.classList.contains("bd-visually-hidden")).toBe(true);
            expect(main().queryByRole("textbox", { name: "" })).toBeNull();
            (document.activeElement as HTMLElement | null)?.blur();
            for (let step = 0; step < 20; step += 1) {
                await userEvent.tab();
                expect(document.activeElement).not.toBe(field);
            }
        }
    });

    it("keeps only digits in a code, sends it once when whole, and offers a new code after the wait", async () => {
        const { holder } = await openSignIn(SignInStageKind.ConfirmEmail, { resendSeconds: 42, resendClock: "0:42" });
        expect(main().getByText(/can get a code/).textContent).toContain("player@example.com");
        const code = main().getByLabelText(authStrings.auth.code) as HTMLInputElement;
        expect(code.maxLength).toBe(6);
        expect(code.inputMode).toBe("numeric");
        expect(code.autocomplete).toBe("one-time-code");
        const confirm = main().getByRole("button", { name: authStrings.auth.confirm }) as HTMLButtonElement;
        await userEvent.type(code, "12a3");
        expect(code.value).toBe("123");
        expect(confirm.disabled).toBe(true);
        await userEvent.type(code, "456{Enter}{Enter}");
        expect(holder.confirmEmail).toHaveBeenCalledTimes(1);
        expect(holder.confirmEmail).toHaveBeenCalledWith("123456");
        expect(code.value).toBe("");
        expect(main().getByText(authStrings.auth.codeWait("0:42"))).toBeTruthy();
        expect(main().queryByRole("button", { name: authStrings.auth.resendCode })).toBeNull();
        act(() => holder.state.set(signInView(SignInStageKind.ConfirmEmail, { resendSeconds: 0 })));
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.resendCode }));
        expect(holder.resendCode).toHaveBeenCalledTimes(1);
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.differentEmail }));
        expect(holder.showOptions).toHaveBeenCalled();
    });

    it("resets a password with a code and a new password, both cleared on submit", async () => {
        const { holder } = await openSignIn(SignInStageKind.ResetPassword);
        const code = main().getByLabelText(authStrings.auth.code) as HTMLInputElement;
        const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
        await userEvent.type(code, "246810");
        await userEvent.type(password, SECRET);
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.setNewPassword }));
        expect(holder.resetPassword).toHaveBeenCalledWith("246810", SECRET);
        expect(code.value).toBe("");
        expect(password.value).toBe("");
        act(() =>
            holder.state.set(
                signInView(SignInStageKind.ResetPassword, { problem: problem(AuthProblemCode.InvalidCode) }),
            ),
        );
        expect(code.getAttribute("aria-invalid")).toBe("true");
        expect(password.getAttribute("aria-invalid")).toBeNull();
    });

    it("verifies a second factor by code, recovery code, or passkey, and switches between them", async () => {
        const { holder } = await openSignIn(SignInStageKind.SecondFactor, {
            secondFactorMethod: SecondFactorKind.AuthenticatorApp,
            otherSecondFactorMethods: [SecondFactorKind.RecoveryCode, SecondFactorKind.Passkey],
        });
        await userEvent.type(main().getByLabelText(authStrings.auth.code), "123456{Enter}");
        expect(holder.verifySecondFactor).toHaveBeenCalledWith("123456");
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.useMethod.RecoveryCode }));
        expect(holder.chooseSecondFactor).toHaveBeenCalledWith(SecondFactorKind.RecoveryCode);

        act(() =>
            holder.state.set(
                signInView(SignInStageKind.SecondFactor, {
                    secondFactorMethod: SecondFactorKind.RecoveryCode,
                    otherSecondFactorMethods: [SecondFactorKind.AuthenticatorApp],
                }),
            ),
        );
        const recovery = main().getByLabelText(authStrings.auth.recoveryCode) as HTMLInputElement;
        expect(recovery.maxLength).toBe(64);
        expect(recovery.value).toBe("");
        await userEvent.type(recovery, "RCVR-0001-AAAA{Enter}");
        expect(holder.verifySecondFactor).toHaveBeenLastCalledWith("RCVR-0001-AAAA");
        expect(recovery.value).toBe("");

        act(() =>
            holder.state.set(
                signInView(SignInStageKind.SecondFactor, { secondFactorMethod: SecondFactorKind.Passkey }),
            ),
        );
        const passkey = main().getByRole("button", { name: authStrings.auth.useMethod.Passkey });
        await userEvent.dblClick(passkey);
        expect(holder.verifySecondFactorWithPasskey).toHaveBeenCalledTimes(1);
        expect(main().getByRole("link", { name: "support@example.com" }).getAttribute("href")).toBe(
            "mailto:support@example.com",
        );
    });

    it("goes back a step with Back, and leaves on the first step", async () => {
        const { holder } = await openSignIn(SignInStageKind.EmailSignIn);
        holder.back.mockReturnValueOnce(true);
        await userEvent.click(main().getByRole("button", { name: strings.back }));
        expect(holder.back).toHaveBeenCalledTimes(1);
        expect(window.location.pathname).toBe("/sign-in");
        await userEvent.click(main().getByRole("button", { name: strings.back }));
        await waitFor(() => expect(window.location.pathname).toBe("/"));
    });

    it("goes to the page to return to once signed in, in place of sign-in", async () => {
        const { holder, router } = await openSignIn(SignInStageKind.Options);
        const length = window.history.length;
        act(() => holder.state.set(signInView(SignInStageKind.Done, { nextPath: "/popular" })));
        await waitFor(() => expect(window.location.pathname).toBe("/popular"));
        expect(window.history.length).toBe(length);
        expect(router.getLocation().cause).toBe("replace");
    });

    it("lays out the phone's bar with Back and the step's title", async () => {
        media.desktop = false;
        await openSignIn(SignInStageKind.Options);
        expect(document.querySelector(".bd-auth-bar h1")?.textContent).toBe(authStrings.auth.titles.Options);
        expect(screen.queryByRole("navigation", { name: strings.mainNavigation })).toBeNull();
    });

    describe("the username", () => {
        const create = () => main().getByRole("button", { name: authStrings.auth.createAccount });

        it("sits above the password, decorated by an @ that screen readers skip, with a public name's input hints", async () => {
            await openSignIn(SignInStageKind.EmailSignUp);
            const username = main().getByLabelText(authStrings.auth.username) as HTMLInputElement;
            const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
            expect(username.compareDocumentPosition(password) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
            expect(username.type).toBe("text");
            expect(username.autocomplete).toBe("nickname");
            expect(username.getAttribute("autocapitalize")).toBe("none");
            expect(username.getAttribute("autocorrect")).toBe("off");
            expect(username.getAttribute("spellcheck")).toBe("false");
            expect(username.maxLength).toBe(30);
            // Password managers read "username" in a name or an id as the account to sign in with.
            expect(username.name).toBe("");
            expect(username.id.toLowerCase()).not.toContain("username");
            const prefix = username.parentElement?.querySelector(".bd-field__prefix");
            expect(prefix?.textContent).toBe("@");
            expect(prefix?.getAttribute("aria-hidden")).toBe("true");
            expect(username.classList.contains("bd-field__input--prefixed")).toBe(true);
            expect(main().getByText(authStrings.auth.createIntro)).toBeTruthy();
        });

        it("keeps the address for password managers directly before the password, with one username input", async () => {
            await openSignIn(SignInStageKind.EmailSignUp);
            const hidden = [...document.querySelectorAll<HTMLInputElement>('input[autocomplete="username"]')];
            expect(hidden).toHaveLength(1);
            const [field] = hidden as [HTMLInputElement];
            const password = main().getByLabelText(authStrings.auth.password);
            expect(field.value).toBe("player@example.com");
            expect(field.nextElementSibling?.contains(password)).toBe(true);
            const username = main().getByLabelText(authStrings.auth.username);
            expect(field.previousElementSibling?.contains(username)).toBe(true);
        });

        it("tells Kotlin each edit, and sends the password alone when the form is sent", async () => {
            const { holder } = await openSignIn(SignInStageKind.EmailSignUp);
            await userEvent.type(main().getByLabelText(authStrings.auth.username), "ann_1");
            expect(holder.setUsername.mock.calls.map(([text]) => text)).toEqual(["a", "an", "ann", "ann_", "ann_1"]);
            await userEvent.type(main().getByLabelText(authStrings.auth.password), SECRET);

            await userEvent.click(create());

            expect(holder.signUp).toHaveBeenCalledTimes(1);
            expect(holder.signUp).toHaveBeenCalledWith(SECRET);
        });

        it("shows the username Kotlin kept when the form comes back from the code step", async () => {
            await openSignIn(SignInStageKind.EmailSignUp, { username: "ann_plays" });
            expect((main().getByLabelText(authStrings.auth.username) as HTMLInputElement).value).toBe("ann_plays");
        });

        it("keeps the masked password after a refusal and lets the very next press go through", async () => {
            const { holder } = await openSignIn(SignInStageKind.EmailSignUp);
            holder.signUp.mockReturnValue(false);
            const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
            await userEvent.type(password, SECRET);

            await userEvent.click(create());
            await userEvent.click(create());
            await userEvent.type(password, "{Enter}");

            expect(holder.signUp).toHaveBeenCalledTimes(3);
            expect(password.value).toBe(SECRET);
            expect(password.type).toBe("password");

            holder.signUp.mockReturnValue(true);
            await userEvent.click(create());
            expect(password.value).toBe("");
        });

        it("sends one request for Enter and a click together", async () => {
            const { holder } = await openSignIn(SignInStageKind.EmailSignUp);
            await userEvent.type(main().getByLabelText(authStrings.auth.password), SECRET);

            await userEvent.type(main().getByLabelText(authStrings.auth.username), "ann_plays{Enter}");
            await userEvent.click(create());

            expect(holder.signUp).toHaveBeenCalledTimes(1);
        });

        it("puts each reason under its own field, announced once, with focus, and the username first when both are wrong", async () => {
            const { holder } = await openSignIn(SignInStageKind.EmailSignUp, {
                problem: problem(AuthProblemCode.PasswordTooCommon),
            });
            const username = main().getByLabelText(authStrings.auth.username) as HTMLInputElement;
            const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
            await userEvent.type(password, SECRET);
            holder.signUp.mockReturnValue(false);
            await userEvent.click(create());

            act(() =>
                holder.state.set(
                    signInView(SignInStageKind.EmailSignUp, {
                        problem: problem(AuthProblemCode.PasswordTooCommon),
                        usernameProblem: FormProblemKey.UsernameInvalid,
                    }),
                ),
            );

            await waitFor(() => expect(document.activeElement).toBe(username));
            expect(username.getAttribute("aria-invalid")).toBe("true");
            const message = authStrings.auth.usernameProblems.UsernameInvalid;
            const described = (username.getAttribute("aria-describedby") ?? "").split(" ");
            const region = document.getElementById(described[described.length - 1] ?? "");
            expect(region?.getAttribute("aria-live")).toBe("polite");
            expect(region?.textContent).toBe(message);
            expect(main().getAllByText(message)).toHaveLength(1);
            expect(password.getAttribute("aria-invalid")).toBe("true");
            expect(main().getByText(authStrings.authErrors.PasswordTooCommon)).toBeTruthy();
            expect(password.value).toBe(SECRET);
        });

        it("words every refusal and clears it when Kotlin takes it back", async () => {
            const { holder } = await openSignIn(SignInStageKind.EmailSignUp);
            const words = authStrings.auth.usernameProblems;
            for (const [key, message] of [
                [FormProblemKey.UsernameRequired, words.UsernameRequired],
                [FormProblemKey.UsernameInvalid, words.UsernameInvalid],
                [FormProblemKey.UsernameTaken, words.UsernameTaken],
            ] as const) {
                act(() => holder.state.set(signInView(SignInStageKind.EmailSignUp, { usernameProblem: key })));
                expect(main().getByText(message)).toBeTruthy();
            }
            act(() => holder.state.set(signInView(SignInStageKind.EmailSignUp)));
            const username = main().getByLabelText(authStrings.auth.username);
            expect(username.getAttribute("aria-invalid")).toBeNull();
            expect(main().queryByText(authStrings.auth.usernameProblems.UsernameTaken)).toBeNull();
        });

        it("has the password step, the code step and the reset step with no username field", async () => {
            for (const stage of [
                SignInStageKind.EmailSignIn,
                SignInStageKind.ConfirmEmail,
                SignInStageKind.ResetPassword,
                SignInStageKind.Options,
            ]) {
                const { unmount } = await openSignIn(stage);
                expect(main().queryByLabelText(authStrings.auth.username), `${stage.name}`).toBeNull();
                unmount();
            }
        });

        it("asks for another username after the account was made, focused, prefilled, with Save main and Not now quiet", async () => {
            const { holder } = await openSignIn(SignInStageKind.ChooseUsername, { username: "ann_plays" });
            expect(heading().textContent).toBe(authStrings.auth.titles.ChooseUsername);
            expect(main().getByText(authStrings.auth.chooseUsernameIntro)).toBeTruthy();
            const username = main().getByLabelText(authStrings.auth.username) as HTMLInputElement;
            await waitFor(() => expect(document.activeElement).toBe(username));
            expect(username.value).toBe("ann_plays");
            expect(main().queryByLabelText(authStrings.auth.password)).toBeNull();
            const save = main().getByRole("button", { name: authStrings.accountPage.save });
            const notNow = main().getByRole("button", { name: authStrings.auth.notNow });
            expect(save.className).toContain("primary");
            expect(notNow.className).toContain("bd-auth-link");

            await userEvent.tab();
            expect(document.activeElement).toBe(save);
            await userEvent.tab();
            expect(document.activeElement).toBe(notNow);

            await userEvent.click(notNow);
            expect(holder.back).toHaveBeenCalledTimes(1);
            expect(holder.saveUsername).not.toHaveBeenCalled();
        });

        it("saves once for Enter and a click, and tells Kotlin every edit first", async () => {
            const { holder } = await openSignIn(SignInStageKind.ChooseUsername, { username: "ann_plays" });
            const username = main().getByLabelText(authStrings.auth.username);
            await userEvent.type(username, "x{Enter}");
            await userEvent.click(main().getByRole("button", { name: authStrings.accountPage.save }));

            expect(holder.setUsername).toHaveBeenLastCalledWith("ann_playsx");
            expect(holder.saveUsername).toHaveBeenCalledTimes(1);
        });

        it("shows a refusal under the field and a request problem above the button, never both for one answer", async () => {
            const { holder } = await openSignIn(SignInStageKind.ChooseUsername, {
                username: "ann_plays",
                usernameProblem: FormProblemKey.UsernameTaken,
            });
            const username = main().getByLabelText(authStrings.auth.username);
            expect(main().getByText(authStrings.auth.usernameProblems.UsernameTaken)).toBeTruthy();
            expect(username.getAttribute("aria-invalid")).toBe("true");
            act(() =>
                holder.state.set(
                    signInView(SignInStageKind.ChooseUsername, {
                        username: "ann_plays",
                        problem: problem(AuthProblemCode.Network),
                    }),
                ),
            );
            expect(main().getByText(authStrings.authErrors.Network)).toBeTruthy();
            expect(main().queryByText(authStrings.auth.usernameProblems.UsernameTaken)).toBeNull();
        });

        it("shows only the waiting line while the claim runs, then the form with focus in it", async () => {
            const { holder } = await openSignIn(SignInStageKind.ChooseUsername, { username: "ann_plays", busy: true });
            expect(main().getByRole("status").textContent).toContain(authStrings.auth.completing);
            expect(main().queryByLabelText(authStrings.auth.username)).toBeNull();
            expect(main().queryByText(authStrings.auth.chooseUsernameIntro)).toBeNull();
            expect(main().queryByRole("button", { name: authStrings.accountPage.save })).toBeNull();
            expect(document.title).toContain(authStrings.auth.titles.Completing);

            act(() =>
                holder.state.set(
                    signInView(SignInStageKind.ChooseUsername, {
                        username: "ann_plays",
                        usernameProblem: FormProblemKey.UsernameTaken,
                    }),
                ),
            );

            const username = main().getByLabelText(authStrings.auth.username) as HTMLInputElement;
            await waitFor(() => expect(document.activeElement).toBe(username));
            expect(username.value).toBe("ann_plays");
        });

        it("has the one username input of the password step holding the address", async () => {
            await openSignIn(SignInStageKind.EmailSignIn);
            const fields = document.querySelectorAll<HTMLInputElement>('input[autocomplete="username"]');
            expect(fields).toHaveLength(1);
            expect(fields[0]?.value).toBe("player@example.com");
        });
    });
});

describe("Sign-in and security", () => {
    it("shows placeholders with a status while it is read for the first time", async () => {
        const fake = signedInFake();
        window.history.replaceState(null, "", "/settings/security");
        render(<App app={fake.app} router={new Router(fake.app.routes, window, "/", null)} />);
        const placeholder = await screen.findByRole("status", { name: authStrings.accountPage.loading });
        expect(heading().textContent).toBe(strings.pages.Settings);
        expect(screen.getByRole("heading", { level: 2, name: settingsStrings.security })).toBeTruthy();
        expect(placeholder.querySelectorAll(".bd-account-section")).toHaveLength(3);
    });

    it("shows the methods, two-step verification, devices, and the ways out", async () => {
        const { holder } = await openAccount();
        expect(main().getByRole("heading", { level: 3, name: authStrings.accountPage.methods })).toBeTruthy();
        expect(main().getByRole("heading", { level: 3, name: settingsStrings.twoStep })).toBeTruthy();
        expect(main().getByText(authStrings.accountPage.passkeyNotes.NoneYet)).toBeTruthy();
        expect(main().getByText(authStrings.accountPage.thisDevice)).toBeTruthy();
        // The account button in the header is current, and the footer is there.
        expect(screen.getByRole("button", { name: strings.account }).className).toContain("is-current");
        expect(screen.getByRole("contentinfo")).toBeTruthy();

        await userEvent.click(main().getByRole("button", { name: "Change password" }));
        expect(holder.showSetPassword).toHaveBeenCalled();
        await userEvent.click(main().getByRole("button", { name: "Connect" }));
        expect(holder.connectGoogle).toHaveBeenCalled();
        await userEvent.click(main().getByRole("button", { name: authStrings.accountPage.addPasskey }));
        expect(holder.addPasskey).toHaveBeenCalledTimes(1);
        await userEvent.click(main().getByRole("button", { name: authStrings.accountPage.signOutEverywhere }));
        expect(holder.signOutEverywhere).toHaveBeenCalled();
        expect(holder.signOut).not.toHaveBeenCalled();
    });

    it("signs out this device from the button before Sign out on all devices, which waits meanwhile", async () => {
        const { holder } = await openAccount();
        const here = main().getByRole("button", { name: authStrings.accountPage.signOut });
        const everywhere = main().getByRole("button", { name: authStrings.accountPage.signOutEverywhere });
        expect(here.nextElementSibling).toBe(everywhere);
        await userEvent.click(here);
        expect(holder.signOut).toHaveBeenCalledTimes(1);
        expect(holder.signOutEverywhere).not.toHaveBeenCalled();

        act(() => holder.state.set(accountView(AccountPhase.Ready, { busy: true })));
        expect(here.getAttribute("aria-busy")).toBe("true");
        expect(everywhere.hasAttribute("disabled")).toBe(true);
        await userEvent.click(here);
        expect(holder.signOut).toHaveBeenCalledTimes(1);
    });

    it("signs out another device and removes a passkey by name, and shows passkey progress", async () => {
        const { holder } = await openAccount(
            accountView(AccountPhase.Ready, {
                sessions: [
                    deviceRow({ id: "s1", name: "Chrome on macOS", current: true, activeNow: true }),
                    deviceRow({ id: "s2", lastActiveOn: "Dec 5, 2026" }),
                ],
                passkeys: [passkeyRow({ id: "pk1", name: "MacBook", marksThisDevice: true })],
                passkeyStep: PasskeyStepKind.Saving,
                passkeyNote: PasskeyNoteKind.Saving,
            }),
        );
        expect(main().getByText("Last active Dec 5, 2026")).toBeTruthy();
        await userEvent.click(main().getByRole("button", { name: "Sign out Unknown device" }));
        expect(holder.revokeSession).toHaveBeenCalledWith("s2");
        await userEvent.click(main().getByRole("button", { name: "Remove MacBook" }));
        expect(holder.removePasskey).toHaveBeenCalledWith("pk1");
        expect(main().getByText(/This device · Synced passkey · Added Dec 1, 2026/)).toBeTruthy();
        expect(main().getByText(authStrings.accountPage.passkeyNotes.Saving)).toBeTruthy();
    });

    it("keeps a loaded page on a failed background read and says why", async () => {
        await openAccount(accountView(AccountPhase.Ready, { problem: problem(AuthProblemCode.Network) }));
        expect(main().getByRole("alert").textContent).toBe(authStrings.authErrors.Network);
        expect(main().getByText(authStrings.accountPage.methods)).toBeTruthy();
    });

    it("offers Try again after a failed first read", async () => {
        const { holder } = await openAccount(
            accountView(AccountPhase.Failed, { loadProblem: problem(AuthProblemCode.Network) }),
        );
        expect(main().getByText(authStrings.accountPage.loadFailed)).toBeTruthy();
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.tryAgain }));
        expect(holder.reload).toHaveBeenCalledTimes(1);
    });

    it("announces a notice such as a connected Google account", async () => {
        await openAccount(accountView(AccountPhase.Ready, { notice: AccountNoticeKind.ProviderConnected }));
        expect(main().getByRole("status").textContent).toBe(authStrings.accountPage.notices.ProviderConnected);
    });

    it("leaves when the session ends, and the header shows a guest", async () => {
        const fake = signedInFake();
        await renderApp("/", fake);
        await openSecurityFromTheMenu();
        const holder = account(fake);
        act(() => holder.state.set(accountView()));
        act(() => {
            fake.session.set(sessionView());
            holder.state.set(accountView(AccountPhase.Ready, { signedOut: true }));
        });
        // Back to Settings, which a guest sees with only Appearance.
        await waitFor(() => expect(window.location.pathname).toBe("/settings"));
        await screen.findByRole("heading", { level: 2, name: settingsStrings.appearance });
        await userEvent.click(screen.getByRole("button", { name: strings.account }));
        expect(within(document.querySelector(".bd-menu") as HTMLElement).getByText(strings.guest)).toBeTruthy();
        expect(screen.queryByText(authStrings.authErrors.Network)).toBeNull();
    });

    it("shows nothing of the account once the session ended, and leaves", async () => {
        await openAccount(accountView(AccountPhase.Ready, { signedOut: true }));

        await waitFor(() => expect(window.location.pathname).toBe("/"));
        expect(screen.queryByText("player@example.com")).toBeNull();
        expect(screen.queryByText(authStrings.accountPage.methods)).toBeNull();
        expect(screen.queryByText(authStrings.accountPage.devices)).toBeNull();
        expect(screen.queryByText(authStrings.accountPage.passkeys)).toBeNull();
        expect(screen.queryByRole("button", { name: authStrings.accountPage.signOut })).toBeNull();
    });

    it("leaves a cached Security entry reached again after the session ended, without showing it", async () => {
        const fake = signedInFake();
        const { router } = await renderApp("/", fake);
        await openSecurityFromTheMenu();
        const holder = account(fake);
        act(() => holder.state.set(accountView()));
        expect(main().getAllByText("player@example.com").length).toBeGreaterThan(0);

        router.navigate(fake.app.routes.settingsPart("Appearance"));
        await screen.findByRole("heading", { level: 2, name: settingsStrings.appearance });
        act(() => {
            fake.session.set(sessionView());
            holder.state.set(accountView(AccountPhase.Ready, { signedOut: true }));
        });
        const shown: string[] = [];
        const watch = new MutationObserver(() => shown.push(document.body.textContent ?? ""));
        watch.observe(document.body, { childList: true, subtree: true, characterData: true });
        window.history.back();

        // The entry is a guest's now, so it opens Settings in its place and shows nothing of the account.
        await waitFor(() => expect(window.location.pathname).toBe("/settings"));
        watch.disconnect();
        expect(shown.some((text) => text.includes("player@example.com"))).toBe(false);
        expect(fake.accounts).toHaveLength(1);
    });

    it("asks before deleting: Delete stays off until ticked and runs once; Close and Keep end the step", async () => {
        const { holder } = await openAccount(
            accountView(AccountPhase.Ready, { panel: panelView(AccountPanelKind.ConfirmDelete) }),
        );
        expect(heading().textContent).toBe(authStrings.accountPage.panelTitles.ConfirmDelete);
        expect(main().getByText("player@example.com")).toBeTruthy();
        // The focused step has the minimal header and no footer.
        expect(screen.queryByRole("contentinfo")).toBeNull();
        const remove = main().getByRole("button", { name: authStrings.accountPage.deleteButton }) as HTMLButtonElement;
        expect(remove.disabled).toBe(true);
        await userEvent.click(main().getByLabelText(authStrings.accountPage.deleteUnderstand));
        expect(remove.disabled).toBe(false);
        await userEvent.dblClick(remove);
        expect(holder.deleteAccount).toHaveBeenCalledTimes(1);
        expect(holder.deleteAccount).toHaveBeenCalledWith(true);
        await userEvent.click(main().getByRole("button", { name: authStrings.accountPage.keepAccount }));
        expect(holder.dismissPanel).toHaveBeenCalledTimes(1);
        await userEvent.click(screen.getByRole("button", { name: strings.close }));
        expect(holder.dismissPanel).toHaveBeenCalledTimes(2);
    });

    it("shows recovery codes from Kotlin only while their step is open", async () => {
        const codes = ["RCVR-0001-AAAA", "RCVR-0002-BBBB"];
        const fake = signedInFake();
        const original = fake.app.openAccount;
        fake.app.openAccount = vi.fn(() => {
            const holder = original() as unknown as FakeAccount;
            holder.recoveryCodes.mockImplementation(() =>
                holder.state.get().panel?.kind === AccountPanelKind.RecoveryCodes ? codes : null,
            );
            holder.state.set(
                accountView(AccountPhase.Ready, {
                    panel: panelView(AccountPanelKind.RecoveryCodes, { recoveryCodeCount: 2 }),
                }),
            );
            return holder as never;
        });
        await renderApp("/account", fake);
        expect(await main().findByText(codes[0] ?? "")).toBeTruthy();
        expect(attributeText()).not.toContain("RCVR");
        const holder = account(fake);
        await userEvent.click(main().getByRole("button", { name: authStrings.accountPage.done }));
        expect(holder.dismissPanel).toHaveBeenCalled();
        act(() => holder.state.set(accountView()));
        expect(document.body.textContent).not.toContain("RCVR");
    });

    it("sets a password with Kotlin's limit and clears it on submit", async () => {
        const { holder } = await openAccount(
            accountView(AccountPhase.Ready, { panel: panelView(AccountPanelKind.SetPassword, { changing: true }) }),
        );
        expect(heading().textContent).toBe(authStrings.accountPage.panelTitles.ChangePassword);
        const password = main().getByLabelText(authStrings.auth.password) as HTMLInputElement;
        expect(password.maxLength).toBe(255);
        await userEvent.type(password, `${SECRET}{Enter}{Enter}`);
        expect(holder.setPassword).toHaveBeenCalledTimes(1);
        expect(holder.setPassword).toHaveBeenCalledWith(SECRET);
        expect(password.value).toBe("");
        await userEvent.click(main().getByRole("button", { name: authStrings.accountPage.removePassword }));
        expect(holder.removePassword).toHaveBeenCalled();
        // The password is in none of the places a page leaves things behind. The storage keys are StorageKeysTest's.
        expect(attributeText()).not.toContain(SECRET);
        expect(window.location.href).not.toContain("horse");
        expect(JSON.stringify(window.history.state)).not.toContain("horse");
    });

    it("confirms it's you with a code, a recovery code, or a passkey", async () => {
        const { holder } = await openAccount(
            accountView(AccountPhase.Ready, {
                panel: panelView(AccountPanelKind.StepUp, { withAuthenticator: true, offersPasskey: true }),
            }),
        );
        await userEvent.type(main().getByLabelText(authStrings.auth.code), "123456{Enter}");
        expect(holder.stepUpWithCode).toHaveBeenCalledWith("123456");
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.useMethod.RecoveryCode }));
        const recovery = main().getByLabelText(authStrings.auth.recoveryCode);
        await userEvent.type(recovery, "RCVR-0001-AAAA{Enter}");
        expect(holder.stepUpWithRecoveryCode).toHaveBeenCalledWith("RCVR-0001-AAAA");
        await userEvent.click(main().getByRole("button", { name: authStrings.auth.useMethod.Passkey }));
        expect(holder.stepUpWithPasskey).toHaveBeenCalledTimes(1);
    });

    it("goes to sign-in after Sign in again", async () => {
        const { holder } = await openAccount(
            accountView(AccountPhase.Ready, { panel: panelView(AccountPanelKind.StepUp) }),
        );
        expect(main().getByText(authStrings.accountPage.stepUpRecentNoPasskey)).toBeTruthy();
        await userEvent.click(main().getByRole("button", { name: authStrings.accountPage.signInAgain }));
        expect(holder.signOut).toHaveBeenCalled();
        act(() => holder.state.set(accountView(AccountPhase.Ready, { signedOut: true })));
        await waitFor(() => expect(window.location.pathname).toBe("/sign-in"));
    });

    // The session and the account's own state end the same way but not in a set order, and Settings leaves the
    // address once the session is a guest's, so "Sign in again" has to win in each of the three orders.
    describe("Sign in again, whichever ends first", () => {
        async function startSignInAgain() {
            const opened = await openAccount(
                accountView(AccountPhase.Ready, { panel: panelView(AccountPanelKind.StepUp) }),
            );
            await userEvent.click(main().getByRole("button", { name: authStrings.accountPage.signInAgain }));
            expect(opened.holder.signOut).toHaveBeenCalled();
            return opened;
        }

        it("goes to sign-in when the account page ends first", async () => {
            const { holder, fake } = await startSignInAgain();
            act(() => holder.state.set(accountView(AccountPhase.Ready, { signedOut: true })));
            act(() => fake.session.set(sessionView()));
            await waitFor(() => expect(window.location.pathname).toBe("/sign-in"));
        });

        it("goes to sign-in when both end in the same update", async () => {
            const { holder, fake } = await startSignInAgain();
            act(() => {
                fake.session.set(sessionView());
                holder.state.set(accountView(AccountPhase.Ready, { signedOut: true }));
            });
            await waitFor(() => expect(window.location.pathname).toBe("/sign-in"));
        });

        it("goes to sign-in when the session ends first", async () => {
            const { holder, fake } = await startSignInAgain();
            act(() => fake.session.set(sessionView()));
            act(() => holder.state.set(accountView(AccountPhase.Ready, { signedOut: true })));
            await waitFor(() => expect(window.location.pathname).toBe("/sign-in"));
        });

        it("leaves for Settings, not sign-in, when the session ends some other way", async () => {
            const { holder, fake } = await openAccount();
            act(() => fake.session.set(sessionView()));
            act(() => holder.state.set(accountView(AccountPhase.Ready, { signedOut: true })));
            await waitFor(() => expect(window.location.pathname).toBe("/settings"));
        });
    });

    it("disconnects Google with its kind", async () => {
        const view = accountView();
        const methods = [
            ...view.methods.slice(0, 1),
            methodRow({
                kind: MethodKind.Google,
                title: MethodTitleKind.Google,
                detail: MethodDetailKind.Address,
                address: "player.google@example.com",
                action: MethodActionKind.Remove,
            }),
        ];
        const { holder } = await openAccount(accountView(AccountPhase.Ready, { methods }));
        await userEvent.click(main().getByRole("button", { name: "Remove" }));
        expect(holder.disconnect).toHaveBeenCalledWith(MethodKind.Google);
    });

    it("words each method row from its title, detail and action kinds", async () => {
        // The words are spelled out, because a test that looks them up in the same map as the page proves nothing.
        const cases = [
            {
                row: methodRow({
                    title: MethodTitleKind.EmailNoPassword,
                    action: MethodActionKind.SetPassword,
                    address: "ann@example.test",
                }),
                title: "Email (no password)",
                detail: "ann@example.test",
                action: "Set a password",
            },
            {
                row: methodRow({
                    kind: MethodKind.Google,
                    title: MethodTitleKind.Google,
                    detail: MethodDetailKind.Connected,
                    address: null,
                    action: MethodActionKind.Remove,
                }),
                title: "Google",
                detail: "Connected",
                action: "Remove",
            },
            {
                row: methodRow({
                    kind: MethodKind.Google,
                    title: MethodTitleKind.Google,
                    detail: MethodDetailKind.NotConnected,
                    address: null,
                    action: MethodActionKind.Connect,
                }),
                title: "Google",
                detail: "Not connected",
                action: "Connect",
            },
            {
                row: methodRow({
                    title: MethodTitleKind.EmailAndPassword,
                    detail: MethodDetailKind.NotAdded,
                    address: null,
                    action: MethodActionKind.AddEmail,
                }),
                title: "Email and password",
                detail: "Not added",
                action: "Add email address",
            },
            {
                row: methodRow({
                    kind: MethodKind.Apple,
                    title: MethodTitleKind.Apple,
                    detail: MethodDetailKind.NotConnected,
                    address: null,
                    action: MethodActionKind.Connect,
                }),
                title: "Apple",
                detail: "Not connected",
                action: "Connect",
            },
        ];
        for (const { row, title, detail, action } of cases) {
            await openAccount(accountView(AccountPhase.Ready, { methods: [row] }));
            const line = main().getByText(title).closest(".bd-account-row") as HTMLElement;
            expect(within(line).getByText(detail), `${row.title.name} detail`).toBeTruthy();
            expect(within(line).getByRole("button", { name: action }), `${row.title.name} action`).toBeTruthy();
            cleanup();
        }
    });

    it("sends the kind of the row whose Remove was pressed", async () => {
        const methods = [
            methodRow({
                kind: MethodKind.Google,
                title: MethodTitleKind.Google,
                action: MethodActionKind.Remove,
            }),
        ];
        const { holder } = await openAccount(accountView(AccountPhase.Ready, { methods }));
        await userEvent.click(main().getByRole("button", { name: authStrings.accountPage.methodActions.Remove }));
        expect(holder.disconnect).toHaveBeenCalledWith(MethodKind.Google);
        expect(holder.showSetPassword).not.toHaveBeenCalled();
    });

    describe("the Passkeys card", () => {
        const words = authStrings.accountPage;

        async function open(overrides: Parameters<typeof accountView>[1]) {
            return openAccount(accountView(AccountPhase.Ready, overrides));
        }

        it("offers Try again and no Add when the list could not be read", async () => {
            const { holder } = await open({ passkeyAdd: PasskeyAddKind.Unread, passkeyNote: null });
            expect(main().getByText(words.passkeysUnread)).toBeTruthy();
            expect(main().queryByRole("button", { name: words.addPasskey })).toBeNull();
            await userEvent.click(main().getByRole("button", { name: authStrings.auth.tryAgain }));
            expect(holder.reload).toHaveBeenCalledTimes(1);
            expect(holder.addPasskey).not.toHaveBeenCalled();
        });

        it("offers Add with the hint of its note", async () => {
            const notes = [
                { note: PasskeyNoteKind.NoneYet, text: "None yet" },
                { note: PasskeyNoteKind.Opening, text: "Opening…" },
                { note: PasskeyNoteKind.Saving, text: "Saving…" },
            ];
            for (const { note, text } of notes) {
                const { holder } = await open({ passkeyAdd: PasskeyAddKind.Offered, passkeyNote: note });
                expect(main().getByText(text), note.name).toBeTruthy();
                await userEvent.click(main().getByRole("button", { name: words.addPasskey }));
                expect(holder.addPasskey).toHaveBeenCalledTimes(1);
                cleanup();
            }
        });

        it("offers Add with no hint when passkeys are listed and none is under way", async () => {
            await open({
                passkeyAdd: PasskeyAddKind.Offered,
                passkeyNote: null,
                passkeys: [passkeyRow({ id: "pk1", name: "MacBook" })],
            });
            expect(main().getByRole("button", { name: words.addPasskey })).toBeTruthy();
            for (const note of Object.values(words.passkeyNotes)) expect(main().queryByText(note)).toBeNull();
        });

        it("says this browser cannot add one, with no Add", async () => {
            await open({ passkeyAdd: PasskeyAddKind.Unsupported, passkeyNote: null });
            expect(main().getByText(words.passkeysUnsupported)).toBeTruthy();
            expect(main().queryByRole("button", { name: words.addPasskey })).toBeNull();
        });

        it("shows no Add and no hint when it is hidden", async () => {
            await open({
                passkeyAdd: PasskeyAddKind.Hidden,
                passkeyNote: null,
                passkeys: [passkeyRow({ id: "pk1", name: "MacBook" })],
            });
            expect(main().queryByRole("button", { name: words.addPasskey })).toBeNull();
            expect(main().queryByText(words.passkeysUnsupported)).toBeNull();
            expect(main().queryByText(words.passkeysUnread)).toBeNull();
            expect(main().getByRole("button", { name: "Remove MacBook" })).toBeTruthy();
        });

        it("holds the passkey rows and the add row in the two-step card, with the authenticator", async () => {
            await open({
                passkeyAdd: PasskeyAddKind.Offered,
                passkeyNote: null,
                passkeys: [passkeyRow({ id: "pk1", name: "MacBook" })],
            });
            const card = within(main().getByRole("region", { name: settingsStrings.twoStep }));
            expect(card.getByRole("heading", { level: 3, name: settingsStrings.twoStep })).toBeTruthy();
            expect(card.getByText(words.authenticator)).toBeTruthy();
            expect(card.getByRole("button", { name: "Remove MacBook" })).toBeTruthy();
            expect(card.getByRole("button", { name: words.addPasskey })).toBeTruthy();
            const methods = within(main().getByRole("region", { name: words.methods }));
            expect(methods.queryByRole("button", { name: "Remove MacBook" })).toBeNull();
            expect(methods.queryByRole("button", { name: words.addPasskey })).toBeNull();
        });

        it("lists the unread line first, then the passkeys, then Add last", async () => {
            const titles = () =>
                [
                    ...main()
                        .getByRole("region", { name: settingsStrings.twoStep })
                        .querySelectorAll(".bd-account-row__title"),
                ]
                    .map((title) => title.textContent)
                    .filter((title) => title !== words.authenticator && title !== words.recoveryCodes);
            await open({
                passkeyAdd: PasskeyAddKind.Unread,
                passkeyNote: null,
                passkeys: [passkeyRow({ id: "pk1", name: "MacBook" }), passkeyRow({ id: "pk2", name: "Phone" })],
            });
            expect(titles()).toEqual([words.passkeysUnread, "MacBook", "Phone"]);
            cleanup();

            await open({
                passkeyAdd: PasskeyAddKind.Offered,
                passkeyNote: null,
                passkeys: [passkeyRow({ id: "pk1", name: "MacBook" }), passkeyRow({ id: "pk2", name: "Phone" })],
            });
            expect(titles()).toEqual(["MacBook", "Phone", words.addPasskey]);
            cleanup();

            await open({
                passkeyAdd: PasskeyAddKind.Unsupported,
                passkeyNote: null,
                passkeys: [passkeyRow({ id: "pk1", name: "MacBook" })],
            });
            expect(titles()).toEqual(["MacBook", words.passkeysUnsupported]);
        });

        it("shows no passkey row when nothing is offered and nothing is listed, and keeps the rest of the card", async () => {
            await open({ passkeyAdd: PasskeyAddKind.Hidden, passkeyNote: null, passkeys: [] });
            expect(main().queryByText(words.passkeys)).toBeNull();
            expect(main().queryByRole("button", { name: words.addPasskey })).toBeNull();
            expect(main().getByRole("region", { name: settingsStrings.twoStep })).toBeTruthy();
            expect(main().getByRole("region", { name: words.devices })).toBeTruthy();
        });

        it("gives every row of every card the same height", async () => {
            await open({
                passkeyAdd: PasskeyAddKind.Offered,
                passkeyNote: PasskeyNoteKind.NoneYet,
                passkeys: [passkeyRow({ id: "pk1", name: "MacBook" })],
            });
            expect(
                main().queryByRole("region", { name: words.devices })?.querySelector(".bd-account-row--compact"),
            ).toBe(null);
        });

        it("is the Passkeys line with Add passkey while there are none, and announces what adding is doing", async () => {
            const notes = [
                { note: PasskeyNoteKind.NoneYet, text: "None yet" },
                { note: PasskeyNoteKind.Opening, text: "Opening…" },
                { note: PasskeyNoteKind.Saving, text: "Saving…" },
            ];
            for (const { note, text } of notes) {
                await open({ passkeyAdd: PasskeyAddKind.Offered, passkeyNote: note });
                const pill = main().getByRole("button", { name: words.addPasskey });
                expect(pill.textContent, note.name).toBe(words.addPasskey);
                expect(main().getByText(text).getAttribute("aria-live"), note.name).toBe("polite");
                expect(main().getByText(words.passkeys, { selector: ".bd-account-row__title" })).toBeTruthy();
                cleanup();
            }
        });

        it("shows Add on the pill, named Add passkey, under the passkeys that are listed", async () => {
            await open({
                passkeyAdd: PasskeyAddKind.Offered,
                passkeyNote: PasskeyNoteKind.Saving,
                passkeys: [passkeyRow({ id: "pk1", name: "MacBook" })],
            });
            const pill = main().getByRole("button", { name: words.addPasskey });
            expect(pill.textContent).toBe(words.add);
            expect(words.add).toBe("Add");
            expect(main().getByText(words.addPasskey, { selector: ".bd-account-row__title" })).toBeTruthy();
        });

        it("says Remove and Sign out for the item on the screen reader's name, from the generated words", () => {
            expect(words.removePasskey).toBe(accountRemoveNamed);
            expect(words.signOutDeviceNamed).toBe(accountSignOutDeviceNamed);
            expect(words.removePasskey("MacBook")).toBe("Remove MacBook");
            expect(words.signOutDeviceNamed("Pixel 9")).toBe("Sign out Pixel 9");
        });

        it("names this device only on a row that marks it", async () => {
            await open({
                passkeyAdd: PasskeyAddKind.Hidden,
                passkeyNote: null,
                passkeys: [
                    passkeyRow({ id: "pk1", name: "MacBook", marksThisDevice: true }),
                    passkeyRow({ id: "pk2", name: "Phone", addedOn: "Dec 2, 2026", lastUsedOn: "Dec 8, 2026" }),
                    passkeyRow({ id: "pk3", name: "Laptop", kind: PasskeyKindKey.ThisDevice, addedOn: null }),
                ],
            });
            expect(main().getByText(/^This device · Synced passkey · Added Dec 1, 2026/)).toBeTruthy();
            expect(main().getByText(/^Synced passkey · Added Dec 2, 2026/)).toBeTruthy();
            expect(main().queryByText(/This device · Synced passkey · Added Dec 2, 2026/)).toBeNull();
            expect(main().getByText(new RegExp(words.passkeyLastUsed("Dec 8, 2026")))).toBeTruthy();
            expect(main().getAllByText(words.passkeyNeverUsed, { exact: false }).length).toBeGreaterThan(0);
        });
    });

    it("adds an email address with a code", async () => {
        const { holder } = await openAccount(
            accountView(AccountPhase.Ready, { panel: panelView(AccountPanelKind.AddEmail) }),
        );
        const email = main().getByLabelText(authStrings.auth.email) as HTMLInputElement;
        expect(email.maxLength).toBe(254);
        await userEvent.type(email, "new@example.com{Enter}");
        expect(holder.addEmailStart).toHaveBeenCalledWith("new@example.com");
        act(() =>
            holder.state.set(
                accountView(AccountPhase.Ready, {
                    panel: panelView(AccountPanelKind.AddEmail, { codeSentTo: "new@example.com" }),
                }),
            ),
        );
        await userEvent.type(main().getByLabelText(authStrings.auth.code), "246810{Enter}");
        expect(holder.addEmailVerify).toHaveBeenCalledWith("246810");
    });
});
