// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useState } from "react";
import { fn } from "storybook/test";
import preview from "#storybook/preview";
import "../library/library.css";
import { Button } from "./Button";
import { Modal } from "./Modal";

const meta = preview.meta({
    title: "UI/Modal",
    component: Modal,
});

/**
 * A modal dialog: the page behind is inert, focus stays inside and returns to the button that opened it, and Escape or
 * a press on the scrim closes it. A destructive confirmation has Cancel focused first and one danger button.
 */
export const DeleteConfirmation = meta.story({
    render: () => {
        const [open, setOpen] = useState(false);
        return (
            <>
                <Button onClick={() => setOpen(true)}>Delete list</Button>
                {open && (
                    <Modal labelledBy="story-title" onClose={() => setOpen(false)} className="bd-list-form">
                        <h2 id="story-title" className="bd-list-form__title">
                            Delete {"“"}Co-op nights{"”"}?
                        </h2>
                        <p className="bd-list-form__body">
                            The list goes away for good, on every device. Games stay where they are in your collection
                            and wishlist. You can't undo this.
                        </p>
                        <div className="bd-list-form__actions">
                            <Button onClick={() => setOpen(false)}>Cancel</Button>
                            <Button variant="danger" onClick={fn()}>
                                Delete list
                            </Button>
                        </div>
                    </Modal>
                )}
            </>
        );
    },
});
