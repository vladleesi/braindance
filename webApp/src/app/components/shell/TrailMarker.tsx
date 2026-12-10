// SPDX-License-Identifier: MPL-2.0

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
