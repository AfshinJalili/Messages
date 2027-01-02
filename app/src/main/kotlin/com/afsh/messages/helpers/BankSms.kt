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
    /** [account] is a card's number, not the account's own. */
    val isCard: Boolean = false,
) {
    /** What people know an account by. */
    val accountEnding: String get() = account.takeLast(BANK_NUMBER_TAIL)

    /** Money out, below zero. */
    val change: Long get() = if (move == BankMove.DEPOSIT) amount else -amount

    /** One move told twice: a second one like it would have left another balance. */
    fun repeats(other: BankTransaction) = balance != null && balance == other.balance && change == other.change
}

internal const val RIALS_PER_TOMAN = 10L
internal const val BANK_NUMBER_TAIL = 4

/** At least four digits, grouped or not: an amount, never a day or a branch code. */
private const val AMOUNT = "(?<!\\d)(?:\\d{1,3}(?:[,٬،]\\d{3})+|\\d{4,12})(?!\\d)"
private const val REFUND = "برگشت\\s+(?:برداشت|خرید)"
private const val OUT = "برداشت|خرید|کارمزد|انتقال\\s+از|(?<!باز ?)پرداخت|کسر"
private const val IN = "$REFUND|پرداخت\\s+گروهی|واریز|انتقال\\s+به|سود|نشست"
private const val UNIT = "ریال|تومان"

/** What is owed, or lent, or put aside in a box of the account: its balance is not the account's. */
private const val OTHER_BALANCE = "بدهی|تسهیلات|وام|قسط|اقساط|اعتبار|باکس"

/** "باقی مانده" is what is left of a plan or a deadline, not of an account. */
private val BALANCE = Regex(
    "(?<!باقی[ \u200C]?)(?:مانده|موجودی)(?![^\\d\\n]{0,24}(?:$OTHER_BALANCE))" +
        "(?:\\s*حساب\\s*[\\d.*-]{8,}\\s*:)?" +
        "(?:[^\\d\\n]{0,24}($AMOUNT)|\\s*:?\\s*(\\d{1,3})(?=\\s*(?:$UNIT|\\n|$)))\\s*($UNIT)?",
)

/** "مانده **********": there is a balance, but the bank does not say it. */
private val HIDDEN_BALANCE = Regex("(?:مانده|موجودی)\\s*:?\\s*\\*{3,}")

/** "برداشت:500,000-", "+7,000,000": the sign says which way it went, whatever the words before it. */
private val SIGNED_LINE = Regex(
    "(?m)^[^\\d\\n+-]{0,40}([+-]\\s*$AMOUNT|$AMOUNT\\s*[+-])\\s*($UNIT)?(?:\\s*$|[ \\t]+(?=\\p{L}))",
)

/** "120,000 ریال از حساب شما ...": from the account or into it, whatever verb the bank likes. */
private val SENTENCE = Regex("($AMOUNT)\\s*($UNIT)[^\\n]{0,80}?(از|به|در)\\s+حساب")

/** "برداشت از: <account>", then the amount on a line of its own. */
private val LABELLED_AMOUNT = Regex("مبلغ\\s*:?\\s*($AMOUNT)\\s*($UNIT)?")

/** The last word before the amount: "بازپرداخت/واریز:20,000,000" came in. */
private val WORD_THEN_AMOUNT = Regex("($IN|$OUT)(?:(?!$IN|$OUT)[^\\d\\n+-]){0,40}($AMOUNT)\\s*($UNIT)?")
private val AMOUNT_THEN_WORD = Regex("($AMOUNT)\\s*($UNIT)[^\\d\\n]{0,40}?($IN|$OUT)")

/** Accounts in euros and dollars: their amounts are not rials. */
private val FOREIGN_CURRENCY = Regex("ارز\\s*:")

/** "برداشت می‌شود": a notice of what is still to come. */
private val STILL_TO_COME = Regex("(?:برداشت|کسر|واریز)\\s+(?:می[ \u200C]?شود|خواهد\\s+شد)")
private val OWN_ACCOUNT = Regex("(?:از|به)\\s+حساب")
private val NOT_A_MOVE = listOf(FOREIGN_CURRENCY, STILL_TO_COME)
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
    val hasBalance = balance != null || HIDDEN_BALANCE.containsMatchIn(text)
    // "مانده حساب 1250000" says what is in the account, not which one it is.
    val left = balance?.groups?.let { it[1] ?: it[2] }?.range ?: IntRange.EMPTY
    val numbers = bankNumbers(text, bare = hasBalance).filter { it.range.first !in left }
    if (numbers.isEmpty() && !(hasBalance && namesAnAccount(text))) return null
    if (NOT_A_MOVE.any { it.containsMatchIn(text) } || body.extractOtpCode() != null) return null
    // The balance's and the accounts' own numbers must not read as the amount.
    val told = balance?.range ?: IntRange.EMPTY
    val spoken = numbers.map { it.range }.filter { it.first !in told } + listOf(told).filterNot { it.isEmpty() }
    val rest = spoken.sortedByDescending { it.first }.fold(text) { left, range -> left.replaceRange(range, " ") }
    val (move, amount) = readMove(rest, hasBalance) ?: return null
    val own = numbers.firstOrNull { it.mayBeOwn(move) }
    return BankTransaction(
        move = move,
        amount = amount,
        balance = balance?.let {
            val (amount, small, unit) = it.destructured
            rials(amount.ifEmpty { small }, unit)
        },
        account = own?.digits.orEmpty(),
        isCard = own?.isCard == true,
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
    val value = rials(amount, unit) ?: return@let null
    (if ('-' in amount) BankMove.WITHDRAWAL else BankMove.DEPOSIT) to value
}

private fun sentenceMove(text: String) = SENTENCE.find(text)?.let {
    val (amount, unit, way) = it.destructured
    val value = rials(amount, unit) ?: return@let null
    (if (way == "از") BankMove.WITHDRAWAL else BankMove.DEPOSIT) to value
}

private fun labelledMove(text: String): Pair<BankMove, Long>? {
    val word = (PLAIN_MOVE.find(text) ?: ANY_MOVE.find(text))?.value ?: return null
    val (amount, unit) = LABELLED_AMOUNT.find(text)?.destructured ?: return null
    val value = rials(amount, unit) ?: return null
    return moveOf(word) to value
}

/** With no balance to vouch for it, a bare run of digits may be a bill's or a card's number. */
private fun wordFirstMove(text: String, hasBalance: Boolean) = WORD_THEN_AMOUNT.find(text)?.let {
    val (word, amount, unit) = it.destructured
    val isMoney = hasBalance || unit.isNotEmpty() || !amount.all(Char::isDigit)
    val value = rials(amount, unit) ?: return@let null
    if (isMoney) moveOf(word) to value else null
}

private fun amountFirstMove(text: String) = AMOUNT_THEN_WORD.find(text)?.let {
    val (amount, unit, word) = it.destructured
    val value = rials(amount, unit) ?: return@let null
    moveOf(word) to value
}

private fun moveOf(word: String) = if (DEPOSIT_WORD.matches(word)) BankMove.DEPOSIT else BankMove.WITHDRAWAL

private fun rials(amount: String, unit: String): Long? {
    val value = amount.filter { it.isDigit() }.toLongOrNull() ?: return null
    return if (unit == "تومان") {
        if (value > Long.MAX_VALUE / RIALS_PER_TOMAN) null else value * RIALS_PER_TOMAN
    } else {
        value
    }
}
