// SPDX-License-Identifier: MPL-2.0

// Event art takes its image's own ratio once the image loads, so a logo of another shape shows whole, not cropped.
import { fireEvent, render } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { CoverCard } from "../components/ui/CoverCard";
import { RouterProvider } from "../router/RouterContext";
import { Router } from "../router/router";
import { fakeApp, image } from "../testing/fakes";

const LOGO = "https://images.igdb.com/igdb/image/upload/t_logo_med/el1.webp";

/** The ratio the card gives its stylesheet, or "" while the art keeps its own. */
const ratio = (media: HTMLElement) => media.style.getPropertyValue("--bd-image-ratio");

function card(imageRatio: boolean) {
    const router = new Router(fakeApp().app.routes, window, "/", null);
    const { container } = render(
        <RouterProvider router={router}>
            <CoverCard
                to="/events/1"
                title="Showcase"
                image={image(LOGO)}
                aspect="art"
                sizes="320px"
                imageRatio={imageRatio}
            />
        </RouterProvider>,
    );
    const media = container.querySelector(".bd-card__media") as HTMLElement;
    const img = container.querySelector("img") as HTMLImageElement;
    const load = (width: number, height: number) => {
        Object.defineProperty(img, "naturalWidth", { value: width, configurable: true });
        Object.defineProperty(img, "naturalHeight", { value: height, configurable: true });
        fireEvent.load(img);
    };
    return { media, load };
}

describe("Art that takes its image's ratio", () => {
    it("keeps the art's own space until the image loads", () => {
        const { media } = card(true);

        expect(ratio(media)).toBe("");
    });

    it("takes a square logo's ratio, so the logo shows whole", () => {
        const { media, load } = card(true);

        load(160, 160);

        expect(ratio(media)).toBe("1");
    });

    it("takes a wide logo's ratio", () => {
        const { media, load } = card(true);

        load(300, 100);

        expect(ratio(media)).toBe("3");
    });

    it("never gets narrower than a square, and a taller logo fits inside it", () => {
        const { media, load } = card(true);

        load(80, 160);

        expect(ratio(media)).toBe("1");
        expect(media.closest(".bd-card")?.classList.contains("bd-card--image-ratio")).toBe(true);
    });

    it("leaves art that keeps its aspect as it is", () => {
        const { media, load } = card(false);

        load(160, 160);

        expect(ratio(media)).toBe("");
        expect(media.closest(".bd-card")?.classList.contains("bd-card--image-ratio")).toBe(false);
    });
});
