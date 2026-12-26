// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.text

import java.text.Normalizer

internal actual fun toNfc(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)
