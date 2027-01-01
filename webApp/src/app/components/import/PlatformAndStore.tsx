// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder } from "braindance";
import { useEffect, useId, useRef, useState } from "react";
import { Button } from "../ui/Button";
import "../ui/formControls.css";
import { fileStrings } from "./fileStrings";
import { copyWords, type GivenCopy, ownedCopyOf, platformChoices, storeChoices } from "./givenCopy";
import { importStrings as words } from "./importStrings";
import { listDraft } from "./listDraft";

const { optional } = words;
const { close, closeWhat, changeWhat } = fileStrings.read;

/** The platform and store of all the games at once, which the player may leave empty. */
export function PlatformAndStore({ holder }: { holder: ImportHolder }) {
    const draft = listDraft(holder);
    const [copy, setCopy] = useState(draft.copy);
    const [open, setOpen] = useState(false);
    const platform = useRef<HTMLSelectElement>(null);
    const id = useId();
    const given = copyWords(copy);

    useEffect(() => {
        if (open) platform.current?.focus();
    }, [open]);

    const choose = (next: GivenCopy) => {
        draft.copy = next;
        setCopy(next);
        const { ownedKind, ownedPlaces } = ownedCopyOf(next.store);
        holder.setPlatformAndCopy(next.platformId, ownedKind, ownedPlaces);
    };

    const [action, actionName] = open
        ? [close, closeWhat(optional.heading)]
        : given
          ? [words.change, changeWhat(optional.heading)]
          : [optional.add, optional.addWhat(optional.heading)];

    return (
        <div className="bd-import-head">
            <h2 className="bd-import-subtitle">{optional.title}</h2>
            <p>{optional.lead}</p>
            <div className="bd-import-fact">
                <h3>{optional.heading}</h3>
                <div>
                    <p>{open ? optional.same : given || optional.empty}</p>
                </div>
                <Button aria-label={actionName} aria-expanded={open} onClick={() => setOpen(!open)}>
                    {action}
                </Button>
                {open && (
                    <div className="bd-import-panel bd-import-selects">
                        <div className="bd-field">
                            <label className="bd-field__label" htmlFor={`${id}-platform`}>
                                {optional.platform}
                            </label>
                            <select
                                ref={platform}
                                id={`${id}-platform`}
                                className="bd-field__input"
                                value={copy.platformId ?? ""}
                                onChange={(event) =>
                                    choose({ ...copy, platformId: Number(event.target.value) || null })
                                }
                            >
                                <option value="">{optional.notSet}</option>
                                {platformChoices.map((choice) => (
                                    <option key={choice.id} value={choice.id}>
                                        {choice.name}
                                    </option>
                                ))}
                            </select>
                        </div>
                        <div className="bd-field">
                            <label className="bd-field__label" htmlFor={`${id}-store`}>
                                {optional.ownedOn}
                            </label>
                            <select
                                id={`${id}-store`}
                                className="bd-field__input"
                                value={copy.store ?? ""}
                                onChange={(event) =>
                                    choose({ ...copy, store: (event.target.value || null) as GivenCopy["store"] })
                                }
                            >
                                <option value="">{optional.notSet}</option>
                                {storeChoices.map(([store, name]) => (
                                    <option key={store} value={store}>
                                        {name}
                                    </option>
                                ))}
                            </select>
                        </div>
                    </div>
                )}
            </div>
        </div>
    );
}
