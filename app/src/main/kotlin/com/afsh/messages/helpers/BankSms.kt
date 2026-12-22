package com.afsh.messages.helpers

import com.afsh.messages.extensions.extractOtpCode

enum class BankMove { DEPOSIT, WITHDRAWAL }

/** What a bank's SMS says happened to an account. Amounts are in rials, as banks write them. */
data class BankTransaction(
    val move: BankMove,
    val amount: Long,
    /** What was left, when the bank says. */
    val balance: Long?,
    /** The last digits of the account or card it names, or empty. */
    val account: String,
)

private const val RIALS_PER_TOMAN = 10L
private const val ACCOUNT_TAIL = 4

/** At least four digits, grouped or not: an amount, never a day or a branch code. */
private const val AMOUNT = "\\d{1,3}(?:[,٬،]\\d{3})+|\\d{4,12}"
private const val SIGNED_AMOUNT = "[+-]?\\s*(?:$AMOUNT)\\s*[+-]?"
private const val OUT = "برداشت|خرید|کارمزد|انتقال\\s+از|پرداخت|کسر"
private const val IN = "واریز|انتقال\\s+به|سود|نشست"
private const val UNIT = "ریال|تومان"

private val BALANCE = Regex("(?:مانده|موجودی)[^\\d\\n]{0,24}($AMOUNT)\\s*($UNIT)?")
private val WORD_THEN_AMOUNT = Regex("($OUT|$IN)[^\\d\\n+-]{0,30}($SIGNED_AMOUNT)\\s*($UNIT)?")
private val AMOUNT_THEN_WORD = Regex("($AMOUNT)\\s*($UNIT)[^\\d\\n]{0,40}?($OUT|$IN)")
private val SIGNED_LINE = Regex("(?m)^\\s*(?:([+-])\\s*($AMOUNT)|($AMOUNT)\\s*([+-]))\\s*($UNIT)?\\s*$")
private val ACCOUNT = Regex("(?:حساب|سپرده|کارت|(?:^|\\n)\\s*(?:از|به))\\s*(?:شماره)?\\s*[:：]?\\s*([\\d*.\\-xX]*\\d{4,})")
private val WITHDRAWAL_WORD = Regex(OUT)

/**
 * Reads a bank's transaction SMS, or returns null for anything else. It counts as one only with a balance or an
 * account in it, so "خرید ۵۰۰٬۰۰۰ تومان تخفیف" is not a purchase; a one-time password is not one either.
 */
fun parseBankSms(body: String): BankTransaction? {
    val text = body.latinDigits()
    val balance = BALANCE.find(text)
    val account = ACCOUNT.find(text)?.groupValues?.get(1)?.filter { it.isDigit() }.orEmpty().takeLast(ACCOUNT_TAIL)
    if (balance == null && account.isEmpty()) return null
    if (body.extractOtpCode() != null) return null
    // The balance's own number must not read as the amount.
    val rest = if (balance == null) text else text.removeRange(balance.range)
    val (move, amount) = readMove(rest) ?: return null
    return BankTransaction(move, amount, balance?.let { rials(it.groupValues[1], it.groupValues[2]) }, account)
}

private fun readMove(text: String): Pair<BankMove, Long>? {
    WORD_THEN_AMOUNT.find(text)?.let { return moveOf(it.groupValues[1]) to rials(it.groupValues[2], it.groupValues[3]) }
    AMOUNT_THEN_WORD.find(text)?.let { return moveOf(it.groupValues[3]) to rials(it.groupValues[1], it.groupValues[2]) }
    val line = SIGNED_LINE.find(text)?.groupValues ?: return null
    val (_, before, first, second, after, unit) = line
    return (if (before + after == "-") BankMove.WITHDRAWAL else BankMove.DEPOSIT) to rials(first + second, unit)
}

private operator fun <T> List<T>.component6() = this[5]

private fun moveOf(word: String) = if (WITHDRAWAL_WORD.matches(word)) BankMove.WITHDRAWAL else BankMove.DEPOSIT

private fun rials(amount: String, unit: String): Long =
    amount.filter { it.isDigit() }.toLong() * (if (unit == "تومان") RIALS_PER_TOMAN else 1)

/** Rials as people say them: whole tomans. */
fun rialsToToman(rials: Long): Long = rials / RIALS_PER_TOMAN

/** Persian and Arabic digits as 0-9; the rest stays, at the same place. */
internal fun String.latinDigits(): String = buildString(length) {
    for (c in this@latinDigits) append(if (c.isDigit()) '0' + Character.digit(c, DECIMAL) else c)
}

private const val DECIMAL = 10

/** One account as its SMS tell it: the newest known balance and what moved, newest first. */
data class BankAccount(
    val threadId: Long,
    val bank: String,
    val account: String,
    val balance: Long?,
    val entries: List<BankEntry>,
)

data class BankEntry(val millis: Long, val transaction: BankTransaction, val messageId: Long = 0)

/** Groups dated transactions ([Triple]s of thread, bank name and entry) into accounts, the most recently used first. */
fun bankAccounts(entries: List<Triple<Long, String, BankEntry>>): List<BankAccount> = entries
    .groupBy { (thread, _, entry) -> thread to entry.transaction.account }
    .map { (key, group) ->
        val newest = group.map { it.third }.sortedByDescending { it.millis }
        BankAccount(
            threadId = key.first,
            bank = group.first().second,
            account = key.second,
            balance = newest.firstNotNullOfOrNull { it.transaction.balance },
            entries = newest,
        )
    }
    .sortedByDescending { it.entries.first().millis }
