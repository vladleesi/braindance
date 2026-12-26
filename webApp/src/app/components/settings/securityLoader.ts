// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { retryableLazy } from "../../router/retryableLazy";

/**
 * Sign-in and security, loaded when its part of Settings first opens. Its code is the sign-in and account code, which
 * stays out of the other parts, out of the first load, and out of every page that does not open it. A page that
 * failed to load it asks again through [retry].
 */
export const securityPage = retryableLazy(() => import("./SecurityPage"));
