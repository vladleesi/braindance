// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { Button } from "../ui/Button";
import { Modal } from "../ui/Modal";
import { importStrings as words } from "./importStrings";

/** A question before something is given up, with the way to keep it first. */
export function Question({
    title,
    body,
    keep = words.keepGoing,
    confirm,
    onConfirm,
    onClose,
}: {
    title: string;
    body: string;
    keep?: string;
    confirm: string;
    onConfirm: () => void;
    onClose: () => void;
}) {
    return (
        <Modal labelledBy="bd-import-question" onClose={onClose} className="bd-import-dialog">
            <h2 id="bd-import-question">{title}</h2>
            <p>{body}</p>
            <div className="bd-import-actions">
                <Button onClick={onClose}>{keep}</Button>
                <Button variant="danger" onClick={onConfirm}>
                    {confirm}
                </Button>
            </div>
        </Modal>
    );
}
