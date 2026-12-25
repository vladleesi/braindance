// SPDX-License-Identifier: MPL-2.0

package dev.vladleesi.braindanceapp.data.text

import java.text.Normalizer

internal actual fun toNfc(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)
