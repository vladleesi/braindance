// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { PageRef } from "braindance";
import { Suspense, useLayoutEffect } from "react";
import { PageLoadFailed } from "../components/browse/StatusBlock";
import { ErrorBoundary } from "../components/shell/ErrorBoundary";
import { PageLoading } from "../components/ui/Loader";
import { pageComponent, retryFailedPages } from "./pages";
import { EntryProvider, useEntryKey, useLocation, useRouter } from "./RouterContext";
import { TitleReset } from "./title";

/**
 * The page of the current history entry. Each page renders afresh, with the holders it already has, and the tabs of one
 * page, such as a profile's, change inside it. When the page
 * cannot be drawn, most often because its code could not load, the shell stays and the page's place says so, with Try
 * again. Another entry, through a link, Back, or Forward, draws normally.
 */
export function RouteView() {
    const location = useLocation();
    const router = useRouter();
    return (
        <>
            <TitleReset key={location.pageKey} />
            <ErrorBoundary
                resetKey={location.key}
                onError={retryFailedPages}
                fallback={(retry) => (
                    <EntryProvider key={location.key} entryKey={location.key}>
                        <PageLoadFailed
                            onRetry={() => {
                                router.focusAgain(location.key);
                                retry();
                            }}
                        />
                    </EntryProvider>
                )}
            >
                <Suspense fallback={<PageLoading />}>
                    <EntryProvider key={location.pageKey} entryKey={location.key}>
                        <CurrentPage page={location.page} path={location.path} />
                        <ScrollRestorer />
                    </EntryProvider>
                </Suspense>
            </ErrorBoundary>
        </>
    );
}

/** The page's own component, looked up as it draws, so a page drawn again after a failed load loads its code again. */
function CurrentPage({ page, path }: { page: PageRef | null; path: string }) {
    const Page = pageComponent(page);
    return <Page page={page} path={path} />;
}

/**
 * Puts the page at the top after a navigation, at the part a #fragment named, or back where it was after Back or
 * Forward, once it has drawn.
 */
function ScrollRestorer() {
    const router = useRouter();
    const key = useEntryKey();
    useLayoutEffect(() => {
        const y = router.takeScroll(key);
        const anchor = router.takeAnchor(key);
        const target = anchor === null ? null : document.getElementById(anchor);
        if (target) target.scrollIntoView();
        else if (y !== null) window.scrollTo(0, y);
    }, [router, key]);
    return null;
}
