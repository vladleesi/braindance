// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useCallback, useId, useLayoutEffect, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { report } from "../../errors/errorReports";
import { strings } from "../../strings";
import { useToast } from "../shell/Toast";
import { Button, IconButton } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { ExternalLink } from "../ui/TextLink";
import { useDismiss } from "../ui/useDismiss";
import { usePhoneLayout } from "./PageParts";
import { openShareSheet, type ShareMethodWord, shareTargets } from "./share";

/** The least room the open menu keeps between itself and the window's left and right edges. */
const MENU_EDGE_PX = 8;

/**
 * Shares a page's public link through the system's share sheet, wherever the browser has one: most phones, Safari, and
 * Chrome and Edge on Windows. Without one, a phone copies the link and a toast confirms it, and a larger screen opens
 * a menu with Copy link and the places `share.ts` gives for the link, such as an email draft. A cancelled share says
 * nothing.
 */
export function ShareButton({
    url,
    title,
    label = strings.shareList(title),
    phoneIcon = "share",
    inTitleRow = false,
}: {
    url: string;
    title: string;
    /** The button's name, "Share" and the page's title unless the page names it otherwise. */
    label?: string;
    /** The phone's icon: the upload arrow, or the linked nodes some pages draw. */
    phoneIcon?: IconName;
    /** The smaller button of a page's title row: 40px high, as the boards draw it beside the title. */
    inTitleRow?: boolean;
}) {
    const app = useApp();
    const toast = useToast();
    const phone = usePhoneLayout();
    const [open, setOpen] = useState(false);
    const button = useRef<HTMLButtonElement>(null);
    const panel = useRef<HTMLDivElement>(null);
    const panelId = useId();
    const close = useCallback(() => setOpen(false), []);
    useDismiss(open, close, button, panel);
    // The menu hangs from its button, which a narrow window can leave too near an edge for it. It is moved back in, and
    // again whenever the window changes size while it is open, since its button moves with the page.
    useLayoutEffect(() => {
        const menu = panel.current;
        if (!open || !menu) return;
        const place = () => {
            menu.style.removeProperty("translate");
            const { left, right } = menu.getBoundingClientRect();
            const room = document.documentElement.clientWidth;
            const shift =
                right > room - MENU_EDGE_PX
                    ? room - MENU_EDGE_PX - right
                    : left < MENU_EDGE_PX
                      ? MENU_EDGE_PX - left
                      : 0;
            if (shift !== 0) menu.style.translate = `${shift}px`;
        };
        place();
        window.addEventListener("resize", place);
        return () => {
            window.removeEventListener("resize", place);
            menu.style.removeProperty("translate");
        };
    }, [open]);
    const message = strings.shareMessage(title);

    // The shared code decides whether this is a link of ours and what it is. It is told only after the link left.
    const shared = (method: ShareMethodWord) => {
        try {
            app.analytics.shared(url, method);
        } catch (error) {
            report(error);
        }
    };

    const copy = async () => {
        setOpen(false);
        try {
            await navigator.clipboard.writeText(url);
            shared("copy");
            toast(strings.linkCopied, "check");
        } catch {
            toast(strings.linkNotCopied);
        }
    };
    // Called straight from the click: browsers open the sheet only during the gesture that asks for it.
    const share = () => {
        openShareSheet(url, message, (result) => {
            if (result === "shared") shared("sheet");
            if (result !== "unavailable") return;
            if (phone) void copy();
            else setOpen((shown) => !shown);
        });
    };

    if (phone) {
        return (
            <IconButton
                icon={phoneIcon}
                label={label}
                tone="filled"
                iconSize={19}
                iconStrokeWidth={1.9}
                onClick={share}
            />
        );
    }
    const targets = open ? shareTargets(url, message) : [];
    return (
        <div className={classes("bd-share", inTitleRow && "bd-share--title")}>
            <Button
                ref={button}
                variant="secondary"
                icon="share"
                aria-label={label}
                aria-expanded={open}
                aria-controls={panelId}
                onClick={share}
            >
                {strings.share}
            </Button>
            <div ref={panel} id={panelId} className="bd-menu bd-share__menu" hidden={!open}>
                {open && (
                    <>
                        <button type="button" className="bd-row" onClick={() => void copy()}>
                            <Icon name="link" size={18} />
                            <span className="bd-row__label">{strings.copyLink}</span>
                        </button>
                        {targets.length > 0 && <span className="bd-menu__divider" aria-hidden="true" />}
                        {targets.map((target) => (
                            <ExternalLink
                                key={target.kind}
                                href={target.url}
                                className="bd-row bd-row--external"
                                onClick={() => {
                                    shared(target.method);
                                    close();
                                }}
                                onAuxClick={(event) => {
                                    if (event.button === 1) shared(target.method);
                                }}
                            >
                                <span className="bd-row__label">{strings.shareTargets[target.kind]}</span>
                            </ExternalLink>
                        ))}
                    </>
                )}
            </div>
        </div>
    );
}
