// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type LibraryNoticeView, NoticeKind } from "braindance";
import { useEffect } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { strings } from "../../strings";
import { useToast } from "./Toast";

/** The words of a library notice. A cap's number comes from Kotlin, already formatted, or is null when unknown. */
export function noticeMessage(notice: LibraryNoticeView): string {
    const words = strings.libraryNotice;
    const status = notice.status ? words.status[notice.status.name] : "";
    const name = notice.name ?? "";
    switch (notice.kind) {
        case NoticeKind.AddedToStatus:
            return words.addedTo(status);
        case NoticeKind.MovedToStatus:
            return words.movedTo(status);
        case NoticeKind.MovedFromWishlist:
            return words.movedFromWishlist(status);
        case NoticeKind.AddedToWishlist:
            return words.addedToWishlist;
        case NoticeKind.RemovedFromWishlist:
            return words.removedFromWishlist;
        case NoticeKind.RemovedFromCollection:
            return words.removedFromCollection;
        case NoticeKind.AddedToList:
            return words.addedToList(name);
        case NoticeKind.RemovedFromList:
            return words.removedFromList(name);
        case NoticeKind.ListDeleted:
            return words.listDeleted(name);
        case NoticeKind.FailedNetwork:
            return words.network;
        case NoticeKind.FailedTooManyRequests:
            return words.tooManyRequests;
        case NoticeKind.FailedUnavailable:
            return words.unavailable;
        case NoticeKind.FailedGameNotAddable:
            return words.gameNotAddable;
        case NoticeKind.FailedListGone:
            return words.listGone;
        case NoticeKind.FailedLibraryFull:
            return words.libraryFull(notice.countText ?? null);
        case NoticeKind.FailedListFull:
            return words.listFull(notice.name ?? null, notice.countText ?? null);
        case NoticeKind.FailedListItemsFull:
            return words.listItemsFull(notice.countText ?? null);
        case NoticeKind.FailedListLimit:
            return words.listLimit(notice.countText ?? null);
        default:
            return words.other;
    }
}

function isFailure(notice: LibraryNoticeView): boolean {
    return notice.kind.ordinal >= NoticeKind.FailedNetwork.ordinal;
}

/**
 * Shows each library notice in the toast, with Undo or View list where the notice has one. When the toast goes away
 * unanswered, the notice is dismissed, so its Undo cannot be used once it is no longer shown.
 */
export function LibraryNoticeBridge() {
    const app = useApp();
    const toast = useToast();
    const notice = useObservable(app.libraryNotices.state);
    const noticeId = notice?.id;
    // biome-ignore lint/correctness/useExhaustiveDependencies: a notice shows once, when its id appears.
    useEffect(() => {
        if (!notice) return;
        const { id } = notice;
        toast(noticeMessage(notice), isFailure(notice) ? "alert" : "check", {
            ...(notice.canUndo
                ? { action: { label: strings.libraryNotice.undo, onPress: () => app.libraryNotices.undo(id) } }
                : {}),
            ...(notice.listPath ? { link: { label: strings.libraryNotice.viewList, to: notice.listPath } } : {}),
            onClose: () => app.libraryNotices.dismiss(id),
        });
    }, [noticeId, app, toast]);
    return null;
}
