// SPDX-License-Identifier: MPL-2.0

import { type InputHTMLAttributes, type ReactNode, type RefObject, useId, useRef, useState } from "react";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { authStrings } from "./authStrings";

interface FieldTextProps {
    label: string;
    /** From Kotlin's rules for this field. */
    maxLength: number;
    /** After the label, such as "(optional)". */
    optionalText?: string | undefined;
    /** At the end of the label row, such as "Forgot password?". */
    labelAction?: ReactNode;
    /** Under the field and tied to it, such as the password requirement. */
    hint?: ReactNode;
    /** The problem with the value: shown under the field, tied to it, and announced. */
    error?: string | null | undefined;
}

type InputProps = Omit<
    InputHTMLAttributes<HTMLInputElement>,
    "id" | "maxLength" | "value" | "defaultValue" | "onChange" | "onInput" | "type"
>;

/**
 * A sign-in or Account field: the label above, the input, a hint, and its problem. The problem's line is always in the
 * page and live, so a new problem is announced, and the field is marked invalid and described by it.
 */
function FieldFrame({
    label,
    optionalText,
    labelAction,
    hint,
    error,
    input,
    trailing,
}: Omit<FieldTextProps, "maxLength"> & {
    input: (ids: { id: string; describedBy: string | undefined }) => ReactNode;
    trailing?: ReactNode;
}) {
    const id = useId();
    const hintId = `${id}-hint`;
    const errorId = `${id}-error`;
    const describedBy = [hint ? hintId : null, error ? errorId : null].filter(Boolean).join(" ") || undefined;
    return (
        <div className="bd-field bd-auth-field">
            <div className="bd-auth-field__label-row">
                <label className="bd-field__label" htmlFor={id}>
                    {label}
                    {optionalText && <span className="bd-field__optional"> {optionalText}</span>}
                </label>
                {labelAction}
            </div>
            <div className={classes("bd-auth-field__box", trailing !== undefined && "bd-auth-field__box--trailing")}>
                {input({ id, describedBy })}
                {trailing}
            </div>
            {hint && (
                <div id={hintId} className="bd-auth-field__hint">
                    {hint}
                </div>
            )}
            <p id={errorId} className="bd-field__error" aria-live="polite">
                {error && (
                    <>
                        <Icon className="bd-field__error-icon" name="alert" size={16} strokeWidth={2} />
                        <span>{error}</span>
                    </>
                )}
            </p>
        </div>
    );
}

/** An address or a name, which the page may keep while the step is open. */
export function TextField({
    label,
    maxLength,
    value,
    onValue,
    optionalText,
    labelAction,
    hint,
    error,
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
        <FieldFrame
            label={label}
            optionalText={optionalText}
            labelAction={labelAction}
            hint={hint}
            error={error}
            input={({ id, describedBy }) => (
                <input
                    {...rest}
                    ref={ref}
                    id={id}
                    type={email ? "email" : "text"}
                    className="bd-field__input"
                    maxLength={maxLength}
                    value={value}
                    onChange={(event) => onValue(event.target.value)}
                    aria-invalid={error ? true : undefined}
                    aria-describedby={describedBy}
                />
            )}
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
 * A password. It is hidden, with the design's button to show it while typing; it hides again when the step submits
 * it.
 */
export function SecretField({
    label,
    maxLength,
    secret,
    onValue,
    labelAction,
    hint,
    error,
    revealed,
    onRevealed,
    ...rest
}: SecretInputProps & { revealed: boolean; onRevealed: (revealed: boolean) => void }) {
    return (
        <FieldFrame
            label={label}
            labelAction={labelAction}
            hint={hint}
            error={error}
            input={({ id, describedBy }) => (
                <input
                    {...rest}
                    ref={secret.ref}
                    id={id}
                    type={revealed ? "text" : "password"}
                    className="bd-field__input bd-auth-field__input--trailing"
                    maxLength={maxLength}
                    onInput={(event) => onValue(event.currentTarget.value)}
                    autoCapitalize="none"
                    autoCorrect="off"
                    spellCheck={false}
                    aria-invalid={error ? true : undefined}
                    aria-describedby={describedBy}
                />
            )}
            trailing={
                <button
                    type="button"
                    className="bd-auth-field__reveal"
                    aria-label={authStrings.auth.showPassword}
                    aria-pressed={revealed}
                    disabled={rest.disabled}
                    onClick={() => onRevealed(!revealed)}
                >
                    <Icon name={revealed ? "eyeOff" : "eye"} size={20} strokeWidth={1.7} />
                </button>
            }
        />
    );
}

/** A recovery code, kept like a password: only in the input. */
export function RecoveryField({ label, maxLength, secret, onValue, hint, error, ...rest }: SecretInputProps) {
    return (
        <FieldFrame
            label={label}
            hint={hint}
            error={error}
            input={({ id, describedBy }) => (
                <input
                    {...rest}
                    ref={secret.ref}
                    id={id}
                    type="text"
                    className="bd-field__input"
                    maxLength={maxLength}
                    onInput={(event) => onValue(event.currentTarget.value)}
                    autoComplete="one-time-code"
                    autoCapitalize="none"
                    autoCorrect="off"
                    spellCheck={false}
                    aria-invalid={error ? true : undefined}
                    aria-describedby={describedBy}
                />
            )}
        />
    );
}

/**
 * A 6-digit code from an email or the authenticator app, in large spaced digits. [sanitize] is Kotlin's rule: what it
 * drops is taken out of the field as it is typed.
 */
export function CodeField({
    label = authStrings.auth.code,
    maxLength,
    secret,
    onValue,
    sanitize,
    hint,
    error,
    ...rest
}: Omit<SecretInputProps, "label"> & { label?: string; sanitize: (text: string) => string }) {
    return (
        <FieldFrame
            label={label}
            hint={hint}
            error={error}
            input={({ id, describedBy }) => (
                <input
                    {...rest}
                    ref={secret.ref}
                    id={id}
                    type="text"
                    inputMode="numeric"
                    autoComplete="one-time-code"
                    autoCapitalize="none"
                    autoCorrect="off"
                    spellCheck={false}
                    className="bd-field__input bd-auth-field__code"
                    maxLength={maxLength}
                    onInput={(event) => {
                        const input = event.currentTarget;
                        const clean = sanitize(input.value);
                        if (clean !== input.value) input.value = clean;
                        onValue(clean);
                    }}
                    aria-invalid={error ? true : undefined}
                    aria-describedby={describedBy}
                />
            )}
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
