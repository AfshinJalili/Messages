package com.afsh.messages.helpers

/**
 * Ready-made blocked phrases, one tap to add. Mostly Persian, because most of our spam is.
 *
 * A blocked phrase applies to everyone, contacts included, and before the automatic filter, so
 * every suggestion is specific to promotions: never a word people use in ordinary texts ("off",
 * "sale", "بت"), and nothing that also appears in bank or operator service messages ("لغو11").
 */
enum class PhraseTopic { SALES, PRIZES, LOANS, BETTING, ADS }

val PHRASE_SUGGESTIONS: Map<PhraseTopic, List<String>> = linkedMapOf(
    PhraseTopic.SALES to listOf(
        "بلک فرایدی", "تخفیف ویژه", "حراج", "جشنواره فروش", "فروش ویژه", "کد تخفیف",
        "حراج یلدا", "تخفیف نوروزی", "Black Friday", "Flash sale", "Cyber Monday",
    ),
    PhraseTopic.PRIZES to listOf(
        "قرعه کشی", "برنده شدید", "جایزه نقدی", "کارت هدیه", "شارژ رایگان", "You have won",
    ),
    PhraseTopic.LOANS to listOf(
        "وام فوری", "وام بدون ضامن", "اعطای وام", "تسهیلات فوری", "خرید چک", "Instant loan",
    ),
    PhraseTopic.BETTING to listOf(
        "شرط بندی", "پیش بینی فوتبال", "کازینو", "بازی انفجار", "Casino", "Free spins",
    ),
    PhraseTopic.ADS to listOf(
        "افزایش فالوور", "مشاوره رایگان", "ثبت نام رایگان", "کسب درآمد", "درآمد میلیونی",
    ),
)

/**
 * The suggestions still worth offering: a suggestion one of [blocked] already catches is left
 * out, so blocking "حراج" also hides "حراج یلدا". Topics with nothing left are dropped.
 */
fun availablePhraseSuggestions(blocked: Collection<String>): Map<PhraseTopic, List<String>> =
    PHRASE_SUGGESTIONS
        .mapValues { (_, phrases) -> phrases.filterNot { containsBlockedPhrase(blocked, it) } }
        .filterValues { it.isNotEmpty() }

/** A short mix for the top of the phrases page: the first of each topic in turn, up to [limit]. */
fun featuredPhraseSuggestions(available: Map<PhraseTopic, List<String>>, limit: Int = 5): List<String> {
    val longest = available.values.maxOfOrNull { it.size } ?: 0
    return (0 until longest)
        .flatMap { rank -> available.values.mapNotNull { it.getOrNull(rank) } }
        .take(limit)
}
