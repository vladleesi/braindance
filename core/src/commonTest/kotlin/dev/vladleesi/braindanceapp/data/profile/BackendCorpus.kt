// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.data.profile

/** One text and what the backend's own `ProfileRules` answered for it: whether it accepts it, and the form it keeps. */
internal class BackendCase(
    val bio: Boolean,
    val text: String,
    val serverAccepts: Boolean,
    val stored: String?,
)

/**
 * Texts with the backend's answers, made by running the backend's `displayName` and `bio` over text drawn from
 * combining marks, decomposed letters, Hangul jamo, joiners, emoji, blank-line runs, line endings, tags, private
 * use and padding. A lone surrogate is mangled by the Kotlin/JS compiler in a literal, and only texts the backend
 * refuses hold one, so those cases check nothing there.
 */
internal val backendCorpus: List<BackendCase> by lazy {
    listOf(
        BackendCase(
            false,
            "\uac00  \uac00\u2764\ufe0f\u000a\u000a\u0301\u000de\u0301\u0302\u212b" +
                "\u0300\u0301\u0302\u0303\u0304\u200d\u000d\u000a\ud83c\udff4\udb40" +
                "\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f" +
                "\u212b\u2764\ufe0fZb\u1e9b\u0323  \u200d\u0627\ud800\u00ad\u0378\u000a",
            false,
            null,
        ),
        BackendCase(
            true,
            "\ufb00\u0f73\u2028\u2764\ufe0f\u0301\u0301\u000a\ufffd\ue000\u200ca" +
                "\ud83d\ude00\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40" +
                "\udc6e\udb40\udc67\udb40\udc7f\u0378\u0915\u094d\u200d\u0937\u1e9b" +
                "\u0323\uac00",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u000a",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u200d\ufb00\u000d\u000a",
            false,
            null,
        ),
        BackendCase(
            false,
            "\uac00a\u030a\u1100\u1161\u11a8",
            true,
            "\uac00\u00e5\uac01",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u0301\u0301 \u200c  a\u2800\ud800\u00ad\u212b\ufb00\ufb00\u0627\ue000" +
                "\u0300\u0301\u0302\u0303\u0304\uac00\ud83d\ude00\u0009\u0915\u094d" +
                "\u200d\u0937\uac00\u00e9\u0301\u0301 \ud83d\ude00b\u00e9\u212b\u212b" +
                "\u0300\u0301\u0302\u0303\u0304\u0305\u0627\u0300\u0301\u0302\u0303" +
                "\u0304\u0645\u200c\u062e\ud800\ud83d\ude00\u01c5b\u1100\u1161\u11a8" +
                "\u01c5  ",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305\u0627\u0627\u000d\u000a\ud83d" +
                "\ude00\ue000",
            false,
            null,
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\ud83d\udc68\u200d\ud83d\udc69  \u0301\u0301\u200d\u0627\u000d\u000a" +
                "\u00e9 \ufffd\u0915\u094d\u200d\u0937 \u01c5\u000d\u000a\u200d\u1e9b" +
                "\u0323\u000d\u000a\u200cb\ud800\u2800\u0000a\u0301\u2028\u0300\u0301" +
                "\u0302\u0303\u0304\u0305\u0f75\u212b\ud83c\udff4\udb40\udc67\udb40" +
                "\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u000a\u0301" +
                "\u0301\ufdd0e\u0301\u0300\u0301\u0302\u0303\u0304\u0305\u0009\u000d" +
                "\u000a\u200c\u0301\u0301\ufffd\ud800\u000a\u000a\u000a\u000a  \ufffd" +
                "\u0009\u01c5\u0301\u1100\u1161\u11a8\u00ad\u0301a\u030a\u0f73\ud83d" +
                "\udc68\u200d\ud83d\udc69\u1e9b\u0323\u0f81\ufffd\u2028\u0915\u094d" +
                "\u200d\u0937\u0301\u1e9b\u0323\u1100\u1161\u11a8\ufdd0\ud83d\ude00" +
                "\ud83d\udc68\u200d\ud83d\udc69\u000d\u000a\u000a\u000a\u000a\u1f82" +
                "\u200d\u0009\u1e9b\u0323\u0f73\u0301\u000d\ue000\u1f82\u000a\u000a" +
                "\u000a\u000a\u2764\ufe0f\u000a\u000a\u0378\u000d\u000a\u0300\u0301" +
                "\u0302\u0303\u0304\u0305\ud83d\udc68\u200d\ud83d\udc69\u1f82\u0301" +
                "\u0301\u0f81\u0915\u094d\u200d\u0937  \u0300\u0301\u0302\u0303\u0304" +
                "\u0305\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e" +
                "\udb40\udc67\udb40\udc7f\u2028\ud800\u00e9\u00ad\u2764\ufe0fa\u030ae" +
                "\u0301\u0344\ue000\u0f81\u1e9b\u0323\ud800\u1e9b\u0323\u0378  \u0f75  " +
                "\u00e9\u0f75",
            false,
            null,
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\ufdd0\u2764\ufe0f\u0645\u200c\u062e\u0f75\u0300\u0301\u0302\u0303" +
                "\u0304\u0305\ufdd0\u0000\u2028\u000a\u2764\ufe0f\u1f82\ud800",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0f73\u000a\u000a\u000a\u000a\u1100\u1161\u11a8\u000a\u000a\ud83c" +
                "\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67" +
                "\udb40\udc7f\u1100\u1161\u11a8\u0915\u094d\u200d\u0937\u000d\u000a" +
                "\u00e9\u00ada\u030a \uac00\u0300\u0301\u0302\u0303\u0304\u0305\u1100" +
                "\u1161\u11a8\ufdd0\u2764\ufe0fb\u212bb \u00ad\u0f75\u0f81\u0000\u212b" +
                "\ud83d\udc68\u200d\ud83d\udc69b\u2800\u0627\u000d\u000a\u0009\u200d" +
                "\ue000\u000a\u1f82\u2764\ufe0fe\u0301\u0f75\u000d\u0301\u0301\u0000" +
                "\uac00\u2028\u200d\u0301\u0301\u0300\u0301\u0302\u0303\u0304\u2800Z" +
                "\ufdd0\u000d\u000a\u0000",
            false,
            null,
        ),
        BackendCase(
            true,
            "\ud83d\udc68\u200d\ud83d\udc69\u00ad\u000a\u212b\u00ad",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u2028\u0f75\u00e9a\u030a\u0300\u0301\u0302\u0303\u0304\u0305\u1e9b" +
                "\u0323e\u0301",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u2764\ufe0f\u2764\ufe0f\u000d\ue000  \u1100\u1161\u11a8\u00e9\u0378" +
                "\u2028",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u1f82e\u0301\u0302\u200c",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0301\u0301\u0344\u1e9b\u0323\ue000\u2764\ufe0f\u0f73a\u030a\u0915" +
                "\u094d\u200d\u0937\u000a\u000a\ufb00\ufffd\u0300\u0301\u0302\u0303" +
                "\u0304\u0305\u2800\u200c\u1f82Z\u0378\u00e9 \ud83d\ude00\u000a\ufb00 " +
                "\u00ad\u0378\u0627\ufffd\u0645\u200c\u062e\u0378\u000a\u0f75\u0301" +
                "\u0301\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e" +
                "\udb40\udc67\udb40\udc7f\u200d\u000d\u01c5\u0301\ufdd0b\u0009\u01c5" +
                "\u0344\u1f82 \u0f81  \u0301\u0301  \u0915\u094d\u200d\u0937\ufffd" +
                "\ud800\u0300\u0301\u0302\u0303\u0304\u0305\u2800\u000a\u000a\u000a" +
                "\u000a\u1100\u1161\u11a8\u0f73\u0915\u094d\u200d\u0937",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u2028",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u01c5\u000d\u000a\u0300\u0301\u0302\u0303\u0304\ud800",
            false,
            null,
        ),
        BackendCase(
            true,
            "e\u0301\u0302\u0300\u0301\u0302\u0303\u0304\u0305\u0344\u200d\ufffd" +
                "\ud83d\ude00 \u00ad\u0f73\u0f81\u0301\ufb00",
            false,
            null,
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u000a\u000a\u000a\u000a\u0627",
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u000a\u000a\u0627",
        ),
        BackendCase(
            false,
            "\ud83d\udc68\u200d\ud83d\udc69\u000a\u000a\u000a\u000a\u0300\u0301" +
                "\u0302\u0303\u0304e\u0301\u0302\u000a\u000a\u000a\u000a\u0000\u0627" +
                "\ud83d\udc68\u200d\ud83d\udc69\u2800a\u030a\u0000b\ud83d\ude00e\u0301" +
                "\u0302\u01c5\u00e9\u000d\u000ae\u0301\u0302\u0627\ufffd\u000a\u000a" +
                "\u000a\u000a\u0301\ufb00\u0645\u200c\u062e\u200d\ue000\u0000\u000a" +
                "\u000a\u000a\u000a\u1e9b\u0323\u00ad\u2800\u000d\u000a\u00ad\ud83d" +
                "\udc68\u200d\ud83d\udc69\ud83d\ude00\u0300\u0301\u0302\u0303\u0304" +
                "\u0305\u000a\u000a\u000a\u000a\u2800\u01c5 \u0378\u200d\u0f81\ud83d" +
                "\ude00\u0000",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0009\u1100\u1161\u11a8",
            true,
            "\uac01",
        ),
        BackendCase(
            false,
            "\u0300\u0301\u0302\u0303\u0304\u0305a\u030a\u0627\u01c5\ufdd0 a\u030a" +
                "\u000a\u000a\u000a\u000a\u000a\u0f73\u0915\u094d\u200d\u0937\ufdd0" +
                "\u01c5\u1f82\u0627\u000a\u000a\u000a\u000a\u0f75b\u0300\u0301\u0302" +
                "\u0303\u0304\u0305\u0627\ufffd\ud83d\ude00\u0301\u0301\u000a\ud800" +
                "\u1e9b\u0323\u0300\u0301\u0302\u0303\u0304\u2028  \ud83d\ude00\uac00" +
                "\u0645\u200c\u062e\ufb00\u212b\u0f81a\u030aa\u030a\u0f81\uac00\ud83d" +
                "\udc68\u200d\ud83d\udc69\u00e9a\u030a\u200c\u212b\ud83c\udff4\udb40" +
                "\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f" +
                "\u0f75\u2800\u2028a",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u0301\u0301\u1e9b\u0323\u0301\u0301\u0300\u0301\u0302\u0303\u0304" +
                "\u000a\u000a\u000a\u000a\u0378\u000a\u000a\u000a\u000a\u0645\u200c" +
                "\u062e\u2800\u0300\u0301\u0302\u0303\u0304\u0627\u1100\u1161\u11a8" +
                "\ufffd\u0301b\u212b\u2028\ud83d\udc68\u200d\ud83d\udc69\ud800\u1100" +
                "\u1161\u11a8\u1100\u1161\u11a8\ud800\u0344\ufffd\ufffd\u0f73\ud800e" +
                "\u0301\u0302\u000a\u000a\u0915\u094d\u200d\u0937\uac00a\u030a\u0f73" +
                "\u0301\u0301\u0000\u1e9b\u0323\u000ab\u1100\u1161\u11a8 \ue000\u0344" +
                "\u000d\u00ad\u0f81\ue000\ud800\u0f81\u0627\u0300\u0301\u0302\u0303" +
                "\u0304\uac00\u0627\u000d\u0300\u0301\u0302\u0303\u0304\u0305\ufffdZ" +
                "\ud83d\udc68\u200d\ud83d\udc69\u0344\u000a\u000a\u00e9\u00e9\u0f73" +
                "\u0645\u200c\u062e\u0f73\u0f73\u0915\u094d\u200d\u0937\u200c\u0f81" +
                "\u212b\u2028\u0645\u200c\u062e\u0627e\u0301\u0f81\u000a\u000a\u000d" +
                "\u00e9\u000a\u000a\u000a\u000a\ud800\ufffd\ue000\u0300\u0301\u0302" +
                "\u0303\u0304\ud800\u0300\u0301\u0302\u0303\u0304\u0305\u0645\u200c" +
                "\u062ee\u0301\ufdd0\u000a\u2028\u1100\u1161\u11a8Z\u000a\u000a\u000a" +
                "\u000a\u200cZ\u0645\u200c\u062e\u1f82\u000a\u000a\u000d\u000a\u0f75" +
                "\u0300\u0301\u0302\u0303\u0304\u0305\u212b\ud83d\udc68\u200d\ud83d" +
                "\udc69\u0f73\ud83d\ude00\ufb00",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u000a\u000a\u000aa\ud83d\ude00",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u000a\u000a\u0f75",
            true,
            "\u0f71\u0f74",
        ),
        BackendCase(
            false,
            "\u1f82\u200c\u212b\u0300\u0301\u0302\u0303\u0304\u000d\u0300\u0301" +
                "\u0302\u0303\u0304\u000d\uac00a\u030a\u2800\u0378\u2764\ufe0f\u212b" +
                "\u00ad\u1100\u1161\u11a8e\u0301\ufb00\u0009\u2800\u0300\u0301\u0302" +
                "\u0303\u0304\u0301\u0301\u0645\u200c\u062e\u01c5\u2764\ufe0f\ue000" +
                "\u000a\u000a\u0344\u200d\u0f73\u0300\u0301\u0302\u0303\u0304\u0305" +
                "\u200cb\u0645\u200c\u062e\u0300\u0301\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u000d\u2800\u200ce\u0301\u2764\ufe0f",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1100\u1161\u11a8",
            true,
            "\uac01",
        ),
        BackendCase(
            true,
            "\u2764\ufe0f\u0f81\u0f81\u0009\u200d\ue000e\u0301\u0302\u000d\ud83c" +
                "\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67" +
                "\udb40\udc7fe\u0301\u0009\u212ba\u200d\u0301\u000a\u000a\u000a\u000a" +
                "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7fa\u0301\u0300\u0301\u0302\u0303\u0304\u0000\uac00" +
                "\u0f75\u000d\u000a\u0627\u0f81\u0344\ud83d\udc68\u200d\ud83d\udc69" +
                "\ud800\u1f82\u0f73\u00ad\u0627e\u0301\u0302\u1100\u1161\u11a8\u01c5" +
                "\u1f82\u0009\u000aa\u030aa\ue000\u0344  e\u0301\u00ad\u000a\u000a" +
                "\u000a\u000ab\u0627\u2800\u0627\uac00\u1100\u1161\u11a8\u0300\u0301" +
                "\u0302\u0303\u0304\u0305\u0f81\ufffde\u0301  \u200c",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ufdd0\u2028\u0378\u200c\u0627\u1f82\u0300\u0301\u0302\u0303\u0304" +
                "\u0305\ud83d\ude00e\u0301\u0302",
            false,
            null,
        ),
        BackendCase(
            true,
            "a\u030ae\u0301\u0302\uac00",
            true,
            "\u00e5\u00e9\u0302\uac00",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u1100\u1161\u11a8\uac00\u0300\u0301\u0302\u0303\u0304\ufb00\ud800" +
                "\u0915\u094d\u200d\u0937a\u030a\u0f81\ufdd0\u0344\u0300\u0301\u0302" +
                "\u0303\u0304\u0305\u0300\u0301\u0302\u0303\u0304\ud800\u000a\u000a" +
                "\u2800\u0f73\u1f82Z\u0000\u2028  \u00ad\uac00\u1e9b\u0323e\u0301\uac00" +
                "\ufb00\u0915\u094d\u200d\u0937\ufffd\u2800\u0f75\u0915\u094d\u200d" +
                "\u0937\u00e9\u0915\u094d\u200d\u0937\u0f73\ufffd\u00ad\u0378\ufdd0" +
                "\u000d\u00e9\u000a\u000a\u000a\u000a\u0300\u0301\u0302\u0303\u0304" +
                "\u0305\u2800\u00e9 \u000d\u0009\ud83d\udc68\u200d\ud83d\udc69\u000ae" +
                "\u0301\ue000\u0344\u00ad\u1100\u1161\u11a8\u000d\u0f75a\u000d\u000a" +
                "\ud800\u000d\u0000\u0300\u0301\u0302\u0303\u0304\u0305\u0f73\u2028be" +
                "\u0301a\u0009\ud800\u0301\u0344\u0300\u0301\u0302\u0303\u0304\u0305  " +
                "\u0645\u200c\u062e\u1100\u1161\u11a8\ufb00\u0f75\u0645\u200c\u062e" +
                "\u00ad\u212b\u0300\u0301\u0302\u0303\u0304\u0305\u0f73  \u0627Z\u0301" +
                "\u0300\u0301\u0302\u0303\u0304\u0627\u00ad\u000d a\u2028\u0645\u200c" +
                "\u062e\u2764\ufe0f\u212b\u0915\u094d\u200d\u0937\u0301\u0344\u0000" +
                "\u00e9\u2800\u0915\u094d\u200d\u0937\u0301Z\u200ca\u030a\ufdd0\u2028" +
                "\u0f73Z\u1f82\u0f81\u2764\ufe0f\u0300\u0301\u0302\u0303\u0304\u0305",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0378\u0009\u200d\u200c",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "b\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\ufb00\u0301\u0301\ud83d\udc68\u200d\ud83d\udc69" +
                "\u000d\ud83d\ude00",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u2800\u000d\uac00Z\u212b\u0f73\u01c5\u0f73\u000d\u000a\u000a\u000a" +
                "\ud83d\udc68\u200d\ud83d\udc69\u000d\ue000\u0915\u094d\u200d\u0937" +
                "\u0301\u00ad\u00ad\ud83d\udc68\u200d\ud83d\udc69\ud83c\udff4\udb40" +
                "\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f" +
                "\u212b\u0f73\u2764\ufe0f\u0009\u0301\u0301\u000a\u000a\u200d\u000a" +
                "\u000a\u0645\u200c\u062e\u00ad\u2028\u00ad \u0301\u0301\u1e9b\u0323" +
                "\u0300\u0301\u0302\u0303\u0304\u0305\ud83d\udc68\u200d\ud83d\udc69" +
                "\u200d\u0627\ufffde\u0301\u200d\u0645\u200c\u062e\uac00\ufffdZe\u0301" +
                "\u0302\u2800\ufb00\u00e9\u2800\uac00\u000a  e\u0301\u0302",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u000a\u000a\u000a\u000a\u000a\u000a\u000a\u000a\u000a\u000aZ\u200d" +
                "\u000a\u000a\u000a\u000ab\u1f82\ufb00\u000a\u0300\u0301\u0302\u0303" +
                "\u0304\u0305\u1f82\u200d\ufffd\u000d\ud83c\udff4\udb40\udc67\udb40" +
                "\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u0645\u200c" +
                "\u062e\u000a\u2800\u01c5\u0f75\u2764\ufe0f\ufdd0a\ufb00\u0645\u200c" +
                "\u062e\u00ad\u0f75e\u0301b\u0000\u1f82\ud83c\udff4\udb40\udc67\udb40" +
                "\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u000a\uac00" +
                "\u0915\u094d\u200d\u0937 \u0915\u094d\u200d\u0937\ud83d\udc68\u200d" +
                "\ud83d\udc69\u212b\u0f75\u00e9  \u1100\u1161\u11a8\u0645\u200c\u062ea" +
                "\u0f75\u0f81\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40" +
                "\udc6e\udb40\udc67\udb40\udc7f\uac00e\u0301\u0302\u0344\u0300\u0301" +
                "\u0302\u0303\u0304\ud83d\ude00\u0300\u0301\u0302\u0303\u0304a\u000a" +
                "\ufdd0\ud83d\ude00\uac00\ufdd0\u000a\u000a\u000a\u000a\u0f73\ue000" +
                "\ufdd0\u0915\u094d\u200d\u0937\u2800\u200d\u0627\uac00\ud800\ufb00" +
                "\u0300\u0301\u0302\u0303\u0304\u0305\ufffd\ufb00a\u2028\u0009\u200d" +
                "\u000a\u000a\u000a\u000a\u212bb\u0915\u094d\u200d\u0937\u0009\ud83d" +
                "\ude00\u00ad\u0378\ufb00\ufffd\ud83c\udff4\udb40\udc67\udb40\udc62" +
                "\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u0344\u1100\u1161" +
                "\u11a8\u200d\u0301\u0301\ufffda\u030aZ\u000a\u000a\u000a\u000ae\u0301" +
                "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u000d\u000a\u1100\u1161\u11a8\u000d",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0645\u200c\u062ee\u0301\u0302\ud83d\udc68\u200d\ud83d\udc69\u212b" +
                "\u00ad\u0009\u212b  \u0627\u1e9b\u0323",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u1100\u1161\u11a8\u0f81\ud800\u000d\u000a  \u0344\u1f82",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1f82\u0301\u0301\ufffd",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u00ad",
            false,
            null,
        ),
        BackendCase(
            false,
            "e\u0301\ue000\u2028\ud83d\udc68\u200d\ud83d\udc69\u2028Z\u01c5\ufffd" +
                "\u0378\u0915\u094d\u200d\u0937\u1100\u1161\u11a8\u00e9",
            false,
            null,
        ),
        BackendCase(
            true,
            "a\u030a\u0300\u0301\u0302\u0303\u0304\u0305\ud83d\udc68\u200d\ud83d" +
                "\udc69a\u0645\u200c\u062e\ue000\ud83d\ude00\u0301\u212b\u0645\u200c" +
                "\u062e\u01c5\u0627\u0645\u200c\u062e\u200d\ufb00\u1f82\uac00\u1100" +
                "\u1161\u11a8\u000d\u000a\ufffd\u0915\u094d\u200d\u0937\u0627\u01c5" +
                "\u0915\u094d\u200d\u0937\u0f75\u000da\u030a\u2800\u0300\u0301\u0302" +
                "\u0303\u0304\u2764\ufe0f\u200db\u000a\u0f75\ud83d\ude00a\u0f73  \ufdd0" +
                "\u1f82\u0378\u0378\u0f73\u2764\ufe0f\u000a\u000a\u000a\u000a\u0301" +
                "\u00ad\u1f82e\u0301\u0302a\u030a\u0000\u0300\u0301\u0302\u0303\u0304" +
                "\u1100\u1161\u11a8\u0915\u094d\u200d\u0937\u2028\u01c5\u1f82e\u0301" +
                "\u0302\u000d\u000a\u0645\u200c\u062ea\u00e9\u0301\u0645\u200c\u062e" +
                "\u1f82a\ufffd\u200d\u0f73\ud83c\udff4\udb40\udc67\udb40\udc62\udb40" +
                "\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f  \u2800\u1100\u1161\u11a8" +
                "\u0f73\u0627\ufffd\u1e9b\u0323\u2028\ufb00\u0915\u094d\u200d\u0937" +
                "\u0645\u200c\u062eZ\u200ce\u0301\ud800\u01c5\u0301\u0301\u00e9\u2764" +
                "\ufe0f\u0300\u0301\u0302\u0303\u0304\u0305\u2764\ufe0f\u0009\u0344" +
                "\ufdd0\u1e9b\u0323\u200d\u000a\u000a\u000a\u000a\ud83d\ude00\ud83d" +
                "\ude00\u2800\u000a\u000a\u000a\u000a\ufffd\u0f81\ue000\u200d\u0009",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0915\u094d\u200d\u0937\u0301\u01c5\u0f73\ud83c\udff4\udb40\udc67" +
                "\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7fa\u030a" +
                "\uac00\u0344\ud83d\ude00a\u030a\u0009\u0301\u0301\u1f82e\u0301\u200c" +
                "\u1f82\ud83d\ude00\u00e9\u1f82\ufffd\ufffd\u1f82\u0f75\u0f73 \u2028" +
                "\uac00\u2028\ud800  \u0627\u000dZ\u0301\u0301\u000d\u000a\u2800ab  b" +
                "\u000a\u0915\u094d\u200d\u0937\ufffd\u1f82\u0645\u200c\u062ee\u0301" +
                "\u0302Z\u000a\u00ad\u0300\u0301\u0302\u0303\u0304\u0305\u0301\u0301" +
                "\u0344\u2028\u00e9",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u0009\u1e9b\u0323\u0300\u0301\u0302\u0303\u0304\u0f73",
            false,
            null,
        ),
        BackendCase(
            true,
            "a\u030a\ue000\u000a\u000ae\u0301\u0300\u0301\u0302\u0303\u0304\ufffd" +
                "\u212b\u0300\u0301\u0302\u0303\u0304\u0305\u000d\u1e9b\u0323\u212b" +
                "\u212b\u0301\u0301\u00e9\u0344\u1f82a\u030a\u000d\u000a\u2764\ufe0f" +
                "\u00e9\ue000\u000d\u000ae\u0301\u0302\u2028\u1e9b\u0323\u00e9\u1100" +
                "\u1161\u11a8\u01c5\ufdd0\u0f75\u0009\u212b\u000d  \u0627\u2028\ud800" +
                "\ufffd\u01c5\u0645\u200c\u062e\u200ca\u030ae\u0301e\u0301\u0302\u1100" +
                "\u1161\u11a8\u0000 \u00e9\u0344\u0009\ud800\u0627\u0f81\u00ad\u000a" +
                "\u000a\u000a\u000a\u0009  a\u1f82b\u0627\u0915\u094d\u200d\u0937\u0300" +
                "\u0301\u0302\u0303\u0304\u000d\u000a\ud83c\udff4\udb40\udc67\udb40" +
                "\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u2764\ufe0f" +
                "\u2800",
            false,
            null,
        ),
        BackendCase(
            false,
            "\uac00",
            true,
            "\uac00",
        ),
        BackendCase(
            true,
            "\u0009\u000d\u000a\u000a\u0009\u000a\u000a\u00e9\u1100\u1161\u11a8" +
                "\u0f73\u0378\u200c\u0f81\u2764\ufe0fa\u030a\ud83c\udff4\udb40\udc67" +
                "\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u000a" +
                "\u000a\u000a\u000a\u0000\u2028\u0344\u000d\u000a\ud83d\udc68\u200d" +
                "\ud83d\udc69\u2028\u1f82a\u030a\ufb00b\u1f82\u00ad  \u000a\u000a\u000a" +
                "\u000a\ud83d\ude00\u1f82\u212b",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0378\u0344\ud800\ufb00e\u0301\u0302\ud83d\udc68\u200d\ud83d\udc69" +
                "\u000d\u000a\ufb00\ud83d\ude00\ufffd\u2764\ufe0f\u200c\u212b\u0344e" +
                "\u0301e\u0301\u0302\ud83d\ude00\ufffd\ud83d\udc68\u200d\ud83d\udc69" +
                "\u212b\uac00\u0378b\u0f81\u0009\u000ab\u00ade\u0301\u0302\u0009\u0f73" +
                "\u0300\u0301\u0302\u0303\u0304\u0305e\u0301\u0302\u0300\u0301\u0302" +
                "\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u0f81\u000d\u000ae\u0301\u0302  \u0627a\u030a",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u2028a\u030a\u0301\u0301a\u030a",
            true,
            "\u01fb\u0301\u00e5",
        ),
        BackendCase(
            false,
            "\u000d  \ufb00\u00ad\u0000\u212b\ue000\u2764\ufe0f\u0645\u200c\u062e" +
                "\u0301\u0301\u0009\ud83d\udc68\u200d\ud83d\udc69\u0009\u2764\ufe0f" +
                "\u1e9b\u0323 ",
            false,
            null,
        ),
        BackendCase(
            true,
            "\uac00\u000d\u000a\u000d\u0915\u094d\u200d\u0937\u0f81\u1100\u1161" +
                "\u11a8\u000a\u000a\u000a\u000a\ufdd0a\u030a\u0300\u0301\u0302\u0303" +
                "\u0304\u0305\ufdd0\u00e9\u200cZ\u01c5\u0300\u0301\u0302\u0303\u0304" +
                "\u000d\u200c\u200ce\u0301e\u0301\u2028\u0645\u200c\u062e\u000a\u000a" +
                "\u200c\u01c5\u0300\u0301\u0302\u0303\u0304\u0f75\u0378\u0645\u200c" +
                "\u062e\u0301\u000d\u000a\u00e9\u1e9b\u0323\ud83d\ude00\u000a\u000a" +
                "\u00e9\u00e9\u000a\u000a\u0f73Z\u000d\u000a\u0300\u0301\u0302\u0303" +
                "\u0304\ufffd\ud83d\udc68\u200d\ud83d\udc69\u000a\u000a\ufffd\u00e9  " +
                "\ufffd\u0300\u0301\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0301\u000ae\u0301\u0302",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u2028a\u030a\u000d\u000a\u0009\u2028\ud800\u0000\ud83d\udc68\u200d" +
                "\ud83d\udc69\ud83d\udc68\u200d\ud83d\udc69\u000a\u000a\u000a\u000a" +
                "\u0301\u0301e\u0301\u0302\u200de\u0301\u0302\u000a\u0f81\u00ad\u00ad" +
                "\u2764\ufe0f\u212b\u000d\u000a\u0f73\u1100\u1161\u11a8 \ufffd\u00ad" +
                "\u2028\u1100\u1161\u11a8 ",
            false,
            null,
        ),
        BackendCase(
            true,
            " \u00e9\ud83d\udc68\u200d\ud83d\udc69\uac00\u0915\u094d\u200d\u0937e" +
                "\u0301\u0302\uac00\u000d\u000a \u0300\u0301\u0302\u0303\u0304\u0305e" +
                "\u0301\u0302\u0300\u0301\u0302\u0303\u0304\u0009\u0300\u0301\u0302" +
                "\u0303\u0304\u2028a \u1e9b\u0323\u000d\u000a\u0f81\u0009\u0645\u200c" +
                "\u062e\u0645\u200c\u062e\u000ab\ufb00\u0378e\u0301\u0301\u0301a\u0000" +
                "\u0300\u0301\u0302\u0303\u0304\u0305",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0645\u200c\u062e\u0627\ud83d\udc68\u200d\ud83d\udc69\u0000b\ud800a" +
                "\u030ae\u0301\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40" +
                "\udc6e\udb40\udc67\udb40\udc7f\u000a\u000aa\u2028",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u2800\u2800\u1e9b\u0323",
            false,
            null,
        ),
        BackendCase(
            false,
            "Z\u0645\u200c\u062e\u0301\u0301\u2028e\u0301\u0302\u0300\u0301\u0302" +
                "\u0303\u0304\u0305\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65" +
                "\udb40\udc6e\udb40\udc67\udb40\udc7f\u2764\ufe0f\u200d\u0f75\ufb00" +
                "\u01c5\u200db\u0f75\u0300\u0301\u0302\u0303\u0304\u0305\ufffd",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0645\u200c\u062e\u0300\u0301\u0302\u0303\u0304\ue000\u2800\u0645" +
                "\u200c\u062e\u200c\u0f75\u000a\u000aa\u000a\u000a\u2764\ufe0f\u1f82",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0301Ze\u0301\u0302e\u0301\u0302",
            true,
            "\u0301Z\u00e9\u0302\u00e9\u0302",
        ),
        BackendCase(
            true,
            "\u000a\u2800",
            false,
            null,
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\ufdd0\u0f75\uac00\u0009\u2800e\u0301\u000a\u000a\u000a\u000a\u2800" +
                "\u0300\u0301\u0302\u0303\u0304\ufb00\u212b\ud83d\ude00\u000d\ud800  " +
                "\u200c\u0300\u0301\u0302\u0303\u0304\u0305e\u0301\u0302\ud83d\ude00" +
                "\u000d\u0300\u0301\u0302\u0303\u0304\u0305\u0344b\u1f82\u0645\u200c" +
                "\u062e\u0f73\u0627\u0f81\ue000  ",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0301\u0301\uac00",
            false,
            null,
        ),
        BackendCase(
            true,
            " e\u0301\u0302\u1e9b\u0323Z\u0009\u0301\u0301\u0301\u0301\u000a\u000a" +
                "\u000a\u000a\u0301\u0301\u0645\u200c\u062e\ufb00\u2028",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ud800",
            false,
            null,
        ),
        BackendCase(
            true,
            "\ufffd\u1f82\ue000\u0301\u0301",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0344\u0300\u0301\u0302\u0303\u0304\u0009\ud83d\udc68\u200d\ud83d" +
                "\udc69\u212b\u2764\ufe0f\u01c5\u000d\u000a\u000d\u000a\u2764\ufe0f ",
            false,
            null,
        ),
        BackendCase(
            true,
            "\ue000\ufb00",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1e9b\u0323\u000a\u000a\u000a\u000a\u200c",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u2800\u000a\u000a\ud83d\udc68\u200d\ud83d\udc69\ue000",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0f73 \ud83d\udc68\u200d\ud83d\udc69\ufb00\u0f73\u0f73",
            false,
            null,
        ),
        BackendCase(
            true,
            "\ud800a\u030a\u200c",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u000a\u000a\u0f73",
            true,
            "\u0f71\u0f72",
        ),
        BackendCase(
            true,
            "\u212b\u000a\u000a\u000a\u000a\u0009\u2028\u1f82a",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u200c\u0f81a\u030a\u2028\u000d\u200d\u01c5\u0627\u0000\u1e9b\u0323" +
                "\u0344\u0f81\u000d\u000a\ufdd0 \u0627\u0300\u0301\u0302\u0303\u0304" +
                "\ud83d\ude00\u0009\u0645\u200c\u062e\u1100\u1161\u11a8\u0f73\ud83d" +
                "\ude00\u2800\u0f75\u000d\u000d\u1f82  \u0378\u0f73 \u0f73\u0301\u0301" +
                "\u000a\u000a\u000a\u000a\u0301\u0301",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u000a\u000aa\ud83d\ude00",
            true,
            "a\ud83d\ude00",
        ),
        BackendCase(
            false,
            "\u212b\u01c5\u1100\u1161\u11a8\u0f73\u0344\ue000\u0301",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u2028\u0f81\ufb00\u0301\u0915\u094d\u200d\u0937\u000d\u0300\u0301" +
                "\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u1e9b\u0323",
            true,
            "\u1e9b\u0323",
        ),
        BackendCase(
            false,
            "\u0300\u0301\u0302\u0303\u0304b\u0300\u0301\u0302\u0303\u0304\u0305" +
                "\u0f75",
            false,
            null,
        ),
        BackendCase(
            true,
            "aa\u0645\u200c\u062e\u0300\u0301\u0302\u0303\u0304\u0301\u0301\u0378" +
                "\u2028\ufdd0\u0301\u0301\u0f75\ud83d\ude00\ufffd\u000a\u000a\ud800" +
                "\u200ca\u030a\u1100\u1161\u11a8\u2764\ufe0f\ue000\ufffd\ufb00\u0915" +
                "\u094d\u200d\u0937  \u1100\u1161\u11a8\u00e9\u2764\ufe0f  \u0344\u200c" +
                "\u0378\u2800\u0f73\ue000 \u0f75\ue000a\u030ae\u0301\u0302\u1100\u1161" +
                "\u11a8\u0009\uac00\u000a\u000a",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u01c5\u0f73\u2764\ufe0f  \u0378b\ud83d\ude00\u000d\u0009\u2764\ufe0f" +
                "\u0000\u00e9\u0f73\u000a\u000a\u0f75\ud800  \u000da\u030a\u000a\u000a" +
                "\u000a\u000a\u0300\u0301\u0302\u0303\u0304\u0305\u2028\u0f73\u0f73",
            false,
            null,
        ),
        BackendCase(
            true,
            "\ue000\u200c",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ud83d\udc68\u200d\ud83d\udc69\u00e9\u0300\u0301\u0302\u0303\u0304" +
                "\u0305\u01c5\u1e9b\u0323b\u000a\u000a\ufffda\u030a\u0f73\u2028",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305\u00e9\u000a\u0301\u0301\u0f81" +
                "\u1e9b\u0323\u0f75\u0301\u0378\u0300\u0301\u0302\u0303\u0304\u0305" +
                "\u000a\u000a\u000a\u000a\u000a\u2764\ufe0fa\ud83c\udff4\udb40\udc67" +
                "\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u0627" +
                "\ufffd\u0f81\u000d\u000a\uac00\ud83c\udff4\udb40\udc67\udb40\udc62" +
                "\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u0f81\u2800\ufb00" +
                "\u000d\ud800\u0378  b\ufdd0\u1f82\u0627\ue000\u0344\u0378\u0627\u1f82 " +
                "\u000a\u000a\u000a\u000a\u0000\u00e9\u0000  \u00ada\u0f81\u000a\u00e9" +
                "\u000d\u0915\u094d\u200d\u0937\u0645\u200c\u062e\u000d\u0378\u000a" +
                "\u000a\u000a\u000a\u000d\u000a\ue000\ud800",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0344\u0645\u200c\u062e\u212b\u0645\u200c\u062e\u200c\u000d\u000a" +
                "\u2764\ufe0f\ufb00 e\u0301\u0302\ud83d\udc68\u200d\ud83d\udc69\u0f81" +
                "\u0000\u0378 \u0300\u0301\u0302\u0303\u0304a\u030a\ud83d\ude00\uac00" +
                "\u200c\u212b\u2800\u000a\u000a\u000a\u000a\u000d\u1100\u1161\u11a8" +
                "\u01c5\u1100\u1161\u11a8\ufb00e\u0301\u0302\ud83d\udc68\u200d\ud83d" +
                "\udc69\u000a\u000a\u000a\u000a\ufb00\u0915\u094d\u200d\u0937a\u030a" +
                "\ufdd0\u000d\u01c5  \u000a\u200c\u200c",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u0009\ud800e\u0301\u0302\u000d\u000a\u0f81\u0301\u0301\u2764\ufe0f",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u01c5",
            true,
            "\u01c5",
        ),
        BackendCase(
            false,
            "Zb\u2764\ufe0f\u200c",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0627\ufb00\u0009\u0627\u00e9\u0378\ufffd\u200d\u2764\ufe0f\u0645" +
                "\u200c\u062e\ufb00\u0301\u0301",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ud83d\udc68\u200d\ud83d\udc69\u2800Z\u0378\u0000\u0645\u200c\u062e" +
                "\u2028\u1f82\u0000\u2028\u0645\u200c\u062e\u1e9b\u0323a\u01c5\ufdd0" +
                "\u0645\u200c\u062e\ud800\u0301\u0301\u2028e\u0301\u0302\u2028 \uac00" +
                "\u0f75\u0f81\u00ad\u1f82\u1e9b\u0323\u1100\u1161\u11a8\u00ad\ufdd0b  " +
                "\u0915\u094d\u200d\u0937\u0300\u0301\u0302\u0303\u0304\u0305  \u0009" +
                "\u000ae\u0301\u000d\u0300\u0301\u0302\u0303\u0304\u0f81\u1e9b\u0323" +
                "\u0300\u0301\u0302\u0303\u0304\u0000a\u000a\u000a\u000a\u000a\ud800" +
                "\u200c\u0f73\u0300\u0301\u0302\u0303\u0304\u0305\u2028\ufdd0\u000a" +
                "\u000a\u000a\u000a\u0344",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u1f82\u0627",
            true,
            "\u1f82\u0627",
        ),
        BackendCase(
            false,
            "\u0009\u2764\ufe0f\u0344\u0f75",
            false,
            null,
        ),
        BackendCase(
            true,
            " \u000a\u000a\uac00\u1100\u1161\u11a8\ufffd\u0915\u094d\u200d\u0937" +
                "\u1f82a\u030a",
            true,
            "\uac00\uac01\ufffd\u0915\u094d\u200d\u0937\u1f82\u00e5",
        ),
        BackendCase(
            false,
            "\ue000\u200ca\u030a\u0301\u0301",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0f75\u00e9",
            true,
            "\u0f71\u0f74\u00e9",
        ),
        BackendCase(
            false,
            "\ud800a\u030a\u0000",
            false,
            null,
        ),
        BackendCase(
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\ud83d\udc68\u200d\ud83d\udc69",
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\ud83d\udc68\u200d\ud83d\udc69",
        ),
        BackendCase(
            false,
            "\u1f82\u1f82\u0000\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65" +
                "\udb40\udc6e\udb40\udc67\udb40\udc7f",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0627\u1100\u1161\u11a8\ufdd0  \u0009\u200d",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1100\u1161\u11a8\u0627\u212b\u0009\ud83d\udc68\u200d\ud83d\udc69" +
                "\uac00\u000d\u000ae\u0301\u0302\ufb00\ufffd\u1e9b\u0323\u200d\u000a" +
                "\u000a\u000a\u000a\u000ae\u0301\u000d\u2764\ufe0fa\u030a\u0915\u094d" +
                "\u200d\u0937\u0378\u000d\u000aa\u000a\ufdd0\u0301\u01c5\ufdd0\u2800a" +
                "\u030a\ufffd\u0344\u212b\ue000\u0301\u000a\u0f73\u2028\u0301\u0000b" +
                "\u0f73\u0300\u0301\u0302\u0303\u0304\u0000\u000a\u000a\u000a\u000a",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u0300\u0301\u0302\u0303\u0304\u0305\u0300\u0301\u0302\u0303\u0304" +
                "\u0305\u000a\u0300\u0301\u0302\u0303\u0304\u0305  \u0301\u0301\u2764" +
                "\ufe0f\u1100\u1161\u11a8\u1100\u1161\u11a8\u1f82\u0300\u0301\u0302" +
                "\u0303\u0304\ud83d\ude00a\u0000\u000d\u000a\ud83d\udc68\u200d\ud83d" +
                "\udc69\u000a\u000a\u000a\u000a\ud83d\udc68\u200d\ud83d\udc69\u0f75" +
                "\u1100\u1161\u11a8\u0645\u200c\u062e\u0300\u0301\u0302\u0303\u0304" +
                "\u0305\uac00\ue000\u000a\ud83d\ude00\u0300\u0301\u0302\u0303\u0304  " +
                "\u0645\u200c\u062e\u0f73\u000a\u0378\u0301\u0301\ud83d\ude00\u01c5" +
                "\u00e9\u00ad \u0301\u0301\uac00\ue000\u2800",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305\u0301\u0301a\u0915\u094d\u200d" +
                "\u0937\u0915\u094d\u200d\u0937\ud83d\ude00",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1e9b\u0323\ud83d\udc68\u200d\ud83d\udc69\u212b\u0300\u0301\u0302" +
                "\u0303\u0304\u0305\ufb00\u1e9b\u0323\u1f82\u0f81\u0f75\ud83d\ude00",
            false,
            null,
        ),
        BackendCase(
            true,
            "e\u0301\u0302\u0000\uac00\u2028\u0344\u0301\u0301e\u0301\u0300\u0301" +
                "\u0302\u0303\u0304\u0305\u000a\ufb00\u1f82b\ufffd\u000d\u000a\u0301" +
                "\u0300\u0301\u0302\u0303\u0304\u0305 \u2028\u0344\uac00\u0301\u0301" +
                "\u0f75\u0344\u000a\u000a\u000a\u000a\u0f75\u2028\u0915\u094d\u200d" +
                "\u0937\u01c5e\u0301\u0302\ud800\ue000",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u000d\u000a\u0000\ufffdb\ud800  \uac00\ufdd0\u000d\u000a\ud83c\udff4" +
                "\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40" +
                "\udc7f\u0301\u0301\ud800",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u2028\u1f82\u0645\u200c\u062e\u2028\u0300\u0301\u0302\u0303\u0304 " +
                "\u1e9b\u0323\u0f75\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65" +
                "\udb40\udc6e\udb40\udc67\udb40\udc7f  \ufffd  ba\u030a\u0009\u0f73" +
                "\u1100\u1161\u11a8\u200d\ufdd0\u000d\u0378\u0915\u094d\u200d\u0937" +
                "\u1f82\u01c5\u0301\u0301\uac00Z\u0300\u0301\u0302\u0303\u0304\u0645" +
                "\u200c\u062e\ud83d\udc68\u200d\ud83d\udc69\u000d\u000a\u1f82\ud83c" +
                "\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67" +
                "\udb40\udc7f\u000d\ue000e\u0301\u0302be\u0301\ufb00aa\u030a\u0378" +
                "\u0300\u0301\u0302\u0303\u0304\u000aa\ud800\u0000e\u0301\u00ad\ud83c" +
                "\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67" +
                "\udb40\udc7f\ufffd\u1e9b\u0323\u0f75\u1100\u1161\u11a8\u0f75\u2800" +
                "\u01c5\u000a\u000a\u000a\u000a \u0f75",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u01c5Z\u000a\u000a\u000a\u000a\ud83d\udc68\u200d\ud83d\udc69\u0344" +
                "\u1f82",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305\uac00\u0915\u094d\u200d\u0937",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ud800\ud83d\ude00b ",
            false,
            null,
        ),
        BackendCase(
            true,
            "\uac00\u000ab  b\u01c5be\u0301\u0009\u212b\ud83d\ude00\u1e9b\u0323",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u000da\ud800\u0f73\u0f73Z\u0344\u0301\u0301\ud83c\udff4\udb40\udc67" +
                "\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u000d" +
                "\u000a\u2800\u00e9\u0f81\u1f82Z\u0f75\u0f81\u2028a\ufdd0\u0301\u0301" +
                "\u0000\u2028\ud800\u00ad\ufdd0e\u0301\ufffd\u212b\u2764\ufe0f\u0627e" +
                "\u0301\u0302\u000d\u000a\u1100\u1161\u11a8\u0300\u0301\u0302\u0303" +
                "\u0304\ufb00\u2028Ze\u0301\u0009\u1e9b\u0323\u000a\u000a\u000a\u000a" +
                "\uac00e\u0301\u0300\u0301\u0302\u0303\u0304\u2800",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1e9b\u0323",
            true,
            "\u1e9b\u0323",
        ),
        BackendCase(
            true,
            "\u000d\u000d\u000a\u0300\u0301\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u212b\ud83d\udc68\u200d\ud83d\udc69",
            true,
            "\u00c5\ud83d\udc68\u200d\ud83d\udc69",
        ),
        BackendCase(
            true,
            "\u000d\u000a",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u0627",
            true,
            "\u0627",
        ),
        BackendCase(
            true,
            "e\u0301\u0302",
            true,
            "\u00e9\u0302",
        ),
        BackendCase(
            true,
            "\u200c",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f",
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f",
        ),
        BackendCase(
            true,
            "\u0f73\u1e9b\u0323",
            true,
            "\u0f71\u0f72\u1e9b\u0323",
        ),
        BackendCase(
            false,
            "\u000a\u000a\u0915\u094d\u200d\u0937\u000a\u000a",
            true,
            "\u0915\u094d\u200d\u0937",
        ),
        BackendCase(
            false,
            "  \ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u212b",
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u00c5",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u200d\u0300\u0301\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0f81\u1e9b\u0323",
            true,
            "\u0f71\u0f80\u1e9b\u0323",
        ),
        BackendCase(
            false,
            "\u0645\u200c\u062e",
            true,
            "\u0645\u200c\u062e",
        ),
        BackendCase(
            true,
            "\u0627\u0645\u200c\u062e  ",
            true,
            "\u0627\u0645\u200c\u062e",
        ),
        BackendCase(
            false,
            " ",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1100\u1161\u11a8",
            true,
            "\uac01",
        ),
        BackendCase(
            false,
            "\uac00\u0f81\u0f75",
            false,
            null,
        ),
        BackendCase(
            true,
            "a\uac00\u0344\u0f81e\u0301",
            true,
            "a\uac00\u0f71\u0f80\u0308\u0301\u00e9",
        ),
        BackendCase(
            false,
            "  ",
            true,
            "",
        ),
        BackendCase(
            true,
            "  ",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u200da\u030a  \u0301\u0344",
            false,
            null,
        ),
        BackendCase(
            false,
            "Z\u0915\u094d\u200d\u0937\u00e9",
            true,
            "Z\u0915\u094d\u200d\u0937\u00e9",
        ),
        BackendCase(
            false,
            "\u0f81Z",
            true,
            "\u0f71\u0f80Z",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\ufb00\u0f75",
            true,
            "\ufb00\u0f71\u0f74",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\ud83d\udc68\u200d\ud83d\udc69\u1e9b\u0323\u0344\u0344",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u0344\u0915\u094d\u200d\u0937",
            true,
            "\u0308\u0301\u0915\u094d\u200d\u0937",
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305\u0300\u0301\u0302\u0303\u0304" +
                "\u0305",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ufb00",
            true,
            "\ufb00",
        ),
        BackendCase(
            true,
            "b\u01c5\u1100\u1161\u11a8\u1e9b\u0323",
            true,
            "b\u01c5\uac01\u1e9b\u0323",
        ),
        BackendCase(
            false,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u0301\u0344\u2028\u000a\u000a",
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u0301\u0308\u0301",
        ),
        BackendCase(
            true,
            "\uac00",
            true,
            "\uac00",
        ),
        BackendCase(
            true,
            "\u0f73  ",
            true,
            "\u0f71\u0f72",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "b",
            true,
            "b",
        ),
        BackendCase(
            false,
            " ",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u0645\u200c\u062e\ufb00 \u01c5",
            true,
            "\u0645\u200c\u062e\ufb00 \u01c5",
        ),
        BackendCase(
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u1100\u1161\u11a8\u0378\u0301\u0301\u0344",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u000aZ\u0915\u094d\u200d\u0937\u0645\u200c\u062e",
            true,
            "Z\u0915\u094d\u200d\u0937\u0645\u200c\u062e",
        ),
        BackendCase(
            false,
            "\u0627\uac00\u0f75",
            true,
            "\u0627\uac00\u0f71\u0f74",
        ),
        BackendCase(
            false,
            "e\u0301\u0302",
            true,
            "\u00e9\u0302",
        ),
        BackendCase(
            true,
            "\u000d",
            true,
            "",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u01c5e\u0301 e\u0301\u0302",
            true,
            "\u01c5\u00e9 \u00e9\u0302",
        ),
        BackendCase(
            true,
            "\u1e9b\u0323e\u0301",
            true,
            "\u1e9b\u0323\u00e9",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u2028\u1100\u1161\u11a8\u000d",
            true,
            "\uac01",
        ),
        BackendCase(
            false,
            "a\u01c5\u212b",
            true,
            "a\u01c5\u00c5",
        ),
        BackendCase(
            false,
            "\u00e9 \u0301",
            true,
            "\u00e9 \u0301",
        ),
        BackendCase(
            false,
            "a\u030a",
            true,
            "\u00e5",
        ),
        BackendCase(
            false,
            "\ud83d\ude00 ",
            true,
            "\ud83d\ude00",
        ),
        BackendCase(
            true,
            "\u0645\u200c\u062e\u0f81",
            true,
            "\u0645\u200c\u062e\u0f71\u0f80",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u000d\u000a",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u1e9b\u0323",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u000d\u0009e\u0301",
            true,
            "\u00e9",
        ),
        BackendCase(
            false,
            "\u1100\u1161\u11a8\ufffd\u01c5\ufffd",
            true,
            "\uac01\ufffd\u01c5\ufffd",
        ),
        BackendCase(
            false,
            "\u0344",
            true,
            "\u0308\u0301",
        ),
        BackendCase(
            true,
            "\u0378\u0301",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u2028\u01c5",
            true,
            "\u01c5",
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305\u212ba\u030aa\u030a",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u000de\u0301",
            true,
            "\u00e9",
        ),
        BackendCase(
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u0301\ufffd\ud83d\udc68\u200d\ud83d\udc69",
            true,
            "\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40" +
                "\udc67\udb40\udc7f\u0301\ufffd\ud83d\udc68\u200d\ud83d\udc69",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u000d\u000a\u0f81  \u000a\u000ae\u0301\u0302\u1100\u1161\u11a8\u01c5" +
                "\u0301",
            true,
            "\u0f71\u0f80  \u000a\u000a\u00e9\u0302\uac01\u01c5\u0301",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u000a\u000a\u000a\u000a\uac00\ud83d\udc68\u200d\ud83d\udc69",
            true,
            "\uac00\ud83d\udc68\u200d\ud83d\udc69",
        ),
        BackendCase(
            false,
            "\u0915\u094d\u200d\u0937 e\u0301\u0302",
            true,
            "\u0915\u094d\u200d\u0937 \u00e9\u0302",
        ),
        BackendCase(
            true,
            "\ufb00\u0f73",
            true,
            "\ufb00\u0f71\u0f72",
        ),
        BackendCase(
            false,
            "\u00e9\u00e9\u0301\u00e9\u0378\u0f81\uac00a",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0300\u0301\u0302\u0303\u0304\u0305",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0009\u0627",
            true,
            "\u0627",
        ),
        BackendCase(
            true,
            "\u2028\u0301\u0378",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u000a\u000d\u000aZ\u000a\u000a\u000a\u000ab\u0300\u0301\u0302\u0303" +
                "\u0304Z",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0344",
            true,
            "\u0308\u0301",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u212b\u1f82",
            true,
            "\u00c5\u1f82",
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305\u0300\u0301\u0302\u0303\u0304" +
                "\u01c5",
            false,
            null,
        ),
        BackendCase(
            false,
            "a\u030a",
            true,
            "\u00e5",
        ),
        BackendCase(
            true,
            "\u0378\u00e9",
            false,
            null,
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u200c",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\ud83d\ude00\u01c5aZ",
            true,
            "\ud83d\ude00\u01c5aZ",
        ),
        BackendCase(
            true,
            "\uac00a\u1f82\ufb00\u0300\u0301\u0302\u0303\u0304\u0305\u2764\ufe0f" +
                "\u0645\u200c\u062e\u2764\ufe0f\u2764\ufe0f\u000d\u000a",
            false,
            null,
        ),
        BackendCase(
            true,
            "\ufffd\u0645\u200c\u062e\u1f82\ud83c\udff4\udb40\udc67\udb40\udc62" +
                "\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f",
            true,
            "\ufffd\u0645\u200c\u062e\u1f82\ud83c\udff4\udb40\udc67\udb40\udc62" +
                "\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f",
        ),
        BackendCase(
            true,
            "e\u0301\u0302\u200d\u01c5\u0301\u0301\u212b",
            false,
            null,
        ),
        BackendCase(
            false,
            "a\ud83d\ude00e\u0301\u0302",
            true,
            "a\ud83d\ude00\u00e9\u0302",
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305\u0915\u094d\u200d\u0937\u000a" +
                "\u000a\u0915\u094d\u200d\u0937",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u1e9b\u0323",
            true,
            "\u1e9b\u0323",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u0009\u000a\u000a",
            true,
            "",
        ),
        BackendCase(
            false,
            "\uac00\uac00\u1e9b\u0323\u2028",
            true,
            "\uac00\uac00\u1e9b\u0323",
        ),
        BackendCase(
            false,
            "\u212b",
            true,
            "\u00c5",
        ),
        BackendCase(
            false,
            "\u2028",
            true,
            "",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u1f82  ",
            true,
            "\u1f82",
        ),
        BackendCase(
            false,
            "\u000a\u000a",
            true,
            "",
        ),
        BackendCase(
            true,
            "  ",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u000a\u000a\u000a\u000a\u0301\u0301  \u0300\u0301\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "  \u1100\u1161\u11a8\u01c5\u200d",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0301\u200d\u0627\u0f81",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u000a\u01c5\u0300\u0301\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u000a\u000a\u000a\u000ae\u0301a ",
            true,
            "\u00e9a",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u0378\u1100\u1161\u11a8",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u200c\u0378\u0f81",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0301\u0301 ",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ufffd\u0f75\u00e9\u1100\u1161\u11a8\u2764\ufe0f  \u200c \ud83d\ude00e" +
                "\u0301\ud83c\udff4\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e" +
                "\udb40\udc67\udb40\udc7f\u0300\u0301\u0302\u0303\u0304\u0305\u1100" +
                "\u1161\u11a8",
            false,
            null,
        ),
        BackendCase(
            true,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\ufb00\u0300\u0301\u0302\u0303\u0304\u0305",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0301",
            true,
            "\u0301",
        ),
        BackendCase(
            false,
            "\u0301\u0344",
            true,
            "\u0301\u0308\u0301",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "  \u000a\u0f81",
            true,
            "\u0f71\u0f80",
        ),
        BackendCase(
            false,
            "\u1100\u1161\u11a8\u00e9\u0f81\u000d\u000a",
            true,
            "\uac01\u00e9\u0f71\u0f80",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u01c5",
            true,
            "\u01c5",
        ),
        BackendCase(
            true,
            "\ufb00\ud83d\ude00\u1100\u1161\u11a8",
            true,
            "\ufb00\ud83d\ude00\uac01",
        ),
        BackendCase(
            true,
            "\u1e9b\u0323\u0300\u0301\u0302\u0303\u0304\u0305",
            false,
            null,
        ),
        BackendCase(
            false,
            "b",
            true,
            "b",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\ud83d\ude00",
            true,
            "\ud83d\ude00",
        ),
        BackendCase(
            true,
            "a\u030a\u2764\ufe0f",
            true,
            "\u00e5\u2764\ufe0f",
        ),
        BackendCase(
            true,
            "\ud83d\udc68\u200d\ud83d\udc69e\u0301\ud83c\udff4\udb40\udc67\udb40" +
                "\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\ufb00\u200c" +
                "\u0300\u0301\u0302\u0303\u0304\u0305\u000a\u0f75\u1100\u1161\u11a8e" +
                "\u0301\u0302\u0627\u0300\u0301\u0302\u0303\u0304\u0305",
            false,
            null,
        ),
        BackendCase(
            true,
            "  a",
            true,
            "a",
        ),
        BackendCase(
            true,
            "\u0300\u0301\u0302\u0303\u0304\u0305Z\u01c5\u0915\u094d\u200d\u0937",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u01c5\u1100\u1161\u11a8\u0627\u000a\u000a\u000a\u000a",
            true,
            "\u01c5\uac01\u0627",
        ),
        BackendCase(
            false,
            "\u2028\u0009\u01c5\u0344\u0915\u094d\u200d\u0937",
            true,
            "\u01c5\u0308\u0301\u0915\u094d\u200d\u0937",
        ),
        BackendCase(
            true,
            "\ud83d\udc68\u200d\ud83d\udc69aZ\u0f75\u00e9\u0301",
            true,
            "\ud83d\udc68\u200d\ud83d\udc69aZ\u0f71\u0f74\u00e9\u0301",
        ),
        BackendCase(
            false,
            "\u0f75",
            true,
            "\u0f71\u0f74",
        ),
        BackendCase(
            true,
            "a\u030a\u212b\uac00\u1100\u1161\u11a8\u200c\u0627e\u0301\u000d\u000a" +
                "\u000a\u000a\u000a",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u01c5\u200d",
            false,
            null,
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "\u200d\u1100\u1161\u11a8\u0300\u0301\u0302\u0303\u0304 \u1f82\u1f82" +
                "\u212be\u0301be\u0301\u0302\ud83d\udc68\u200d\ud83d\udc69",
            false,
            null,
        ),
        BackendCase(
            true,
            " b\u1e9b\u0323\u200d",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0f81\u000a\u000a\u000a\u000a\u000a\u000a  \u2764\ufe0f\ud83c\udff4" +
                "\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40" +
                "\udc7f\u000d\u000ab\u0627",
            true,
            "\u0f71\u0f80\u000a\u000a  \u2764\ufe0f\ud83c\udff4\udb40\udc67\udb40" +
                "\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40\udc7f\u000ab\u0627",
        ),
        BackendCase(
            false,
            "\u1f82Z\u0344",
            true,
            "\u1f82Z\u0308\u0301",
        ),
        BackendCase(
            true,
            "  \u0301\u0301\uac00a",
            false,
            null,
        ),
        BackendCase(
            true,
            "Z\u212b\u1f82\u200d\ufffd  \uac00\ufffd\u200d",
            false,
            null,
        ),
        BackendCase(
            false,
            "a\ud83d\udc68\u200d\ud83d\udc69",
            true,
            "a\ud83d\udc68\u200d\ud83d\udc69",
        ),
        BackendCase(
            true,
            "\ufb00",
            true,
            "\ufb00",
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            true,
            "\u0f75\u0627\u2764\ufe0f",
            true,
            "\u0f71\u0f74\u0627\u2764\ufe0f",
        ),
        BackendCase(
            false,
            "\u0301\u0301",
            false,
            null,
        ),
        BackendCase(
            false,
            "",
            true,
            "",
        ),
        BackendCase(
            false,
            "Z",
            true,
            "Z",
        ),
        BackendCase(
            false,
            "\u000d\u000a\u000a\u000a\u0301\u0301\u00e9\u0344\u0f73\ud83c\udff4" +
                "\udb40\udc67\udb40\udc62\udb40\udc65\udb40\udc6e\udb40\udc67\udb40" +
                "\udc7f",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0301\u0301a\u030a\uac00\u0301",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u200dZ\u000a\u000a\u000a\u000a\u2764\ufe0f",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u000a\u200d",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u000a\u000a\u000a\u000a\u000a\u0378",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0301\u0301",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0301\u0301",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u1f82\u212b\ufb00\u0300\u0301\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ud83d\ude00\u200c\u1100\u1161\u11a8",
            false,
            null,
        ),
        BackendCase(
            true,
            "\ud83d\ude00a\u0378\u1100\u1161\u11a8",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0915\u094d\u200d\u0937\u200c\u000a\u000a\u0300\u0301\u0302\u0303" +
                "\u0304\u0305\u000a\u0301\u0301\ud83d\ude00",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u200c\u200c",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u000d\u000a\u0378\u01c5Z",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u00e9\u1100\u1161\u11a8\u0627\u0300\u0301\u0302\u0303\u0304\u0305" +
                "\u000d",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u200c\u000a\u000a\u000a\u000a  ",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1100\u1161\u11a8\u01c5\u200d",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u0627\u0344\u000a\u000a\u000a\u000a\u0301\u0301",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u0300\u0301\u0302\u0303\u0304\u0305\uac00\u01c5\u000a",
            false,
            null,
        ),
        BackendCase(
            false,
            "\ud83d\ude00\ud83d\udc68\u200d\ud83d\udc69\u0300\u0301\u0302\u0303" +
                "\u0304\u0305  \u0301\u0301\uac00",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u000a\uac00a\u01c5\u0300\u0301\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u000a\u000a\u000a\u000a\u0301\u0301\u2764\ufe0f\u0f81",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u2764\ufe0f\u0300\u0301\u0302\u0303\u0304",
            false,
            null,
        ),
        BackendCase(
            true,
            "\u000d\u000ae\u0301\u0302\u000a\u000a\u200d",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1100\u1161\u11a8  \u01c5\u200cZ",
            false,
            null,
        ),
        BackendCase(
            false,
            "\u1f82\u0301\u0301\ufffd",
            false,
            null,
        ),
        BackendCase(
            false,
            "e\u0301\u0302\u200c\u0300\u0301\u0302\u0303\u0304\u0305\u0f81a",
            false,
            null,
        ),
    )
}
