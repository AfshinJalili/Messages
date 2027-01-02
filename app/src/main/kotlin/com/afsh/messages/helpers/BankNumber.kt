package com.afsh.messages.helpers

import com.afsh.messages.helpers.BankMove.DEPOSIT
import com.afsh.messages.helpers.BankMove.WITHDRAWAL

/** An account or card number as a bank's SMS writes it. */
internal class BankNumber(
    /** Where its digits are in the text, so that they are not read as an amount. */
    val range: IntRange,
    /** The digits that are known: all, or those after the last hidden one. */
    val digits: String,
    val isCard: Boolean,
    private val side: BankMove?,
) {
    /** "انتقال به کارت 1234" takes money out, so that card is someone else's; so is "از کارت 1234" on a deposit. */
    fun mayBeOwn(move: BankMove) = side == null || side == move
}

private const val CARD = "کارت"
private const val KNOWN_DIGITS = 4
private const val LUHN_BASE = 10

private val LABELLED = Regex(
    "((?:(?:از|به)\\s+)?(?:(?<!صورت[ \u200C]?)حساب|سپرده|$CARD)|برداشت\\s+از|" +
        "واریز[^\\n:]{0,20}\\s*(?:\\d+/\\d+\\s+)?به|(?:^|\\n)\\s*(?:از|به))" +
        "\\s*(?:شماره)?\\s*[:：]?\\s*((?:[\\d*xX.\\-]*[*xX.\\-])?\\d{4,}(?:[.\\-]\\d+)*)(?![\\d/,])",
)

/**
 * Alone on its line, or after "برداشت:" when its dashes tell it from an amount;
 * dotted, dashed or whole, not a date.
 */
private val BARE = Regex(
    "(?m)^\\s*(?:(?:برداشت|واریز)\\s*:\\s*(?=\\d+-\\d))?(?!\\d{2,4}[.-]\\d{1,2}[.-]\\d{1,2}\\s*$)" +
        "(\\d[\\d.]{7,24}\\d|\\d{2,}(?:-\\d+){2,}|\\d{3}/\\d{6,})\\s*$",
)
private val HIDDEN_DIGIT = Regex("[*xX]")
private val WHOLE_CARD = Regex("[456]\\d{15}")

/** Every account and card number in [text], or, when [bare] ones count too, the one on a line of its own. */
internal fun bankNumbers(text: String, bare: Boolean): List<BankNumber> {
    val labelled = LABELLED.findAll(text).map { match ->
        bankNumber(checkNotNull(match.groups[2]), label = match.groupValues[1].trim())
    }.toList()
    if (labelled.isNotEmpty() || !bare) return labelled
    return listOfNotNull(BARE.find(text)?.groups?.get(1)?.let { bankNumber(it, label = "") })
}

private fun bankNumber(written: MatchGroup, label: String): BankNumber {
    val shown = written.value.split(HIDDEN_DIGIT).last().takeIf { it.length >= KNOWN_DIGITS } ?: written.value
    return BankNumber(
        range = written.range,
        digits = shown.filter { it.isDigit() },
        isCard = label.endsWith(CARD) || isWholeCard(written.value),
        side = when {
            label.startsWith("از") -> WITHDRAWAL
            label.startsWith("به") -> DEPOSIT
            else -> null
        },
    )
}

/** Sixteen digits that add up as a card's do; some banks' account numbers are as long. */
private fun isWholeCard(number: String): Boolean {
    if (!WHOLE_CARD.matches(number)) return false
    val sum = number.map { it.digitToInt() }.mapIndexed { index, digit ->
        val weighted = if (index % 2 == 0) digit * 2 else digit
        weighted / LUHN_BASE + weighted % LUHN_BASE
    }.sum()
    return sum % LUHN_BASE == 0
}
