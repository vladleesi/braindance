// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    type KeyboardEvent,
    type RefObject,
    useCallback,
    useEffect,
    useId,
    useLayoutEffect,
    useRef,
    useState,
} from "react";
import { useCloseOnBack } from "../../router/RouterContext";
import { usePhoneLayout } from "../browse/PageParts";
import { classes } from "../ui/classes";
import { Icon, type IconName } from "../ui/Icon";
import { useDismiss } from "../ui/useDismiss";
import { gameLogStrings } from "./gameLogStrings";

/** The room a menu keeps from its button and from the edges of the window. */
const MENU_GAP = 8;

export interface SelectOption {
    key: string;
    label: string;
    selected: boolean;
}

/**
 * A field of the log that opens a list of choices: under or above its button on a computer, a sheet on a phone. With
 * [multiple] each choice is ticked on and off and "Done" closes the list; without it a choice closes it. The list is
 * part of the dialog it stands in, and Escape, Back, a press outside and focus moving away close the list alone.
 */
export function EditorSelect({
    label,
    value,
    icon,
    options,
    multiple = false,
    onPick,
}: {
    label: string;
    value: string;
    icon?: IconName | undefined;
    options: SelectOption[];
    multiple?: boolean;
    onPick: (key: string) => void;
}) {
    const [open, setOpen] = useState(false);
    const button = useRef<HTMLButtonElement>(null);
    const panel = useRef<HTMLDivElement>(null);
    const labelId = useId();
    const valueId = useId();
    const close = useCallback(() => setOpen(false), []);
    useDismiss(open, close, button, panel);
    const dismiss = () => {
        setOpen(false);
        button.current?.focus({ preventScroll: true });
    };
    // Escape closes the list alone, so it must not reach the dialog around it.
    const onEscape = (event: KeyboardEvent) => {
        if (!open || event.key !== "Escape") return;
        event.preventDefault();
        event.stopPropagation();
        dismiss();
    };
    return (
        <div className="bd-log__field">
            <span id={labelId} className="bd-log__label">
                {label}
            </span>
            <button
                ref={button}
                type="button"
                className="bd-field__input bd-log__select"
                aria-haspopup="listbox"
                aria-expanded={open}
                aria-labelledby={`${labelId} ${valueId}`}
                onClick={() => setOpen((was) => !was)}
                onKeyDown={(event) => {
                    onEscape(event);
                    if (event.key !== "ArrowDown" && event.key !== "ArrowUp") return;
                    event.preventDefault();
                    setOpen(true);
                }}
            >
                {icon && <Icon name={icon} size={16} strokeWidth={1.8} />}
                <span id={valueId} className="bd-log__value">
                    {value}
                </span>
                <Icon className="bd-log__chevron" name="chevronDown" size={16} strokeWidth={2} />
            </button>
            {open && (
                <Menu
                    panel={panel}
                    button={button}
                    label={label}
                    options={options}
                    multiple={multiple}
                    onPick={(key) => {
                        onPick(key);
                        if (!multiple) dismiss();
                    }}
                    onClose={dismiss}
                    onEscape={onEscape}
                />
            )}
        </div>
    );
}

function optionsOf(panel: HTMLElement | null) {
    return [...(panel?.querySelectorAll<HTMLElement>('[role="option"]') ?? [])];
}

function Menu({
    panel,
    button,
    label,
    options,
    multiple,
    onPick,
    onClose,
    onEscape,
}: {
    panel: RefObject<HTMLDivElement | null>;
    button: RefObject<HTMLButtonElement | null>;
    label: string;
    options: SelectOption[];
    multiple: boolean;
    onPick: (key: string) => void;
    onClose: () => void;
    onEscape: (event: KeyboardEvent) => void;
}) {
    const phone = usePhoneLayout();
    useCloseOnBack(onClose);
    // A list that hangs from its button would be left behind by a scroll or a resize, so either closes it.
    const close = useRef(onClose);
    close.current = onClose;
    useEffect(() => {
        if (phone) return;
        const moved = (event: Event) => {
            if (event.target instanceof Node && panel.current?.contains(event.target)) return;
            close.current();
        };
        document.addEventListener("scroll", moved, true);
        window.addEventListener("resize", moved);
        return () => {
            document.removeEventListener("scroll", moved, true);
            window.removeEventListener("resize", moved);
        };
    }, [panel, phone]);
    // A computer's list hangs from its button, on the side with more room when the one under it is too small.
    useLayoutEffect(() => {
        const list = panel.current?.querySelector<HTMLElement>(".bd-log-menu__panel");
        const anchor = button.current?.getBoundingClientRect();
        if (!list || !anchor) return;
        if (!phone) {
            const below = window.innerHeight - anchor.bottom - 2 * MENU_GAP;
            const above = anchor.top - 2 * MENU_GAP;
            const under = list.scrollHeight <= below || below >= above;
            list.style.left = `${anchor.left}px`;
            list.style.minWidth = `${anchor.width}px`;
            list.style.maxHeight = `${under ? below : above}px`;
            list.style.top = under ? `${anchor.bottom + MENU_GAP}px` : "auto";
            list.style.bottom = under ? "auto" : `${window.innerHeight - anchor.top + MENU_GAP}px`;
        }
        const all = optionsOf(list);
        const chosen = all.find((option) => option.getAttribute("aria-selected") === "true") ?? all[0];
        chosen?.focus({ preventScroll: true });
        // A long list opens where its chosen option is.
        chosen?.scrollIntoView?.({ block: "nearest" });
    }, [panel, button, phone]);
    const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
        const all = optionsOf(panel.current);
        const at = all.indexOf(document.activeElement as HTMLElement);
        const go = (index: number) => {
            event.preventDefault();
            all[(index + all.length) % all.length]?.focus();
        };
        if (event.key === "ArrowDown") go(at + 1);
        else if (event.key === "ArrowUp") go(at - 1);
        else if (event.key === "Home") go(0);
        else if (event.key === "End") go(all.length - 1);
        else if (event.key === "Tab" && !multiple) onClose();
    };
    return (
        <div ref={panel} className={classes("bd-log-menu", phone && "bd-log-menu--sheet")}>
            {phone && <div className="bd-log-menu__scrim" aria-hidden="true" onClick={onClose} />}
            <div className="bd-log-menu__panel">
                {phone && <div className="bd-log-menu__title">{label}</div>}
                <div role="listbox" aria-label={label} aria-multiselectable={multiple || undefined}>
                    {options.map((option) => (
                        <div
                            key={option.key}
                            role="option"
                            aria-selected={option.selected}
                            tabIndex={-1}
                            className={classes("bd-log-menu__option", option.selected && "is-selected")}
                            onClick={() => onPick(option.key)}
                            onKeyDown={(event) => {
                                onEscape(event);
                                if (event.key === "Enter" || event.key === " ") {
                                    event.preventDefault();
                                    onPick(option.key);
                                } else onKeyDown(event);
                            }}
                        >
                            <span className="bd-log-menu__name">{option.label}</span>
                            <span
                                className={classes("bd-log-menu__mark", multiple && "bd-log-menu__mark--box")}
                                aria-hidden="true"
                            >
                                {option.selected && <Icon name="check" size={12} strokeWidth={3} />}
                            </span>
                        </div>
                    ))}
                </div>
                {multiple && (
                    <button type="button" className="bd-log-menu__done" onClick={onClose} onKeyDown={onEscape}>
                        {gameLogStrings.done}
                    </button>
                )}
            </div>
        </div>
    );
}
