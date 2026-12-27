// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type InputHTMLAttributes, type ReactNode, type Ref, useId } from "react";
import { classes } from "./classes";
import { Icon } from "./Icon";
import "./formControls.css";

/** A button inside the field that shows what is typed, such as a password. */
export interface FieldReveal {
    /** The button's accessible name. It stays the same while [shown] changes, since `aria-pressed` carries the state. */
    label: string;
    shown: boolean;
    onChange: (shown: boolean) => void;
}

export interface FieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, "maxLength" | "id"> {
    label: string;
    /**
     * From Kotlin's rules for this field. A field whose backend counts after Unicode normalization has none: what is
     * typed may measure up to four times what it counts as, so cutting it could cut text the backend accepts.
     */
    maxLength?: number | undefined;
    /** A decorative character before the text, such as the @ of a username. It is hidden from screen readers. */
    prefixText?: string | undefined;
    /** At the end of the label row and outside the label, so it stays out of the input's accessible name. */
    labelAction?: ReactNode;
    /** Under the field and tied to it. A node may hold a block, such as a requirement list. */
    hint?: ReactNode;
    /** The problem with the value, shown under the field and announced. */
    error?: string | null | undefined;
    /** Large, spaced digits, for a code. */
    code?: boolean | undefined;
    /** Adds the button that shows the value. The field then sets the input's `type` itself. */
    reveal?: FieldReveal | undefined;
    /** On the field's wrapper, not on the input. */
    className?: string | undefined;
    ref?: Ref<HTMLInputElement> | undefined;
}

/**
 * A text field with its label above it. Hover and focus change only the border, and an invalid field gets the danger
 * border. The problem's line is always in the page and live, so a new problem is announced, and the input is marked
 * invalid and described by it. The field never reads or keeps the value, so a caller can leave it uncontrolled for a
 * secret. `type` is the caller's, since the keyboard and autofill depend on it, except under [reveal].
 */
export function Field({
    label,
    prefixText,
    labelAction,
    hint,
    error,
    code,
    reveal,
    className,
    ref,
    ...rest
}: FieldProps) {
    const id = useId();
    const hintId = `${id}-hint`;
    const errorId = `${id}-error`;
    const describedBy = [hint ? hintId : null, error ? errorId : null].filter(Boolean).join(" ");
    return (
        <div className={classes("bd-field", className)}>
            <div className="bd-field__label-row">
                <label className="bd-field__label" htmlFor={id}>
                    {label}
                </label>
                {labelAction}
            </div>
            <div className="bd-field__box">
                {prefixText && (
                    <span className="bd-field__prefix" aria-hidden="true">
                        {prefixText}
                    </span>
                )}
                <input
                    {...rest}
                    ref={ref}
                    id={id}
                    type={reveal ? (reveal.shown ? "text" : "password") : rest.type}
                    className={classes(
                        "bd-field__input",
                        reveal && "bd-field__input--trailing",
                        prefixText && "bd-field__input--prefixed",
                        code && "bd-field__input--code",
                    )}
                    aria-invalid={error ? true : undefined}
                    aria-describedby={describedBy || undefined}
                />
                {reveal && (
                    <button
                        type="button"
                        className="bd-field__reveal"
                        aria-label={reveal.label}
                        aria-pressed={reveal.shown}
                        disabled={rest.disabled}
                        onClick={() => reveal.onChange(!reveal.shown)}
                    >
                        <Icon name={reveal.shown ? "eyeOff" : "eye"} size={20} strokeWidth={1.7} />
                    </button>
                )}
            </div>
            {hint ? (
                <div id={hintId} className="bd-field__hint">
                    {hint}
                </div>
            ) : null}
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
