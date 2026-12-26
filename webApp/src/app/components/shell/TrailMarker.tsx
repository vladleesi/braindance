// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

/** The current tab's three-stripe mark. */
export function TrailMarker({ className }: { className: string }) {
    return (
        <span className={className} aria-hidden="true">
            <i />
            <i />
            <i />
        </span>
    );
}
