// SPDX-License-Identifier: MPL-2.0

import { cleanup } from "@testing-library/react";
import { afterEach, beforeEach, vi } from "vitest";
import { media } from "./media";

beforeEach(() => {
    media.reset();
    vi.stubGlobal("matchMedia", media.matchMedia);
    // jsdom does not lay out pages, so scrolling only records the request.
    window.scrollTo = vi.fn() as unknown as typeof window.scrollTo;
    document.title = "";
    delete document.documentElement.dataset.theme;
});

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
});
