package com.afsh.messages.helpers

import androidx.annotation.StringRes
import com.afsh.messages.R

/**
 * The banks this app can name. A bank texts from numbers that say nothing ("9830009417"), but nearly always writes
 * its name or site in the SMS, or sends from a name of its own. [pattern] is read in [foldForRules] text.
 */
enum class Bank(@StringRes val label: Int, pattern: String) {
    KESHAVARZI(R.string.bank_name_keshavarzi, "کشاورزی|keshavarzi|\\bbki\\.\\s?ir"),
    MELLI(R.string.bank_name_melli, "بانک ملی|bank melli|\\bbmi\\.ir"),
    PASARGAD(R.string.bank_name_pasargad, "پاسارگاد|pasargad"),
    KARAFARIN(R.string.bank_name_karafarin, "کار[آا]فرین|karafarin"),
    HIBANK(R.string.bank_name_hibank, "\\bhibank|های بانک"),
    BLU(R.string.bank_name_blu, "(?:^|\\n)\\s*بلو(?:بانک)?\\s*(?:\\n|$)|blubank"),
    SHAHR(R.string.bank_name_shahr, "بانک شهر|bank shahr"),
    TEJARAT(R.string.bank_name_tejarat, "بانک تجارت|tejarat"),
    SADERAT(R.string.bank_name_saderat, "بانک صادرات|saderat"),
    MELLAT(R.string.bank_name_mellat, "بانک ملت|bank ?mellat"),
    SEPAH(R.string.bank_name_sepah, "بانک سپه|bank ?sepah"),
    MASKAN(R.string.bank_name_maskan, "بانک مسکن|bank ?maskan"),
    REFAH(R.string.bank_name_refah, "بانک رفاه|refah ?bank"),
    SAMAN(R.string.bank_name_saman, "بانک سامان|saman ?bank"),
    PARSIAN(R.string.bank_name_parsian, "بانک پارسیان|parsian ?bank"),
    EGHTESAD_NOVIN(R.string.bank_name_eghtesad_novin, "اقتصاد نوین|\\ben ?bank"),
    AYANDEH(R.string.bank_name_ayandeh, "بانک [آا]ینده|ayandeh"),
    SINA(R.string.bank_name_sina, "بانک سینا|sina ?bank"),
    RESALAT(R.string.bank_name_resalat, "بانک (?:قرض الحسنه )?رسالت|resalat"),
    MEHR_IRAN(R.string.bank_name_mehr_iran, "مهر ایران|mehr ?iran"),
    POST(R.string.bank_name_post, "پست بانک|post ?bank"),
    ;

    private val names = Regex(pattern, RegexOption.IGNORE_CASE)

    companion object {
        /** The bank that [sender] or the first bank name in [body] says it is, or null. */
        fun of(sender: String, body: String): Bank? {
            val from = sender.foldForRules()
            entries.firstOrNull { it.names.containsMatchIn(from) }?.let { return it }
            val text = body.foldForRules()
            return entries.mapNotNull { bank -> bank.names.find(text)?.let { bank to it.range.first } }
                .minByOrNull { it.second }?.first
        }
    }
}
