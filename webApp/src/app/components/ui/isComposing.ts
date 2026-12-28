// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** The key code browsers give a key press that an input method takes, whatever the key was. */
const INPUT_METHOD_KEY_CODE = 229;

/**
 * Whether a key press belongs to an input method that is composing text, such as the Enter that confirms a Japanese
 * word. A field must not act on such a press. Safari ends the composition before it reports that Enter, so there only
 * the key code still tells.
 */
export function isComposing(event: KeyboardEvent): boolean {
    return event.isComposing || event.keyCode === INPUT_METHOD_KEY_CODE;
}
