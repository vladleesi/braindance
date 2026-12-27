// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ErrorKind } from "braindance";
import type { ReactNode } from "react";
import { useApp } from "../../bridge/AppContext";
import { PageHeading } from "../../router/PageHeading";
import { strings } from "../../strings";
import { Button, ButtonLink } from "../ui/Button";
import { Icon, type IconName } from "../ui/Icon";
import { Mascot } from "../ui/Mascot";
import { errorMessage } from "../ui/SectionNotice";
import { BrandBar, usePhoneLayout } from "./PageParts";

/**
 * A whole page's message: an icon or BD, a small label, the h1, a line, and the ways on. A [big] word, such as the
 * numeral of a page not found, stands behind it all as decoration that screen readers skip, cropped by the block.
 */
function StatusBlock({
    art,
    label,
    title,
    message,
    actions,
    alert = false,
    big,
}: {
    art: ReactNode;
    label: string;
    title: string;
    message: string;
    actions: ReactNode;
    /** Announces the message, for a failure that replaces what was loading. */
    alert?: boolean;
    big?: string;
}) {
    const phone = usePhoneLayout();
    return (
        <div className="bd-status-page">
            {phone && <BrandBar />}
            <div className={big ? "bd-status bd-status--big" : "bd-status"}>
                {big && (
                    <span className="bd-status__big" aria-hidden="true">
                        {big}
                    </span>
                )}
                {art}
                <span className="bd-status__label">{label}</span>
                <PageHeading className="bd-status__title">{title}</PageHeading>
                <p className="bd-status__message" role={alert ? "alert" : undefined}>
                    {message}
                </p>
                <div className="bd-status__actions">{actions}</div>
            </div>
        </div>
    );
}

function StatusIcon({ name }: { name: IconName }) {
    return (
        <span className="bd-status__icon" aria-hidden="true">
            <Icon name={name} size={40} strokeWidth={1.6} />
        </span>
    );
}

/** The label above a failed page's title: what kind of failure it was, without inventing a status code. */
function failureLabel(error: ErrorKind | null | undefined): string {
    switch (error?.name) {
        case "Server":
            return strings.status.serverError;
        case "RateLimited":
            return strings.status.rateLimited;
        case "Timeout":
            return strings.status.noResponse;
        case "NotFound":
            return strings.status.notFoundCode;
        default:
            return strings.status.error;
    }
}

/**
 * A page whose first load failed. Without a connection it shows the offline message; otherwise the plain reason, with
 * Try again and a way Home. The page stays where it is, so Try again loads it in place.
 */
export function FailedPage({ error, onRetry }: { error: ErrorKind | null | undefined; onRetry: () => void }) {
    const app = useApp();
    const phone = usePhoneLayout();
    const size = phone ? "lg" : "md";
    if (error?.name === "Network") {
        return (
            <StatusBlock
                art={<StatusIcon name="offline" />}
                label={strings.status.noConnection}
                title={strings.status.cantReachServer}
                message={strings.status.checkConnection}
                alert
                actions={
                    <Button variant="primary" size={size} block={phone} onClick={onRetry}>
                        {strings.tryAgain}
                    </Button>
                }
            />
        );
    }
    return (
        <StatusBlock
            art={<StatusIcon name="info" />}
            label={failureLabel(error)}
            title={strings.status.somethingWentWrong}
            message={errorMessage(error)}
            alert
            actions={
                <>
                    <Button variant="primary" size={size} block={phone} onClick={onRetry}>
                        {strings.tryAgain}
                    </Button>
                    <ButtonLink to={app.routes.home()} variant="secondary" size={size} block={phone}>
                        {strings.status.goHome}
                    </ButtonLink>
                </>
            }
        />
    );
}

/**
 * A page whose code could not load. Without a connection it shows the offline message; otherwise that the page could
 * not load. Try again loads the code again in place. Reload page starts the site again, the only way on when a new
 * version of the site replaced the code this tab started with. Nothing reloads on its own.
 */
export function PageLoadFailed({ onRetry }: { onRetry: () => void }) {
    const phone = usePhoneLayout();
    const size = phone ? "lg" : "md";
    const offline = !navigator.onLine;
    return (
        <StatusBlock
            art={<StatusIcon name={offline ? "offline" : "info"} />}
            label={offline ? strings.status.noConnection : strings.status.error}
            title={offline ? strings.status.cantReachServer : strings.status.somethingWentWrong}
            message={offline ? strings.status.checkConnection : strings.status.pageNotLoaded}
            alert
            actions={
                <>
                    <Button variant="primary" size={size} block={phone} onClick={onRetry}>
                        {strings.tryAgain}
                    </Button>
                    <Button variant="secondary" size={size} block={phone} onClick={() => window.location.reload()}>
                        {strings.reloadPage}
                    </Button>
                </>
            }
        />
    );
}

/**
 * An item that is no longer there, such as an ended giveaway the source dropped: BD, what happened, and two ways on, as
 * the not-found page draws them.
 */
export function GoneBlock({
    label,
    title,
    message,
    primary,
    secondary,
}: {
    label: string;
    title: string;
    message: string;
    primary: { label: string; to: string };
    secondary: { label: string; to: string };
}) {
    const phone = usePhoneLayout();
    const size = phone ? "lg" : "md";
    return (
        <StatusBlock
            art={<Mascot />}
            label={label}
            title={title}
            message={message}
            actions={
                <>
                    <ButtonLink to={primary.to} variant="primary" size={size} block={phone}>
                        {primary.label}
                    </ButtonLink>
                    <ButtonLink to={secondary.to} variant="secondary" size={size} block={phone}>
                        {secondary.label}
                    </ButtonLink>
                </>
            }
        />
    );
}

/** The page for an address the app does not serve, with the full shell around it. */
export function NotFoundBlock() {
    const app = useApp();
    const phone = usePhoneLayout();
    const size = phone ? "lg" : "md";
    return (
        <StatusBlock
            art={<Mascot />}
            label={strings.status.notFoundCode}
            title={strings.status.notFoundTitle}
            message={strings.status.notFoundHint}
            big={strings.status.notFoundCodeNumber}
            actions={
                <>
                    <ButtonLink to={app.routes.home()} variant="primary" size={size} block={phone}>
                        {strings.status.goHome}
                    </ButtonLink>
                    <ButtonLink to={app.routes.discover()} variant="secondary" size={size} block={phone}>
                        {strings.status.searchGames}
                    </ButtonLink>
                </>
            }
        />
    );
}
