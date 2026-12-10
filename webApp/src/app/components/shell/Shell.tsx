// SPDX-License-Identifier: MPL-2.0

import { useState } from "react";
import { pageFrame } from "../../router/pages";
import { useLocation } from "../../router/RouterContext";
import { RouteView } from "../../router/RouteView";
import { strings } from "../../strings";
import { type FocusedStep, FocusedStepContext } from "./FocusedStep";
import { Footer } from "./Footer";
import { BottomNav, DesktopHeader, MobileHeader } from "./Headers";
import { DESKTOP_QUERY, useMediaQuery } from "./useMediaQuery";

/**
 * The frame around every page: the skip link first, the header, `main`, and the footer on desktop or the bottom bar on
 * phones. Phones get the phone layout below 768 px at the default text size, desktops the desktop one from there.
 * Sign-in and a page's focused step, such as deleting the account, have the minimal header and no footer.
 */
export function Shell() {
    const location = useLocation();
    const [step, setStep] = useState<FocusedStep | null>(null);
    const pageOwn = pageFrame(location.page);
    const frame = step ? { ...pageOwn, chrome: "minimal" as const } : pageOwn;
    const desktop = useMediaQuery(DESKTOP_QUERY);
    return (
        <FocusedStepContext.Provider value={setStep}>
            <div className="bd-app">
                <SkipLink />
                {desktop ? (
                    <DesktopHeader frame={frame} onClose={step?.close} />
                ) : (
                    frame.mobileHeader && <MobileHeader frame={frame} />
                )}
                <main id="main" className="bd-main" tabIndex={-1}>
                    <RouteView />
                </main>
                {desktop ? frame.chrome === "full" && <Footer /> : frame.bottomNav && <BottomNav frame={frame} />}
            </div>
        </FocusedStepContext.Provider>
    );
}

/**
 * The first stop for keyboard users. The browser moves focus to `main`, which accepts it, and the router keeps the
 * page as it is for the #main entry this adds.
 */
function SkipLink() {
    return (
        <a href="#main" className="bd-skip">
            {strings.skipToContent}
        </a>
    );
}
