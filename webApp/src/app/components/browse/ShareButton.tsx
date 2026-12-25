// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useCallback, useId, useRef, useState } from "react";
import { strings } from "../../strings";
import { useToast } from "../shell/Toast";
import { Button, IconButton } from "../ui/Button";
import { Icon, type IconName } from "../ui/Icon";
import { ExternalLink } from "../ui/TextLink";
import { useDismiss } from "../ui/useDismiss";
import { usePhoneLayout } from "./PageParts";
import { openShareSheet, shareTargets } from "./share";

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
}: {
    url: string;
    title: string;
    /** The button's name, "Share" and the page's title unless the page names it otherwise. */
    label?: string;
    /** The phone's icon: the upload arrow, or the linked nodes some pages draw. */
    phoneIcon?: IconName;
}) {
    const toast = useToast();
    const phone = usePhoneLayout();
    const [open, setOpen] = useState(false);
    const button = useRef<HTMLButtonElement>(null);
    const panel = useRef<HTMLDivElement>(null);
    const panelId = useId();
    const close = useCallback(() => setOpen(false), []);
    useDismiss(open, close, button, panel);
    const message = strings.shareMessage(title);

    const copy = async () => {
        setOpen(false);
        try {
            await navigator.clipboard.writeText(url);
            toast(strings.linkCopied, "check");
        } catch {
            toast(strings.linkNotCopied);
        }
    };
    // Called straight from the click: browsers open the sheet only during the gesture that asks for it.
    const share = () => {
        openShareSheet(url, message, (result) => {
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
        <div className="bd-share">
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
                                onClick={close}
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
