package com.afsh.messages.helpers

/** One account as its SMS tell it: the newest known balance and what moved, newest first. */
data class BankAccount(
    /** Null when neither the sender nor its SMS name a bank known here. */
    val bank: Bank?,
    /** The newest SMS's conversation, as the inbox names it. */
    val sender: String,
    /** The account's last digits, or empty. */
    val account: String,
    val balance: Long?,
    val entries: List<BankEntry>,
)

data class BankEntry(
    val millis: Long,
    val transaction: BankTransaction,
    val threadId: Long,
    val sender: String,
    val bank: Bank?,
    val messageId: Long = 0,
)

/**
 * Groups transactions into accounts, the most recently used first. A bank texts about one account from several
 * numbers, not all of which name it, so what one SMS says of an account number holds for the others.
 */
fun bankAccounts(entries: List<BankEntry>): List<BankAccount> {
    val bankByNumber = entries.filter { it.bank != null && it.transaction.account.length >= FULL_ACCOUNT_DIGITS }
        .associate { it.transaction.account to it.bank }
    val bankByThread = entries.filter { it.bank != null }.associate { it.threadId to it.bank }
    return entries
        .groupBy { entry ->
            val bank = entry.bank ?: bankByNumber[entry.transaction.account] ?: bankByThread[entry.threadId]
            Triple(bank, entry.threadId.takeIf { bank == null }, entry.transaction.accountEnding)
        }
        .map { (key, group) ->
            val newest = group.sortedByDescending { it.millis }
            BankAccount(
                bank = key.first,
                sender = newest.first().sender,
                account = key.third,
                balance = newest.firstNotNullOfOrNull { it.transaction.balance },
                entries = newest,
            )
        }
        .sortedByDescending { it.entries.first().millis }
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
