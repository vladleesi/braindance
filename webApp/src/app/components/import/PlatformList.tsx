// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder } from "braindance";
import { PageHeading } from "../../router/PageHeading";
import { Icon } from "../ui/Icon";
import { fileStrings } from "./fileStrings";
import { importPlatforms, importStrings as words } from "./importStrings";

const platforms = ["Steam", "PlayStation", "Xbox", "Switch", "Epic", "Gog"];

/** Step 1: where the player's games are. A file is one of the places only while the server can find its games. */
export function PlatformList({ holder, canMatch }: { holder: ImportHolder; canMatch: boolean }) {
    const card = (name: string | undefined, onClick: () => void, body?: string) => (
        <button type="button" className="bd-import-way" onClick={onClick}>
            <span className="bd-import-way__text">
                <span className="bd-import-way__name">{name}</span>
                {body && <span className="bd-import-way__body">{body}</span>}
            </span>
            <Icon name="chevronRight" size={18} strokeWidth={1.8} />
        </button>
    );
    const way = (key: string, body?: string) =>
        card(importPlatforms[key]?.name, () => holder.choosePlatform(key), body);
    return (
        <>
            <div className="bd-import-head">
                <PageHeading className="bd-import-head__title">{words.platformsTitle}</PageHeading>
                <p>{words.platformsLead}</p>
            </div>
            <ul className="bd-import-ways bd-import-ways--platforms">
                {platforms.map((key) => (
                    <li key={key}>{way(key)}</li>
                ))}
            </ul>
            <h2 className="bd-import-subtitle">{words.elsewhere}</h2>
            <div className="bd-import-ways">
                {way("Elsewhere", words.elsewhereBody)}
                {canMatch && card(fileStrings.way, () => holder.openSource("File"), fileStrings.wayBody)}
            </div>
        </>
    );
}
