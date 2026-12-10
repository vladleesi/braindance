// SPDX-License-Identifier: MPL-2.0

import { strings } from "../../strings";
import { useToast } from "../shell/Toast";
import { Button } from "../ui/Button";
import { Icon, type IconName } from "../ui/Icon";
import { usePhoneLayout } from "./PageParts";

/**
 * Shares a page's public link from Kotlin. Phones open the system's share sheet where the browser has one; elsewhere,
 * and when there is no sheet, the link is copied and a toast confirms it. A cancelled share says nothing.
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
    const share = async () => {
        const data = { title: strings.shareMessage(title), url };
        if (phone && typeof navigator.share === "function" && (navigator.canShare?.(data) ?? true)) {
            try {
                await navigator.share(data);
                return;
            } catch (error) {
                if (error instanceof DOMException && error.name === "AbortError") return;
            }
        }
        try {
            await navigator.clipboard.writeText(url);
            toast(strings.linkCopied, "check");
        } catch {
            toast(strings.linkNotCopied);
        }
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
    return (
        <Button variant="secondary" icon="share" aria-label={label} onClick={() => void share()}>
            {strings.share}
        </Button>
    );
}
