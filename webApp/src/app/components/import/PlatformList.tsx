// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { ImportHolder } from "braindance";
import { PageHeading } from "../../router/PageHeading";
import { Icon } from "../ui/Icon";
import { importPlatforms, importStrings as words } from "./importStrings";

const platforms = ["Steam", "PlayStation", "Xbox", "Switch", "Epic", "Gog"];

/** Step 1: where the player's games are. */
export function PlatformList({ holder }: { holder: ImportHolder }) {
    const way = (key: string, body?: string) => (
        <button type="button" className="bd-import-way" onClick={() => holder.choosePlatform(key)}>
            <span className="bd-import-way__text">
                <span className="bd-import-way__name">{importPlatforms[key]?.name}</span>
                {body && <span className="bd-import-way__body">{body}</span>}
            </span>
            <Icon name="chevronRight" size={18} strokeWidth={1.8} />
        </button>
    );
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
            <div className="bd-import-ways">{way("Elsewhere", words.elsewhereBody)}</div>
        </>
    );
}
