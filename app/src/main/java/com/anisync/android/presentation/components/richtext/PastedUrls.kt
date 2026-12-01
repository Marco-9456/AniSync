package com.anisync.android.presentation.components.richtext

import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * Pasted links read the way they look in a browser: `…/440/%E5%B0%91%E5%A5%B3…` becomes
 * `…/440/少女…`. A port of the website's paste handler (29/11/2026), which leaves code, a `webm(…)`
 * and every byte below 0x80 alone, and keeps invisible and control characters encoded so a link
 * cannot hide anything.
 */
internal object PastedUrls {

    private val TOKENS = Regex(
        """^ {0,3}(`{3,})[^\n]*\n[\s\S]*?(?:^ {0,3}\1`*[ \t]*$|(?![\s\S]))""" +
            """|`[^`\n]+`""" +
            """|webm\s?\(h?[A-Za-z0-9\-._~:/?#\[\]@!$&()*+,;=%]+""" +
            """|https?://\S+""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE)
    )
    private val ENCODED = Regex("""(?:%[89A-F][0-9A-F])+""", RegexOption.IGNORE_CASE)
    private val FENCE = Regex("""^ {0,3}`{3,}""", RegexOption.MULTILINE)
    private val WEBM_OPEN = Regex("""webm\s?\($""", RegexOption.IGNORE_CASE)

    /** [pasted] as it should land after [before], or [pasted] itself when nothing changes. */
    fun decodePaste(before: CharSequence, pasted: String): String {
        if (!pasted.contains('%')) return pasted
        // Inside an unclosed code fence everything is code.
        if (FENCE.findAll(before).count() % 2 == 1) return pasted
        val prefix = WEBM_OPEN.find(before.takeLast(8))?.value.orEmpty()
        return decode(prefix + pasted).substring(prefix.length)
    }

    fun decode(text: String): String =
        TOKENS.replace(text) { match ->
            val token = match.value
            if (token.startsWith("http", ignoreCase = true)) ENCODED.replace(token, ::decodeRun) else token
        }

    private fun decodeRun(run: MatchResult): String {
        val bytes = run.value.chunked(3).map { it.substring(1).toInt(16).toByte() }.toByteArray()
        val decoded = try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            return run.value
        }
        return buildString {
            var i = 0
            while (i < decoded.length) {
                val codePoint = decoded.codePointAt(i)
                val char = String(Character.toChars(codePoint))
                if (staysEncoded(codePoint)) {
                    char.toByteArray(StandardCharsets.UTF_8).forEach { append('%').append("%02X".format(it)) }
                } else {
                    append(char)
                }
                i += Character.charCount(codePoint)
            }
        }
    }

    // The characters the website re-encodes: controls, spaces and the invisible formatting ones.
    private fun staysEncoded(cp: Int): Boolean =
        cp <= 0xA0 || cp == 0xAD || cp in 0x600..0x605 || cp == 0x61C || cp == 0x6DD || cp == 0x70F ||
            cp == 0x8E2 || cp == 0x1680 || cp == 0x180E || cp in 0x2000..0x200F || cp in 0x2028..0x202F ||
            cp in 0x205F..0x2064 || cp in 0x2066..0x206F || cp == 0x3000 || cp == 0xFEFF ||
            cp in 0xFFF9..0xFFFB || cp == 0x110BD || cp == 0x110CD || cp in 0x13430..0x13438 ||
            cp in 0x1BCA0..0x1BCA3 || cp in 0x1D173..0x1D17A || cp == 0xE0001 || cp in 0xE0020..0xE007F
}

/** Applies [PastedUrls] to text that arrives in one piece, which typing never does. */
internal object DecodePastedUrlsTransformation : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        for (i in changes.changeCount - 1 downTo 0) {
            val range = changes.getRange(i)
            if (range.length < 2) continue
            val text = asCharSequence()
            val pasted = text.substring(range.min, range.max)
            val decoded = PastedUrls.decodePaste(text.subSequence(0, range.min), pasted)
            if (decoded != pasted) replace(range.min, range.max, decoded)
        }
    }
}
