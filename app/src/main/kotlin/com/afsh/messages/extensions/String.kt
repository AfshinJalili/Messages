package com.afsh.messages.extensions

import com.afsh.commons.extensions.normalizeString

/** Strips accents and other combining marks when the "use simple characters" setting is on. */
fun String.removeDiacriticsIfNeeded(useSimpleCharacters: Boolean): String =
    if (useSimpleCharacters) normalizeString() else this

fun String.getExtensionFromMimeType(): String {
    return when (lowercase()) {
        "image/png" -> ".png"
        "image/apng" -> ".apng"
        "image/webp" -> ".webp"
        "image/svg+xml" -> ".svg"
        "image/gif" -> ".gif"
        else -> ".jpg"
    }
}

fun String.isImageMimeType(): Boolean {
    return lowercase().startsWith("image")
}

fun String.isGifMimeType(): Boolean {
    return lowercase().endsWith("gif")
}

fun String.isVideoMimeType(): Boolean {
    return lowercase().startsWith("video")
}

fun String.isVCardMimeType(): Boolean {
    val lowercase = lowercase()
    return lowercase.endsWith("x-vcard") || lowercase.endsWith("vcard")
}

fun String.isAudioMimeType(): Boolean {
    return lowercase().startsWith("audio")
}

fun String.isCalendarMimeType(): Boolean {
    return lowercase().endsWith("calendar")
}

fun String.isPdfMimeType(): Boolean {
    return lowercase().endsWith("pdf")
}

fun String.isZipMimeType(): Boolean {
    return lowercase().endsWith("zip")
}

fun String.isPlainTextMimeType(): Boolean {
    return lowercase() == "text/plain"
}

/** Words that may stand between the code word and the code: "رمز دوم پویا", "کد فعال‌سازی", "code for Snapp:". */
private const val OTP_FILLER =
    "is|your|code|تایید|تأیید|شما|عبارت|است|از|یکبار|یک|بار|مصرف|پویا|پویای|دوم|اول|ورود|عبور|فعال|سازی|" +
    "فعالسازی|احراز|هویت|امنیتی|عضویت|ثبت|نام|شناسایی|بازیابی|موقت|" +
    "(?:به|برای|در|for|to)[ ‌]+(?:\\p{L}+[ ‌]+){0,3}\\p{L}+(?=\\s*:)"

private val OTP_CODE = Regex(
    """(?<![\p{L}\p{N}_])(?:otp|code|pin|passcode|password|verification|verify|auth|token|رمز|کد|تایید|تأیید)(?![\p{L}\p{N}_])""" +
        """[\s:=\-‌]*(?:(?:$OTP_FILLER)[\s:=\-‌]+)*""" +
        """(\p{Nd}{4,8})(?![\p{L}\p{N}_*]|[.,/：:\-٬٫]\s*\p{N}|\s+(?:or|یا)\s+\p{Nd})""",
    RegexOption.IGNORE_CASE
)

/**
 * The code before its word, as many services write it in English: "G-123456 is your … code", "Use 123456 to sign in".
 */
private val OTP_CODE_FIRST = Regex(
    """(?<![\p{L}\p{N}_.,:/\-])(?:[A-Z]-)?(\p{Nd}{4,8})\s+is\s+your\s+(?:\p{L}+\s+){0,3}""" +
        """(?:otp|code|pin|passcode|password)(?!\p{L})|""" +
        """(?<!\p{L})use\s+(?:[A-Z]-)?(\p{Nd}{4,8})\s+(?:to|as|for)\s+(?:\p{L}+\s+){0,3}""" +
        """(?:sign|log|login|verify|confirm|code|otp|password)(?!\p{L})""",
    RegexOption.IGNORE_CASE
)

/**
 * ponytail: only explicit phrases with a code word; add reported phrasing here rather than
 * guessing from unrelated numbers. Multiple candidates omit the automatic Copy action.
 */
fun String.extractOtpCode(): String? {
    val labelled = OTP_CODE.findAll(this).toList()
    // The same code twice is one code; the pattern that counts repeats stays strict about its own.
    if (labelled.size > 1) return null
    val candidates = labelled.map { it.groupValues[1] } +
        OTP_CODE_FIRST.findAll(this).map { match -> match.groupValues.drop(1).first { it.isNotEmpty() } }
    return candidates.distinct().singleOrNull()
}
