// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { LINK_KIND_ATTRIBUTE, linkKind, listenForLinkOpens } from "../analytics/linkOpens";

/** A link as the page draws one: with an icon and a label inside it when asked, and a kind mark when it has one. */
function anchor(
    id: string,
    href: string | null,
    options: { svg?: boolean; label?: string; kind?: string } = {},
): HTMLAnchorElement {
    const link = document.createElement("a");
    link.id = id;
    if (href !== null) link.setAttribute("href", href);
    if (options.kind) link.setAttribute(LINK_KIND_ATTRIBUTE, options.kind);
    if (options.svg) {
        const icon = document.createElementNS("http://www.w3.org/2000/svg", "svg");
        icon.append(Object.assign(document.createElementNS("http://www.w3.org/2000/svg", "path"), { id: "icon" }));
        link.append(icon);
    }
    if (options.label)
        link.append(Object.assign(document.createElement("span"), { id: "label", textContent: options.label }));
    return link;
}

/** The listener that tells the shared code about links that are followed: what it hears and what it never touches. */
describe("Opened links", () => {
    const linkOpened = vi.fn<(address: string, kind: string | null) => void>();
    let stop = () => {};

    beforeEach(() => {
        linkOpened.mockReset();
        stop = listenForLinkOpens({ linkOpened });
        document.body.replaceChildren(
            anchor("discord", "https://discord.gg/XawnYAVdzj", { svg: true, label: "Discord" }),
            anchor("claim", "https://store.example/claim", { kind: "giveaway" }),
            anchor("inside", "/games/7"),
            anchor("bare", null),
            Object.assign(document.createElement("button"), { id: "button", type: "button" }),
        );
    });

    afterEach(() => {
        stop();
        document.body.replaceChildren();
    });

    const at = (id: string) => document.getElementById(id) as HTMLElement;
    const aux = (id: string, button: number) =>
        at(id).dispatchEvent(new MouseEvent("auxclick", { bubbles: true, cancelable: true, button }));

    it("hears a click on a link, or on anything inside it, with the address as written and the marked kind", () => {
        at("discord").click();
        at("icon").dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true }));
        at("label").click();
        at("claim").click();
        expect(linkOpened.mock.calls).toEqual([
            ["https://discord.gg/XawnYAVdzj", null],
            ["https://discord.gg/XawnYAVdzj", null],
            ["https://discord.gg/XawnYAVdzj", null],
            ["https://store.example/claim", "giveaway"],
        ]);
    });

    it("hears the middle button once and never the right one, which also raises auxclick", () => {
        aux("discord", 1);
        aux("discord", 2);
        aux("discord", 0);
        aux("discord", 3);
        expect(linkOpened.mock.calls).toEqual([["https://discord.gg/XawnYAVdzj", null]]);
    });

    it("hears nothing for a button, for text, for a link without an address, or for a right-button click event", () => {
        at("button").click();
        document.body.click();
        at("bare").click();
        at("discord").dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true, button: 2 }));
        expect(linkOpened).not.toHaveBeenCalled();
    });

    it("hears nothing for a click that a handler prevented, as the app's own links are", () => {
        const prevent = (event: Event) => event.preventDefault();
        at("inside").addEventListener("click", prevent);
        at("inside").click();
        document.body.addEventListener("click", prevent);
        at("discord").click();
        document.body.removeEventListener("click", prevent);
        expect(linkOpened).not.toHaveBeenCalled();
    });

    it("never prevents the link, and leaves the click to every other listener", () => {
        const later = vi.fn();
        document.addEventListener("click", later);
        const event = new MouseEvent("click", { bubbles: true, cancelable: true });
        at("discord").dispatchEvent(event);
        document.removeEventListener("click", later);
        expect(event.defaultPrevented).toBe(false);
        expect(later).toHaveBeenCalledTimes(1);
    });

    it("never throws into the page when the shared code does", () => {
        linkOpened.mockImplementation(() => {
            throw new Error("boom");
        });
        const errors: unknown[] = [];
        const onError = (error: ErrorEvent) => errors.push(error);
        window.addEventListener("error", onError);
        const event = new MouseEvent("click", { bubbles: true, cancelable: true });
        expect(() => at("discord").dispatchEvent(event)).not.toThrow();
        window.removeEventListener("error", onError);
        expect(errors).toEqual([]);
        expect(event.defaultPrevented).toBe(false);
    });

    it("stops listening when it is stopped, and stopping twice is harmless", () => {
        stop();
        stop();
        at("discord").click();
        aux("discord", 1);
        expect(linkOpened).not.toHaveBeenCalled();
    });

    it("marks a link with the attribute the listener reads", () => {
        expect(linkKind("store")).toEqual({ [LINK_KIND_ATTRIBUTE]: "store" });
        expect(LINK_KIND_ATTRIBUTE).toBe("data-link-kind");
    });
});
