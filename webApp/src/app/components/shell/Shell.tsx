// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useEffect, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { pageFrame } from "../../router/pages";
import { useLocation } from "../../router/RouterContext";
import { RouteView } from "../../router/RouteView";
import { strings } from "../../strings";
import { CookieSettings } from "../cookies/CookieSettings";
import { classes } from "../ui/classes";
import { type FocusedStep, FocusedStepContext } from "./FocusedStep";
import { Footer } from "./Footer";
import { BottomNav, DesktopHeader, MobileHeader } from "./Headers";
import { LibraryNoticeBridge } from "./LibraryNoticeBridge";
import { useToast } from "./Toast";
import { DESKTOP_QUERY, useMediaQuery } from "./useMediaQuery";

/**
 * The frame around every page: the skip link first, the header, `main`, and the footer on desktop or the bottom bar on
 * phones. Phones get the phone layout below 600 px at the default text size, wider windows the wide one from there.
 * Sign-in and a page's focused step, such as deleting the account, have the minimal header and neither footer nor bar.
 */
export function Shell() {
    const location = useLocation();
    const [step, setStep] = useState<FocusedStep | null>(null);
    const pageOwn = pageFrame(location.page);
    const frame = step ? { ...pageOwn, chrome: "minimal" as const, bottomNav: false } : pageOwn;
    const desktop = useMediaQuery(DESKTOP_QUERY);
    // The box that asks about counting visits holds the screen's one BD while it asks, so the root hides every other.
    const [asking, setAsking] = useState(false);
    return (
        <FocusedStepContext.Provider value={setStep}>
            <div className={classes("bd-app", asking && "bd-app--one-bd")}>
                <SkipLink />
                <SignedOutNotice />
                <LibraryNoticeBridge />
                {desktop ? (
                    <DesktopHeader frame={frame} onClose={step?.close} />
                ) : (
                    frame.mobileHeader && <MobileHeader frame={frame} />
                )}
                <CookieSettings aboveTabBar={!desktop && frame.bottomNav} onFirstAsk={setAsking} />
                <main id="main" className="bd-main" tabIndex={-1}>
                    <RouteView />
                </main>
                {desktop ? frame.chrome === "full" && <Footer /> : frame.bottomNav && <BottomNav frame={frame} />}
            </div>
        </FocusedStepContext.Provider>
    );
}

/**
 * Says "Signed out" once, with the toast, when a sign-out this page started ends with the browser signed out. It sits
 * in the shell so the note follows the person to any page, and it fires on the change, never on a render.
 */
function SignedOutNotice() {
    const app = useApp();
    const toast = useToast();
    const { signingOut, signedIn } = useObservable(app.session.state);
    const was = useRef(false);
    useEffect(() => {
        if (was.current && !signingOut && !signedIn) toast(strings.signedOut, "check");
        was.current = signingOut;
    }, [signingOut, signedIn, toast]);
    return null;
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
