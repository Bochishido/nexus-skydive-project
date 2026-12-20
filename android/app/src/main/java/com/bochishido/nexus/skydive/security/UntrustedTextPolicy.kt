package com.bochishido.nexus.skydive.security

/**
 * Removes Unicode bidirectional formatting controls from untrusted text before
 * it is shown in security-relevant UI or supplied as model context.
 *
 * This deliberately does not remove ZWNJ/ZWJ, which are meaningful shaping
 * characters for scripts including Myanmar.
 */
object UntrustedTextPolicy {
    fun stripBidiFormattingControls(value: String): String = value.filterNot { it.isBidiControl() }

    private fun Char.isBidiControl(): Boolean =
        this == '\u061C' ||
            this == '\u200E' || this == '\u200F' ||
            this in '\u202A'..'\u202E' ||
            this in '\u2066'..'\u2069'
}
