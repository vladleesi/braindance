// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// A picture that cannot be shown leaves the plate in its box: asked for once more first, never a broken-picture icon.
import { fireEvent, render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { CoverCard, CoverPicture } from "../components/ui/CoverCard";
import { FallbackPlate, plateVariant } from "../components/ui/FallbackPlate";
import { RouterProvider } from "../router/RouterContext";
import { Router } from "../router/router";
import { fakeApp, image } from "../testing/fakes";

const COVER = "https://images.igdb.com/igdb/image/upload/t_cover_big/co1.webp";

function inRouter(node: React.ReactNode) {
    const router = new Router(fakeApp().app.routes, window, "/", null);
    return render(<RouterProvider router={router}>{node}</RouterProvider>);
}

/** The first slice's top right corner, which tells the cover's three versions apart. */
const firstSplit = (svg: Element | null) => svg?.querySelector("polygon")?.getAttribute("points")?.split(" ")[1];

describe("The plate", () => {
    it("shows after the picture fails twice, in the picture's box and with its text", () => {
        const { container } = render(
            <CoverPicture image={image(COVER)} sizes="200px" alt="Hades cover" className="bd-detail-cover" />,
        );
        fireEvent.error(container.querySelector("img") as HTMLImageElement);
        const again = container.querySelector("img");
        expect(again, "asked for once more").not.toBeNull();
        expect(container.querySelector("svg")).toBeNull();
        fireEvent.error(again as HTMLImageElement);
        expect(container.querySelector("img")).toBeNull();
        const plate = container.querySelector("svg.bd-plate") as SVGElement;
        expect(plate.getAttribute("class")).toBe("bd-plate bd-detail-cover");
        expect(plate.getAttribute("role")).toBe("img");
        expect(plate.getAttribute("aria-label")).toBe("Hades cover");
    });

    it("stands for a card's missing picture as decoration, and is wide for art", () => {
        const { container } = inRouter(
            <>
                <CoverCard to="/games/1942" title="The Witcher 3" image={null} sizes="200px" />
                <CoverCard to="/events/7" title="Showcase" image={null} aspect="art" sizes="320px" />
            </>,
        );
        const [cover, wide] = Array.from(container.querySelectorAll("svg.bd-plate"));
        expect(cover?.getAttribute("viewBox")).toBe("0 0 300 400");
        expect(cover?.getAttribute("aria-hidden")).toBe("true");
        expect(wide?.getAttribute("viewBox")).toBe("0 0 640 360");
    });

    it("gives one game the same version every time, and three games three versions", () => {
        expect(plateVariant("/games/1942")).toBe(plateVariant("1942"));
        expect(new Set([1, 2, 3].map((id) => plateVariant(String(id)))).size).toBe(3);
        const drawn = (seed: string) => firstSplit(render(<FallbackPlate seed={seed} />).container.firstElementChild);
        expect(drawn("3")).toBe("164.4,0");
        expect(drawn("4")).toBe("134.4,0");
        expect(drawn("5")).toBe("188.4,0");
    });
});
