// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ErrorKind } from "braindance";
import type { ReactNode } from "react";
import { strings } from "../../strings";
import { Button } from "./Button";
import { Icon } from "./Icon";

/**
 * A section's message in the space the section normally takes: empty, failed with one way to recover, or a note such
 * as hidden adult content. One section failing never takes the page down.
 */
export function SectionNotice({
    kind,
    children,
    action,
}: {
    kind: "info" | "failed";
    children: ReactNode;
    action?: ReactNode;
}) {
    return (
        <div className="bd-notice" role={kind === "failed" ? "alert" : undefined}>
            <span className="bd-notice__icon" aria-hidden="true">
                <Icon name={kind === "failed" ? "retry" : "info"} size={22} />
            </span>
            <p className="bd-notice__text">{children}</p>
            {action}
        </div>
    );
}

/** The empty section: it says so in one line. */
export function EmptySection({ message = strings.sectionEmpty }: { message?: string }) {
    return <SectionNotice kind="info">{message}</SectionNotice>;
}

/** The failed section: the plain reason from the error kind, and Try again. */
export function FailedSection({ error, onRetry }: { error: ErrorKind | null | undefined; onRetry: () => void }) {
    return (
        <SectionNotice
            kind="failed"
            action={
                <Button variant="secondary" onClick={onRetry}>
                    {strings.tryAgain}
                </Button>
            }
        >
            {errorMessage(error)}
        </SectionNotice>
    );
}

/** The plain reason for a failed load, in the app's words. */
export function errorMessage(error: ErrorKind | null | undefined): string {
    return strings.errors[error?.name ?? "Unknown"];
}
