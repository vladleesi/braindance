// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/**
 * Scrolls so that a message can be read from its first line. Taking the focus alone does not: in a small window, or
 * with large text, the browser puts the middle of what has it in view and leaves the start above.
 */
export function bringIntoView(message: Element | null | undefined): void {
    message?.scrollIntoView?.({ block: "nearest" });
    // What is taller than the window is met at its end that way.
    if (message && message.getBoundingClientRect().top < 0) message.scrollIntoView?.({ block: "start" });
}
