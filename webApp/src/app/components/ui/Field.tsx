// SPDX-License-Identifier: MPL-2.0

import { type InputHTMLAttributes, type Ref, useId } from "react";
import { Icon } from "./Icon";

export interface FieldProps extends Omit<InputHTMLAttributes<HTMLInputElement>, "maxLength" | "id"> {
    label: string;
    /** From Kotlin's rules for this field; every field has one. */
    maxLength: number;
    /** Shown after the label when the field can stay empty. */
    optionalText?: string;
    hint?: string;
    /** The problem with the value, shown under the field and announced. */
    error?: string | null;
    ref?: Ref<HTMLInputElement>;
}

/**
 * A text field with its label above it. Hover and focus change only the border; an invalid field gets the danger
 * border, and its problem sits under it with an icon, tied to the field and announced politely.
 */
export function Field({ label, optionalText, hint, error, className, ref, ...rest }: FieldProps) {
    const id = useId();
    const hintId = `${id}-hint`;
    const errorId = `${id}-error`;
    const describedBy = [hint ? hintId : null, error ? errorId : null].filter(Boolean).join(" ");
    return (
        <div className={className ? `bd-field ${className}` : "bd-field"}>
            <label className="bd-field__label" htmlFor={id}>
                {label}
                {optionalText && <span className="bd-field__optional"> {optionalText}</span>}
            </label>
            <input
                {...rest}
                ref={ref}
                id={id}
                className="bd-field__input"
                aria-invalid={error ? true : undefined}
                aria-describedby={describedBy || undefined}
            />
            {hint && (
                <p id={hintId} className="bd-field__hint">
                    {hint}
                </p>
            )}
            <p id={errorId} className="bd-field__error" aria-live="polite">
                {error && (
                    <>
                        <Icon className="bd-field__error-icon" name="alert" size={16} strokeWidth={1.9} />
                        <span>{error}</span>
                    </>
                )}
            </p>
        </div>
    );
}
