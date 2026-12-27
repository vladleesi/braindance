// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { NotFoundBlock } from "../components/browse/StatusBlock";
import type { PageProps } from "../router/pages";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

/** The page for an address the app does not serve: the mark, what happened, and the ways on. */
export default function NotFoundPage(_: PageProps) {
    usePageTitle(strings.pageNotFound);
    return <NotFoundBlock />;
}
