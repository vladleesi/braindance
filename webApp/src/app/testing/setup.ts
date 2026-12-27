// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { cleanup } from "@testing-library/react";
import { afterEach, beforeAll, beforeEach, vi } from "vitest";
import { forgetMeasuredPinned } from "../components/library/usePopoverPlacement";
import { FakeIntersectionObserver, intersection } from "./intersection";
import { media } from "./media";

// Each page is a chunk the app loads when it first opens. On a cold CI runner compiling one took longer than the one
// second a test waits for its heading, so the pages compile here, before any test starts timing. importActual
// bypasses mocks, so a test that mocks a page's loading still decides how its first load goes.
beforeAll(async () => {
    await Promise.all(Object.keys(import.meta.glob("../pages/*.tsx")).map((path) => vi.importActual(path)));
});

beforeEach(() => {
    media.reset();
    vi.stubGlobal("matchMedia", media.matchMedia);
    intersection.reset();
    vi.stubGlobal("IntersectionObserver", FakeIntersectionObserver);
    // jsdom does not lay out pages, so scrolling only records the request.
    window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
    document.title = "";
    delete document.documentElement.dataset.theme;
});

afterEach(() => {
    cleanup();
    forgetMeasuredPinned();
    vi.unstubAllGlobals();
});
