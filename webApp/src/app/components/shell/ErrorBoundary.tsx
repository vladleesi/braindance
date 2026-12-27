// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { Component, type ReactNode } from "react";

interface ErrorBoundaryProps {
    /** Clears a caught failure when it changes, such as when another history entry shows. */
    resetKey?: unknown;
    /** What shows in place of the children after a failure. `retry` draws the children again. */
    fallback: (retry: () => void) => ReactNode;
    /** Runs once for each failure caught, after the fallback shows. */
    onError?: () => void;
    children: ReactNode;
}

interface ErrorBoundaryState {
    failed: boolean;
    resetKey: unknown;
}

/**
 * Keeps a failure to draw part of the app, such as a page whose code could not load, inside that part. It shows the
 * fallback instead and never retries on its own. The error itself is not kept or shown: it may carry what someone
 * typed.
 */
export class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
    override state: ErrorBoundaryState = { failed: false, resetKey: this.props.resetKey };

    static getDerivedStateFromProps(
        props: ErrorBoundaryProps,
        state: ErrorBoundaryState,
    ): Partial<ErrorBoundaryState> | null {
        return Object.is(props.resetKey, state.resetKey) ? null : { failed: false, resetKey: props.resetKey };
    }

    static getDerivedStateFromError(): Partial<ErrorBoundaryState> {
        return { failed: true };
    }

    override componentDidCatch(): void {
        this.props.onError?.();
    }

    private readonly retry = (): void => this.setState({ failed: false });

    override render(): ReactNode {
        return this.state.failed ? this.props.fallback(this.retry) : this.props.children;
    }
}
