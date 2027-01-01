// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useState } from "react";
import { Button } from "../ui/Button";
import { Icon } from "../ui/Icon";
import { downloadRows, type LostRow } from "./download";
import { fileStrings as words } from "./fileStrings";
import type { ListDraft } from "./listDraft";

/** The button that saves rows of the file, and what went wrong if it could not. */
export function DownloadRows({ draft, rows }: { draft: ListDraft; rows: () => LostRow[] }) {
    const [failed, setFailed] = useState(false);
    const total = rows().length;
    if (total === 0) return null;
    return (
        <>
            <Button icon="download" onClick={() => downloadRows(draft, rows()).then((saved) => setFailed(!saved))}>
                {words.download(total)}
            </Button>
            {failed && (
                <p className="bd-import-alert" role="alert">
                    <Icon name="alert" size={16} strokeWidth={2} />
                    {words.downloadFailed}
                </p>
            )}
        </>
    );
}
