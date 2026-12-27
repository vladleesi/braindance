// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type InputHTMLAttributes, type ReactNode, type RefObject, useRef, useState } from "react";
import { classes } from "../ui/classes";
import { Field } from "../ui/Field";
import { Icon } from "../ui/Icon";
import { authStrings } from "./authStrings";

interface FieldTextProps {
    label: string;
    /** From Kotlin's rules for this field. */
    maxLength: number;
    /** A decorative character before the text, such as "@". */
    prefixText?: string | undefined;
    /** At the end of the label row, such as "Forgot password?". */
    labelAction?: ReactNode;
    /** Under the field and tied to it, such as the password requirement. */
    hint?: ReactNode;
    /** The problem with the value: shown under the field, tied to it, and announced. */
    error?: string | null | undefined;
}

type InputProps = Omit<
    InputHTMLAttributes<HTMLInputElement>,
    "id" | "maxLength" | "value" | "defaultValue" | "onChange" | "onInput" | "type" | "className"
>;

/** An address or a username, which the page may keep while the step is open. */
export function TextField({
    value,
    onValue,
    ref,
    email = false,
    ...rest
}: FieldTextProps &
    InputProps & {
        value: string;
        onValue: (value: string) => void;
        email?: boolean;
        ref?: RefObject<HTMLInputElement | null>;
    }) {
    return (
        <Field
            {...rest}
            ref={ref}
            type={email ? "email" : "text"}
            value={value}
            onChange={(event) => onValue(event.target.value)}
        />
    );
}

/**
 * A field for a password or a code. What is typed stays in the input element alone: React keeps no copy, and the
 * element's value attribute stays empty, so the value is in no state, attribute, or selector. The step reads it with
 * [take] when it submits and empties the field with [clear].
 */
export interface Secret {
    ref: RefObject<HTMLInputElement | null>;
    take: () => string;
    clear: () => void;
}

export function useSecret(): Secret {
    const ref = useRef<HTMLInputElement>(null);
    return {
        ref,
        take: () => ref.current?.value ?? "",
        clear: () => {
            if (ref.current) ref.current.value = "";
        },
    };
}

interface SecretInputProps extends FieldTextProps, InputProps {
    secret: Secret;
    /** Called with the field's text after each change, for the step to work out what it allows. */
    onValue: (value: string) => void;
}

/**
 * A password. It is hidden, with the design's button to show it while typing. The step hides it again when it submits
 * the password.
 */
export function SecretField({
    secret,
    onValue,
    revealed,
    onRevealed,
    ...rest
}: SecretInputProps & { revealed: boolean; onRevealed: (revealed: boolean) => void }) {
    return (
        <Field
            {...rest}
            ref={secret.ref}
            onInput={(event) => onValue(event.currentTarget.value)}
            autoCapitalize="none"
            autoCorrect="off"
            spellCheck={false}
            reveal={{ label: authStrings.auth.showPassword, shown: revealed, onChange: onRevealed }}
        />
    );
}

/** A recovery code, kept like a password: only in the input. */
export function RecoveryField({ secret, onValue, ...rest }: SecretInputProps) {
    return (
        <Field
            {...rest}
            ref={secret.ref}
            type="text"
            onInput={(event) => onValue(event.currentTarget.value)}
            autoComplete="one-time-code"
            autoCapitalize="none"
            autoCorrect="off"
            spellCheck={false}
        />
    );
}

/**
 * A 6-digit code from an email or the authenticator app, in large spaced digits. [sanitize] is Kotlin's rule: what it
 * drops is taken out of the field as it is typed.
 */
export function CodeField({
    label = authStrings.auth.code,
    secret,
    onValue,
    sanitize,
    ...rest
}: Omit<SecretInputProps, "label"> & { label?: string; sanitize: (text: string) => string }) {
    return (
        <Field
            {...rest}
            label={label}
            ref={secret.ref}
            code
            type="text"
            inputMode="numeric"
            autoComplete="one-time-code"
            autoCapitalize="none"
            autoCorrect="off"
            spellCheck={false}
            onInput={(event) => {
                const input = event.currentTarget;
                const clean = sanitize(input.value);
                if (clean !== input.value) input.value = clean;
                onValue(clean);
            }}
        />
    );
}

/**
 * The address a password belongs to, in a field password managers read, so they save and fill the password with it.
 * The address already shows on the step, so this field stays out of sight, out of the Tab order, and away from screen
 * readers.
 */
export function AccountNameForManagers({ email }: { email: string }) {
    return (
        <input
            className="bd-visually-hidden bd-auth-username"
            type="email"
            name="username"
            autoComplete="username"
            value={email}
            readOnly
            tabIndex={-1}
            aria-hidden="true"
        />
    );
}

/** A new password's requirement, ticked once it holds. The tick and the words say so, never colour alone. */
export function PasswordRule({ met, length }: { met: boolean; length: number }) {
    return (
        <div className="bd-auth-rule">
            <span className={classes("bd-auth-rule__line", met && "is-met")}>
                <span className="bd-auth-rule__tick" aria-hidden="true">
                    {met && <Icon name="check" size={16} strokeWidth={2.2} />}
                </span>
                {authStrings.auth.passwordRule(length)}
                <span className="bd-visually-hidden">
                    {". "}
                    {met ? authStrings.auth.passwordRuleMet : authStrings.auth.passwordRuleUnmet}
                </span>
            </span>
            <span className="bd-auth-rule__hint">{authStrings.auth.passwordRuleHint}</span>
        </div>
    );
}

/**
 * What a secret field allows, such as whether the code is whole, worked out as it is typed, so the page never keeps the
 * text itself. The count of edits lets a submission guard open again when the person types.
 */
export function useTyped<T>(initial: T): [T, (next: T) => void, number] {
    const [state, setState] = useState({ value: initial, edits: 0 });
    return [state.value, (value: T) => setState((current) => ({ value, edits: current.edits + 1 })), state.edits];
}

/** Whether the password is shown, which the step resets when it submits or leaves. */
export function useReveal(): [boolean, (revealed: boolean) => void] {
    return useState(false);
}
