// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.text

import platform.Foundation.NSString
import platform.Foundation.precomposedStringWithCanonicalMapping

@Suppress("CAST_NEVER_SUCCEEDS")
internal actual fun toNfc(text: String): String = (text as NSString).precomposedStringWithCanonicalMapping
