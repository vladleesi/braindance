// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { act, render, screen } from "@testing-library/react";
import { useRef } from "react";
import { describe, expect, it } from "vitest";
import { useObservable } from "../bridge/useObservable";
import { FakeObservable } from "../testing/fakes";

function Counter({ source }: { source: FakeObservable<{ count: number }> }) {
    const value = useObservable(source);
    const renders = useRef(0);
    renders.current += 1;
    return (
        <p>
            <span data-testid="count">{value.count}</span>
            <span data-testid="renders">{renders.current}</span>
        </p>
    );
}

describe("useObservable", () => {
    it("renders the current value and each change", () => {
        const source = new FakeObservable({ count: 1 });
        render(<Counter source={source} />);
        expect(screen.getByTestId("count").textContent).toBe("1");

        act(() => source.set({ count: 2 }));
        expect(screen.getByTestId("count").textContent).toBe("2");
    });

    it("does not render again while the instance stays the same", () => {
        const value = { count: 1 };
        const source = new FakeObservable(value);
        render(<Counter source={source} />);
        const before = screen.getByTestId("renders").textContent;

        act(() => source.set(value));
        expect(screen.getByTestId("renders").textContent).toBe(before);
    });

    it("subscribes once and unsubscribes when the component leaves", () => {
        const source = new FakeObservable({ count: 1 });
        const view = render(<Counter source={source} />);
        expect(source.listenerCount).toBe(1);

        view.unmount();
        expect(source.listenerCount).toBe(0);
    });

    it("follows a new source and leaves the old one", () => {
        const first = new FakeObservable({ count: 1 });
        const second = new FakeObservable({ count: 7 });
        const view = render(<Counter source={first} />);

        view.rerender(<Counter source={second} />);
        expect(screen.getByTestId("count").textContent).toBe("7");
        expect(first.listenerCount).toBe(0);
        expect(second.listenerCount).toBe(1);

        act(() => first.set({ count: 99 }));
        expect(screen.getByTestId("count").textContent).toBe("7");
    });

    it("keeps the Kotlin object as this when it calls the source", () => {
        class Strict {
            private readonly value = { count: 3 };
            private listeners: Array<() => void> = [];
            get() {
                return this.value;
            }
            subscribe(listener: () => void) {
                this.listeners.push(listener);
                return () => {
                    this.listeners = this.listeners.filter((other) => other !== listener);
                };
            }
        }
        render(<Counter source={new Strict() as unknown as FakeObservable<{ count: number }>} />);
        expect(screen.getByTestId("count").textContent).toBe("3");
    });
});
