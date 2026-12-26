// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Owner 2026-12-21: art cards keep a fixed frame. An event card is 16:9 whatever its logo's shape, and a giveaway card
// takes GamerPower's own 460 x 215, set by the bd-card--event and bd-card--giveaway classes in ui.css.
import { fireEvent, render } from "@testing-library/react";
import type { EventCard, GiveawayCard } from "braindance";
import { describe, expect, it } from "vitest";
import { EventArt, GiveawayArt } from "../components/browse/cards";
import { CardSkeleton } from "../components/ui/CardSkeleton";
import { RouterProvider } from "../router/RouterContext";
import { Router } from "../router/router";
import { eventCard, fakeApp, giveaway, image } from "../testing/fakes";

function inRouter(node: React.ReactNode) {
    const router = new Router(fakeApp().app.routes, window, "/", null);
    return render(<RouterProvider router={router}>{node}</RouterProvider>).container;
}

describe("Art card frames", () => {
    it("keeps an event card's frame when a square logo loads", () => {
        const event = { ...eventCard(1), logo: image("https://images.igdb.com/el1.jpg") } as EventCard;
        const container = inRouter(<EventArt event={event} />);
        const media = container.querySelector(".bd-card__media") as HTMLElement;
        const img = media.querySelector("img") as HTMLImageElement;
        Object.defineProperty(img, "naturalWidth", { value: 554, configurable: true });
        Object.defineProperty(img, "naturalHeight", { value: 554, configurable: true });
        fireEvent.load(img);

        expect(media.closest(".bd-card")?.classList.contains("bd-card--event")).toBe(true);
        expect(media.getAttribute("style")).toBeNull();
    });

    it("gives a giveaway card and its placeholder the giveaway frame", () => {
        const card = inRouter(
            <GiveawayArt
                giveaway={{ ...giveaway(1), image: image("https://api.example/image.jpg") } as GiveawayCard}
            />,
        );
        expect(card.querySelector(".bd-card--giveaway .bd-card__media")).not.toBeNull();
        const placeholder = inRouter(<CardSkeleton shape="art" />);
        expect(placeholder.querySelector(".bd-skeleton--giveaway")).not.toBeNull();
        const eventPlaceholder = inRouter(<CardSkeleton shape="event" />);
        expect(eventPlaceholder.querySelector(".bd-skeleton--art")).not.toBeNull();
    });
});
