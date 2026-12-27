// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.auth

import dev.vladleesi.braindanceapp.utils.toSafeExternalUrl
import io.ktor.http.parseUrl

private val PROVIDER_HOSTS = setOf("accounts.google.com", "appleid.apple.com")

/**
 * Whether this is a page one of the sign-in providers serves: an `https` link, without credentials, on the host of
 * Google or Apple. The API names the page a browser is sent to, so the app checks it too and never follows a link
 * to any other site, whatever the API (or something between) answered.
 */
fun String.isProviderSignInUrl(): Boolean = toSafeExternalUrl()?.let(::parseUrl)?.host in PROVIDER_HOSTS
