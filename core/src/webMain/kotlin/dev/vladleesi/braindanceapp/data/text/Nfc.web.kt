// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.text

import kotlin.js.ExperimentalWasmJsInterop

internal actual fun toNfc(text: String): String = nfc(text)

@OptIn(ExperimentalWasmJsInterop::class)
private fun nfc(text: String): String = js("text.normalize('NFC')")
