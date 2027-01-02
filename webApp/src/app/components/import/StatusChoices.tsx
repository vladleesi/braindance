// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { classes } from "../ui/classes";
import { importStatuses } from "./importStrings";

/** The radios of one question, one of which may be chosen. */
export function Choices({
    name,
    options,
    selected,
    onSelect,
}: {
    name: string;
    options: { value: string; name: string; hint?: string }[];
    selected: string | null | undefined;
    onSelect: (value: string) => void;
}) {
    return options.map((option) => (
        <label key={option.value} className={classes("bd-import-choice", selected === option.value && "is-selected")}>
            <input
                type="radio"
                name={name}
                checked={selected === option.value}
                onChange={() => onSelect(option.value)}
            />
            <span>
                <span className="bd-import-choice__name">{option.name}</span>
                {option.hint && <span className="bd-import-choice__hint">{option.hint}</span>}
            </span>
        </label>
    ));
}

/** Where games go: one radio group of the statuses, in the order of the status menu. */
export function StatusChoices({
    legend,
    selected,
    onSelect,
}: {
    legend: string;
    selected: string | null | undefined;
    onSelect: (status: string) => void;
}) {
    return (
        <fieldset className="bd-import-choices bd-import-choices--two">
            <legend className="bd-visually-hidden">{legend}</legend>
            <Choices name="bd-import-where" options={importStatuses} selected={selected} onSelect={onSelect} />
        </fieldset>
    );
}
