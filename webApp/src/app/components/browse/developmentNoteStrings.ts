// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * The stage of development the note on Home talks about, and what the browser keeps when the note is closed. A new
 * stage, such as the iOS alpha, is a change of this word together with the words below, never an ordinary release,
 * so the note comes back once with its new message. The note goes at version 1.0.
 */
export const developmentStage = "android-alpha";

/** The words of the development note on Home, as the WebHome boards write them. They load with Home's chunk. */
export const developmentNoteStrings = {
    label: "Development status",
    tag: "In development",
    title: "Braindance is still being built",
    text:
        "Web, Android and iOS are all on the road to version 1.0. " +
        "New things land often, and you may meet a rough edge here and there.",
    textShort: "Web, Android and iOS are on the road to version 1.0. Expect new things often and the odd rough edge.",
    roadmap: "See the roadmap",
    alphaStrap: "Android alpha",
    alphaTitle: "Try the Android app early",
    alphaText:
        "The alpha is open on Discord. Join, get the build and say what you think. iOS follows once Android settles.",
    alphaTextShort: "Open on Discord. iOS follows once Android settles.",
    join: "Join the Android alpha",
    hide: "Hide this note",
};
