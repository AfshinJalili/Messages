package com.afsh.messages.helpers

import com.afsh.messages.extensions.extractOtpCode

enum class BankMove { DEPOSIT, WITHDRAWAL }

/** What a bank's SMS says happened to an account. Amounts are in rials, as banks write them. */
data class BankTransaction(
    val move: BankMove,
    val amount: Long,
    /** What was left, when the bank says. */
    val balance: Long?,
    /** The digits it writes of the account or card, all or the last few, or empty. */
    val account: String,
) {
    /** What people know an account by. */
    val accountEnding: String get() = account.takeLast(ACCOUNT_TAIL)
}

internal const val RIALS_PER_TOMAN = 10L
private const val ACCOUNT_TAIL = 4

/** At least four digits, grouped or not: an amount, never a day or a branch code. */
private const val AMOUNT = "(?<!\\d)(?:\\d{1,3}(?:[,٬،]\\d{3})+|\\d{4,12})(?!\\d)"
private const val REFUND = "برگشت\\s+(?:برداشت|خرید)"
private const val OUT = "برداشت|خرید|کارمزد|انتقال\\s+از|پرداخت|کسر"
private const val IN = "$REFUND|واریز|انتقال\\s+به|سود|نشست"
private const val UNIT = "ریال|تومان"

/** "باقی مانده" is what is left of a plan or a deadline, not of an account. */
private val BALANCE = Regex(
    "(?<!باقی[ \u200C]?)(?:مانده|موجودی)" +
        "(?:[^\\d\\n]{0,24}($AMOUNT)|\\s*:?\\s*(\\d{1,3})(?=\\s*(?:$UNIT|\\n|$)))\\s*($UNIT)?",
)

/** "برداشت:500,000-", "+7,000,000": the sign says which way it went, whatever the words before it. */
private val SIGNED_LINE = Regex("(?m)^[^\\d\\n+-]{0,40}([+-]\\s*$AMOUNT|$AMOUNT\\s*[+-])\\s*($UNIT)?\\s*$")

/** "120,000 ریال از حساب شما ...": from the account or into it, whatever verb the bank likes. */
private val SENTENCE = Regex("($AMOUNT)\\s*($UNIT)[^\\d\\n]{0,80}?(از|به)\\s+حساب")

/** "برداشت از: <account>", then the amount on a line of its own. */
private val LABELLED_AMOUNT = Regex("مبلغ\\s*:?\\s*($AMOUNT)\\s*($UNIT)?")
private val WORD_THEN_AMOUNT = Regex("($IN|$OUT)[^\\d\\n+-]{0,40}($AMOUNT)\\s*($UNIT)?")
private val AMOUNT_THEN_WORD = Regex("($AMOUNT)\\s*($UNIT)[^\\d\\n]{0,40}?($IN|$OUT)")

private val ACCOUNT = Regex(
    "(?:(?<!صورت[ \u200C]?)حساب|سپرده|کارت|برداشت\\s+از|" +
        "واریز[^\\n:]{0,20}\\s*(?:\\d+/\\d+\\s+)?به|(?:^|\\n)\\s*(?:از|به))" +
        "\\s*(?:شماره)?\\s*[:：]?\\s*([\\d*.\\-xX]*\\d{4,}(?:\\.\\d+)*)(?![\\d/])",
)

/** An account number alone on its line, with nothing to say what it is; "1404.12.03" is a date. */
private val BARE_ACCOUNT = Regex("(?m)^\\s*(?!\\d{4}\\.\\d{1,2}\\.\\d{1,2}\\s*$)(\\d[\\d.]{7,24}\\d)\\s*$")

/** Accounts in euros and dollars: their amounts are not rials. */
private val FOREIGN_CURRENCY = Regex("ارز\\s*:")
private val OWN_ACCOUNT = Regex("(?:از|به)\\s+حساب")
private val PLAIN_MOVE = Regex("برداشت|واریز")
private val ANY_MOVE = Regex("$IN|$OUT")
private val DEPOSIT_WORD = Regex(IN)

/**
 * Reads a bank's transaction SMS, or returns null for anything else. It counts as one only with a balance or an
 * account in it, so "خرید ۵۰۰٬۰۰۰ تومان تخفیف" is not a purchase; a one-time password is not one either.
 */
fun parseBankSms(body: String): BankTransaction? {
    val text = body.foldForRules()
    val balance = BALANCE.find(text)
    val account = ACCOUNT.find(text) ?: BARE_ACCOUNT.find(text).takeIf { balance != null }
    if (account == null && (balance == null || !namesAnAccount(text))) return null
    if (FOREIGN_CURRENCY.containsMatchIn(text) || body.extractOtpCode() != null) return null
    // The balance's and the account's own numbers must not read as the amount.
    val spoken = listOfNotNull(balance?.range, account?.groups?.get(1)?.range).sortedByDescending { it.first }
    val rest = spoken.fold(text) { left, range -> left.replaceRange(range, " ") }
    val (move, amount) = readMove(rest, hasBalance = balance != null) ?: return null
    return BankTransaction(
        move = move,
        amount = amount,
        balance = balance?.let {
            val (amount, small, unit) = it.destructured
            rials(amount.ifEmpty { small }, unit)
        },
        account = account?.groupValues?.get(1)?.filter { it.isDigit() }.orEmpty(),
    )
}

/** A carrier's or a shop's wallet has a balance too. */
private fun namesAnAccount(text: String) = OWN_ACCOUNT.containsMatchIn(text) || Bank.of(sender = "", text) != null

private fun readMove(text: String, hasBalance: Boolean): Pair<BankMove, Long>? =
    signedMove(text)
        ?: sentenceMove(text)
        // Banks name the amount before a payment too, when asking for its password; a balance comes only after one.
        ?: (if (hasBalance) labelledMove(text) else null)
        ?: wordFirstMove(text, hasBalance)
        ?: amountFirstMove(text)

private fun signedMove(text: String) = SIGNED_LINE.find(text)?.let {
    val (amount, unit) = it.destructured
    (if ('-' in amount) BankMove.WITHDRAWAL else BankMove.DEPOSIT) to rials(amount, unit)
}

private fun sentenceMove(text: String) = SENTENCE.find(text)?.let {
    val (amount, unit, way) = it.destructured
    (if (way == "از") BankMove.WITHDRAWAL else BankMove.DEPOSIT) to rials(amount, unit)
}

private fun labelledMove(text: String): Pair<BankMove, Long>? {
    val word = (PLAIN_MOVE.find(text) ?: ANY_MOVE.find(text))?.value ?: return null
    val (amount, unit) = LABELLED_AMOUNT.find(text)?.destructured ?: return null
    return moveOf(word) to rials(amount, unit)
}

/** With no balance to vouch for it, a bare run of digits may be a bill's or a card's number. */
private fun wordFirstMove(text: String, hasBalance: Boolean) = WORD_THEN_AMOUNT.find(text)?.let {
    val (word, amount, unit) = it.destructured
    val isMoney = hasBalance || unit.isNotEmpty() || !amount.all(Char::isDigit)
    if (isMoney) moveOf(word) to rials(amount, unit) else null
}

private fun amountFirstMove(text: String) = AMOUNT_THEN_WORD.find(text)?.let {
    val (amount, unit, word) = it.destructured
    moveOf(word) to rials(amount, unit)
}

private fun moveOf(word: String) = if (DEPOSIT_WORD.matches(word)) BankMove.DEPOSIT else BankMove.WITHDRAWAL

private fun rials(amount: String, unit: String): Long =
    amount.filter { it.isDigit() }.toLong() * (if (unit == "تومان") RIALS_PER_TOMAN else 1)
