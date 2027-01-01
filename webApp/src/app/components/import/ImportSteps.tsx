// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { importStrings as words } from "./importStrings";

/** The step of the four that a screen is on; 5 once all are done. */
const stepNumbers: Record<string, number> = {
    Platform: 1,
    Pick: 1,
    File: 1,
    Paste: 1,
    Where: 2,
    Questions: 2,
    LookingUp: 3,
    Match: 3,
    Review: 4,
    Saving: 4,
    Stopped: 4,
    Done: 5,
};

/** The four steps: a list beside a computer's content, and a bar of four parts with the step's name on a phone. */
export function ImportSteps({ step, phone }: { step: string; phone: boolean }) {
    const at = stepNumbers[step] ?? 1;
    if (phone) {
        const name = words.steps[at - 1];
        return (
            <div className="bd-import-progress">
                <span className="bd-import-progress__parts" aria-hidden="true">
                    {words.steps.map((label, index) => (
                        <span key={label} className={classes(index < at && "is-reached")} />
                    ))}
                </span>
                <p>{name ? words.stepOf(at, name) : words.finished}</p>
            </div>
        );
    }
    return (
        <nav aria-label={words.stepsNav}>
            <ol className="bd-import-steps">
                {words.steps.map((label, index) => (
                    <li key={label} aria-current={index + 1 === at ? "step" : undefined}>
                        <span className="bd-numeral" aria-hidden="true">
                            {index + 1 < at ? <Icon name="check" size={16} strokeWidth={2.2} /> : index + 1}
                        </span>
                        {label}
                    </li>
                ))}
            </ol>
        </nav>
    );
}
