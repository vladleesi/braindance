// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { useState } from "react";
import { describe, expect, it, vi } from "vitest";
import { Switch } from "../components/ui/Switch";

function Saving() {
    const [on, setOn] = useState(true);
    return <Switch checked={on} aria-label="Public profile" onChange={() => setOn(!on)} />;
}

describe("Switch", () => {
    it("is a switch with a name, and says its state through aria-checked", () => {
        render(<Switch checked aria-label="Show my games" onChange={() => {}} />);

        const control = screen.getByRole("switch", { name: "Show my games" });
        expect(control.getAttribute("aria-checked")).toBe("true");
        expect(control.tagName).toBe("BUTTON");
        expect(control.className).toContain("is-on");
    });

    it("asks for the opposite state on a press and on Space or Enter, and never flips itself", async () => {
        const onChange = vi.fn();
        render(<Switch checked={false} aria-label="Show my wishlist" onChange={onChange} />);
        const control = screen.getByRole("switch", { name: "Show my wishlist" });

        await userEvent.click(control);
        control.focus();
        await userEvent.keyboard(" ");
        await userEvent.keyboard("{Enter}");

        expect(onChange).toHaveBeenCalledTimes(3);
        expect(onChange.mock.calls.map(([asked]) => asked)).toEqual([true, true, true]);
        // The caller owns the state: it did not change, so the switch shows what it was given.
        expect(control.getAttribute("aria-checked")).toBe("false");
    });

    it("follows the caller's state, so a save that fails can put it back", async () => {
        render(<Saving />);
        const control = screen.getByRole("switch", { name: "Public profile" });

        await userEvent.click(control);
        expect(control.getAttribute("aria-checked")).toBe("false");
        await userEvent.click(control);
        expect(control.getAttribute("aria-checked")).toBe("true");
    });

    it("is not a submit button inside a form", async () => {
        const onSubmit = vi.fn((event: { preventDefault: () => void }) => event.preventDefault());
        render(
            <form onSubmit={onSubmit}>
                <Switch checked={false} aria-label="Show my games" onChange={() => {}} />
            </form>,
        );

        await userEvent.click(screen.getByRole("switch"));

        expect(onSubmit).not.toHaveBeenCalled();
    });

    it("answers a press 6 px above and below the drawn track, which makes a 52 by 44 press area", () => {
        // jsdom has no layout, so the rule is read as the style sheet states it, as the other style tests do.
        const css = readFileSync(resolve(import.meta.dirname, "../components/ui/formControls.css"), "utf8");
        const track = css.match(/\n\.bd-switch \{([^}]*)\}/)?.[1] ?? "";
        const area = css.match(/\n\.bd-switch::after \{([^}]*)\}/)?.[1] ?? "";

        const side = (name: string) => Number(new RegExp(`${name}: (\\d+)px;`).exec(track)?.[1]);
        const width = side("width");
        const height = side("height");
        const reach = Number(/inset: -(\d+)px 0;/.exec(area)?.[1]);

        expect(track).toContain("position: relative;");
        expect(area).toContain("position: absolute;");
        expect(width).toBe(52);
        expect(height + 2 * reach).toBeGreaterThanOrEqual(44);
        expect(area).not.toMatch(/background|border|outline/);
    });
});
