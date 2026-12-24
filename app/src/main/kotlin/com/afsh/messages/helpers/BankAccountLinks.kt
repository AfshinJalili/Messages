package com.afsh.messages.helpers

/*
 * Which of the numbers a bank writes are one account.
 *
 * No SMS says "card 1234 is on account 6789", but the balances do. On one account every balance is the one before it
 * plus what moved, whichever number the SMS wrote: a card purchase that leaves 900 and then a transfer of 100 out of
 * the account that leaves 800 are one account. On two accounts each number's balances follow only its own.
 */

/** Everything sent about one number, or about several known to be one account. */
private class NumberTexts(val entries: List<BankEntry>) {
    val hasAccount = entries.any { !it.transaction.isCard && it.transaction.account.isNotEmpty() }
    val hasCard = entries.any { it.transaction.isCard }
    val hasBalance = entries.any { it.transaction.balance != null }

    operator fun plus(other: NumberTexts) = NumberTexts(entries + other.entries)
}

/** How often the balances of two numbers follow each other, and how often one's follow its own past the other's. */
private class BalanceLinks(val together: Int, val apart: Int) {
    val areOneAccount get() = together >= PROOF && together > apart * CERTAINTY
}

/** Splits one bank's [entries] into its accounts, joining the numbers that are the same one. */
internal fun joinBankNumbers(entries: List<BankEntry>): List<List<BankEntry>> {
    val wholeNumber = wholeNumbers(entries.map { it.transaction.account }.toSet())
    val numbers = entries.groupBy { wholeNumber.getValue(it.transaction.account) }.values.map(::NumberTexts)
    // A shop or a charity that texts a different number to pay each time has no account of the reader's.
    val accounts = if (numbers.size > MOST_NUMBERS) numbers else joinTheOnlyAccount(joinByBalance(numbers))
    return accounts.map { it.entries }
}

/** "12345" and "0100000012345" are one number, unless it could be the end of either of two. */
private fun wholeNumbers(numbers: Set<String>): Map<String, String> = numbers.associateWith { number ->
    val longer = numbers.filter { number.isNotEmpty() && it.endsWith(number) }
    val longest = longer.maxByOrNull { it.length }
    longest?.takeIf { whole -> longer.all { whole.endsWith(it) } } ?: number
}

/** Joins the surest pair first, so that what it adds up to can settle the others. */
private tailrec fun joinByBalance(numbers: List<NumberTexts>): List<NumberTexts> {
    val pairs = numbers.flatMapIndexed { index, one -> numbers.drop(index + 1).map { one to it } }
    val (one, other) = pairs
        .filterNot { (one, other) -> one.hasAccount && other.hasAccount }
        .map { pair -> pair to balanceLinks(pair.first, pair.second) }
        .filter { (_, links) -> links.areOneAccount }
        .maxByOrNull { (_, links) -> links.together }?.first
        ?: return numbers
    return joinByBalance(numbers - setOf(one, other) + (one + other))
}

/**
 * With too few SMS for the balances to tell, a bank's cards are on its only account, unless the balances say otherwise.
 * So is an SMS with neither a number nor a balance.
 */
private fun joinTheOnlyAccount(numbers: List<NumberTexts>): List<NumberTexts> {
    val accounts = numbers.filter { it.hasAccount }.ifEmpty { numbers.filter { it.hasCard } }
    val only = accounts.singleOrNull() ?: return numbers
    val (theirs, others) = (numbers - only).partition { other ->
        (other.hasCard || !other.hasBalance) && balanceLinks(only, other).apart == 0
    }
    return others + theirs.fold(only, NumberTexts::plus)
}

private fun balanceLinks(one: NumberTexts, other: NumberTexts): BalanceLinks {
    val texts = one.entries.map { it to one } + other.entries.map { it to other }
    val lastOf = mutableMapOf<NumberTexts, BankTransaction>()
    var together = 0
    var apart = 0
    texts.filter { (entry, _) -> entry.transaction.balance != null }
        .sortedWith(compareBy({ (entry, _) -> entry.millis }, { (entry, _) -> entry.messageId }))
        .zipWithNext { (before, itsNumber), (after, number) ->
            lastOf[itsNumber] = before.transaction
            if (itsNumber === number) return@zipWithNext
            val follows = after.transaction.follows(before.transaction)
            val followsItsOwn = lastOf[number]?.let(after.transaction::follows) == true
            when {
                after.transaction.repeats(before.transaction) || (follows && !followsItsOwn) ->
                    together += weightOf(before.transaction)
                followsItsOwn && !follows -> apart++
            }
        }
    return BalanceLinks(together, apart)
}

private fun BankTransaction.follows(before: BankTransaction) = before.balance?.plus(change) == balance

/** Two accounts may both be empty, or hold a round million; hardly ever the same odd sum. */
private fun weightOf(before: BankTransaction) = if (before.balance?.rem(ROUND_RIALS) == 0L) 1 else PROOF

private const val PROOF = 2
private const val CERTAINTY = 3
private const val ROUND_RIALS = 100_000L
private const val MOST_NUMBERS = 20
