// SPDX-License-Identifier: MPL-2.0

import { useCallback, useId, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { strings } from "../../strings";
import { useToast } from "../shell/Toast";
import { Button } from "../ui/Button";
import { Icon, type IconName } from "../ui/Icon";
import { ExternalLink } from "../ui/TextLink";
import { useDismiss } from "../ui/useDismiss";
import { usePhoneLayout } from "./PageParts";

/** Whether the browser has a share sheet that takes [data]: most phones, Safari, and Chrome and Edge on Windows. */
function hasShareSheet(data: ShareData): boolean {
    return typeof navigator.share === "function" && (navigator.canShare?.(data) ?? true);
}

/**
 * Shares a page's public link from Kotlin through the system's share sheet wherever the browser has one. Without one,
 * a phone copies the link and a toast confirms it, and a larger screen opens a menu with Copy link and the places
 * Kotlin gives for the link, such as an email draft. A cancelled share says nothing.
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
    const app = useApp();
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
    const share = async () => {
        const data = { title: message, url };
        if (hasShareSheet(data)) {
            try {
                await navigator.share(data);
                return;
            } catch (error) {
                if (error instanceof DOMException && error.name === "AbortError") return;
            }
        }
        if (phone) await copy();
        else setOpen((shown) => !shown);
    };

    if (phone) {
        return (
            <button
                type="button"
                className="bd-round-button bd-round-button--filled"
                aria-label={label}
                onClick={() => void share()}
            >
                <Icon name={phoneIcon} size={19} strokeWidth={1.9} />
            </button>
        );
    }
    const targets = open ? app.share.targets(url, message) : [];
    return (
        <div className="bd-share">
            <Button
                ref={button}
                variant="secondary"
                icon="share"
                aria-label={label}
                aria-expanded={open}
                aria-controls={panelId}
                onClick={() => void share()}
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
                                key={target.kind.name}
                                href={target.url}
                                className="bd-row bd-row--external"
                                onClick={close}
                            >
                                <span className="bd-row__label">{strings.shareTargets[target.kind.name]}</span>
                            </ExternalLink>
                        ))}
                    </>
                )}
            </div>
        </div>
    );
}
