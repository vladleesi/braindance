// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import scanDark from "../../../../../docs/branding/mascot/svg/scan-dark.svg";
import scanLight from "../../../../../docs/branding/mascot/svg/scan-light.svg";
import { useLightTheme } from "../shell/Theme";
import { Mascot } from "../ui/Mascot";
import { usePhoneLayout } from "./PageParts";

/** The strip's size in the box that shows one of its nine frames: 96 by 106, with 10px above for the signal rings. */
const SCAN_STRIP = { width: 864, height: 106 } as const;

/**
 * The outline in the space where a planned page's content will be: BD beside one title and one line. On wide screens
 * BD scans: the file is a film strip of eight frames and then the still pose, which the page's own stylesheet slides
 * past a window, three times, to rest on the last. A script-driven or animated SVG would depend on each browser's
 * rules for pictures, and with reduced motion the strip simply stays on the still frame. Phones show the still file
 * and never download the strip.
 */
export function PlannedPanel({ title, description }: { title: string; description: string }) {
    const phone = usePhoneLayout();
    const light = useLightTheme();
    return (
        <div className="bd-planned-panel">
            {phone ? (
                <Mascot pose="still" size={72} className="bd-planned-panel__art" />
            ) : (
                <span className="bd-scan bd-planned-panel__art" aria-hidden="true">
                    <img src={light ? scanLight : scanDark} alt="" {...SCAN_STRIP} />
                </span>
            )}
            <div className="bd-planned-panel__text">
                <h2 className="bd-planned-panel__title">{title}</h2>
                <p className="bd-planned-panel__description">{description}</p>
            </div>
        </div>
    );
}
