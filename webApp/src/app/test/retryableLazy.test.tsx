// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { render, screen } from "@testing-library/react";
import { Suspense } from "react";
import { describe, expect, it, vi } from "vitest";
import { retryableLazy } from "../router/retryableLazy";

const Page = () => <p>The page</p>;

describe("A page's code", () => {
    it("draws at once when it was loaded ahead", async () => {
        const page = retryableLazy(async () => ({ default: Page }));
        await page.preload();
        const Component = page.component;
        render(
            <Suspense fallback={<p>Loading</p>}>
                <Component />
            </Suspense>,
        );
        expect(screen.getByText("The page")).toBeTruthy();
        expect(screen.queryByText("Loading")).toBeNull();
    });

    it("stays the same component once it was drawn, so a press on a link does not start the open page over", async () => {
        const load = vi.fn(async () => ({ default: Page }));
        const page = retryableLazy(load);
        const drawn = page.component;
        await page.preload();
        expect(page.component).toBe(drawn);
        expect(load).not.toHaveBeenCalled();
    });

    it("stays the same component when the draw comes while the code loads", async () => {
        let finish: (page: { default: typeof Page }) => void = () => {};
        const page = retryableLazy(() => new Promise<{ default: typeof Page }>((resolve) => (finish = resolve)));
        const ahead = page.preload();
        const drawn = page.component;
        finish({ default: Page });
        await ahead;
        expect(page.component).toBe(drawn);
    });

    it("leaves a failure to the draw", async () => {
        const load = vi.fn().mockRejectedValueOnce(new Error("offline")).mockResolvedValue({ default: Page });
        const page = retryableLazy(load);
        await page.preload();
        const Component = page.component;
        render(
            <Suspense fallback={<p>Loading</p>}>
                <Component />
            </Suspense>,
        );
        expect(await screen.findByText("The page")).toBeTruthy();
        expect(load).toHaveBeenCalledTimes(2);
    });
});
