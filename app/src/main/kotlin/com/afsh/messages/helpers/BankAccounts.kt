package com.afsh.messages.helpers

/** One account as its SMS tell it: the newest known balance and what moved, newest first. */
data class BankAccount(
    /** Null when neither the sender nor its SMS name a bank known here. */
    val bank: Bank?,
    /** The newest SMS's conversation, as the inbox names it. */
    val sender: String,
    /** The account's own number, as much of it as the bank writes, or empty. */
    val number: String,
    /** The last digits of the cards on it, the most recently used first. */
    val cards: List<String>,
    val balance: Long?,
    val entries: List<BankEntry>,
    /** Tells it from every other account. */
    val key: String,
    /** Another account of the bank ends in the same digits, so only the whole number tells them apart. */
    val endsLikeAnother: Boolean = false,
) {
    /** What people know an account by, or empty. */
    val ending: String get() = number.takeLast(BANK_NUMBER_TAIL)
}

data class BankEntry(
    val millis: Long,
    val transaction: BankTransaction,
    val threadId: Long,
    val sender: String,
    val bank: Bank?,
    val messageId: Long = 0,
)

/**
 * Groups transactions into accounts, the most recently used first. A bank writes one account now by its number, now by
 * its card, and texts about it from several senders: [joinBankNumbers] says which of them are one.
 */
fun bankAccounts(entries: List<BankEntry>): List<BankAccount> {
    val bankOf = bankNames(entries)
    return entries
        .groupBy { entry -> bankOf(entry).let { bank -> bank to entry.threadId.takeIf { bank == null } } }
        .flatMap { (holder, theirs) -> joinBankNumbers(theirs).map { bankAccount(holder.first, it) }.markAlike() }
        .sortedByDescending { it.entries.first().millis }
}

/** One bank's accounts, those whose endings do not tell them apart marked. */
private fun List<BankAccount>.markAlike(): List<BankAccount> {
    val endings = filter { it.number.isNotEmpty() }.groupingBy { it.ending }.eachCount()
    return map { it.copy(endsLikeAnother = (endings[it.ending] ?: 0) > 1) }
}

/**
 * The bank of an entry: not every sender names it, so what the SMS say of an account number, or a conversation that
 * is one bank's alone, holds for the rest. A number has one bank, whichever of its brands the SMS came from.
 */
private fun bankNames(entries: List<BankEntry>): (BankEntry) -> Bank? {
    val named = entries.filter { it.bank != null }
    val byNumber = named.filter { it.transaction.account.length >= FULL_ACCOUNT_DIGITS }
        .groupBy({ it.transaction.account }, { it.bank })
        .mapValues { (_, banks) -> banks.groupingBy { it }.eachCount().maxBy { it.value }.key }
    val byThread = named.groupBy({ it.threadId }, { it.bank })
        .mapValues { (_, banks) -> banks.distinct().singleOrNull() }
    return { byNumber[it.transaction.account] ?: it.bank ?: byThread[it.threadId] }
}

private fun bankAccount(bank: Bank?, texts: List<BankEntry>): BankAccount {
    val newest = texts.sortedWith(compareByDescending<BankEntry> { it.millis }.thenByDescending { it.messageId })
    val (onCard, onAccount) = newest.map { it.transaction }.partition { it.isCard }
    val number = onAccount.map { it.account }.maxByOrNull { it.length }.orEmpty()
    return BankAccount(
        bank = bank,
        sender = newest.first().sender,
        number = number,
        cards = onCard.map { it.accountEnding }.distinct() - number.takeLast(BANK_NUMBER_TAIL),
        balance = newest.firstNotNullOfOrNull { it.transaction.balance },
        entries = newest.filterIndexed { index, entry ->
            index == 0 || !entry.transaction.repeats(newest[index - 1].transaction)
        },
        // No other account of the bank has any of its numbers, so one of them is enough.
        key = "${bank ?: newest.first().threadId}:${newest.minOf { it.transaction.account }}",
    )
}

/**
 * What moved in the Jalali month [now] falls in. Always Jalali, whatever calendar dates are shown in: these are
 * Iranian banks, and pay, rent and bills there go by that month.
 */
fun BankAccount.transactionsInMonthOf(now: Long): List<BankTransaction> {
    fun monthOf(millis: Long) = calendarDate(millis, CalendarSystem.PERSIAN).calendarMonth
    val month = monthOf(now)
    return entries.filter { monthOf(it.millis) == month }.map { it.transaction }
}

/** Fewer digits than this may be another account's too. */
private const val FULL_ACCOUNT_DIGITS = 8

/** Rials as people say them: whole tomans. */
fun rialsToToman(rials: Long): Long = rials / RIALS_PER_TOMAN
