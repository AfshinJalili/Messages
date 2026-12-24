package com.afsh.messages.helpers

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.afsh.messages.R

private const val INSTITUTION = "م[وؤ]سسه (?:مالی و )?(?:اعتباری )?"

/**
 * Iran's banks and credit institutions, those since merged into another too: their old SMS still carry their name.
 * No official list says which number a bank texts from, so [senders] holds the ones seen on real phones or published by
 * the bank (docs/banks.md), without a country code. Most other numbers say nothing, but a bank nearly always writes its
 * name or site in the SMS, or sends from a name of its own: [pattern] is read in [foldForRules] text.
 */
enum class Bank(@StringRes val label: Int, @DrawableRes val logo: Int, pattern: String, senders: String = "") {
    MELLI(
        R.string.bank_name_melli,
        R.drawable.bank_melli,
        "بانک ملی|bank ?melli|\\bbmi\\.ir",
        "30009417 2000080 700717 300017 20004000 6037",
    ),
    SEPAH(
        R.string.bank_name_sepah,
        R.drawable.bank_sepah,
        "بانک سپه|bank ?sepah|sepah ?bank",
        "6715000 6715002 200020 200021 200022",
    ),
    MELLAT(
        R.string.bank_name_mellat,
        R.drawable.bank_mellat,
        "بانک ملت|(?:^|\\n)\\s*ملت\\s*(?=\\n|$)|bank ?mellat",
        "6104 15560001 500092000 200030 200033",
    ),
    TEJARAT(
        R.string.bank_name_tejarat,
        R.drawable.bank_tejarat,
        "بانک تجارت|tejarat",
        "2000070 200070 20007010",
    ),
    SADERAT(
        R.string.bank_name_saderat,
        R.drawable.bank_saderat,
        "بانک صادرات|bank ?saderat",
        "30009419 700719 200060",
    ),
    KESHAVARZI(
        R.string.bank_name_keshavarzi,
        R.drawable.bank_keshavarzi,
        "بانک کشاورزی|keshavarzi|\\bbki\\.\\s?ir",
        "30000940 9999944444 200093 2000911",
    ),
    MASKAN(
        R.string.bank_name_maskan,
        R.drawable.bank_maskan,
        "بانک مسکن|bank ?maskan",
        "300014",
    ),
    REFAH(
        R.string.bank_name_refah,
        R.drawable.bank_refah,
        "بانک رفاه|refah ?bank|bank ?refah",
        "100031 100032 300044 300066",
    ),
    POST(
        R.string.bank_name_post,
        R.drawable.bank_post,
        "پست بانک|post ?bank",
        "50004940",
    ),
    SANAT_MADAN(
        R.string.bank_name_sanat_madan,
        R.drawable.bank_sanat_madan,
        "بانک صنعت و معدن|bank of industry",
    ),
    TOSEE_SADERAT(
        R.string.bank_name_tosee_saderat,
        R.drawable.bank_tosee_saderat,
        "بانک توسعه صادرات|\\bedbi\\b",
    ),
    TOSEE_TAAVON(
        R.string.bank_name_tosee_taavon,
        R.drawable.bank_tosee_taavon,
        "بانک توسعه تعاون|\\bttbank",
        "1000700 100070007",
    ),
    PASARGAD(
        R.string.bank_name_pasargad,
        R.drawable.bank_pasargad,
        "پاسارگاد|بانک یاسارکاد|سرزمین هوشمند پاد|pasargad",
        "30009000 5000114 50009000 500049000 1000900",
    ),
    SAMAN(
        R.string.bank_name_saman,
        R.drawable.bank_saman,
        "بانک سامان|saman ?bank",
        "9999920000 20000 200006422 6219",
    ),
    PARSIAN(
        R.string.bank_name_parsian,
        R.drawable.bank_parsian,
        "بانک پارسیان|parsian ?bank",
        "300054 300055 50001099 30007",
    ),
    EGHTESAD_NOVIN(
        R.string.bank_name_eghtesad_novin,
        R.drawable.bank_eghtesad_novin,
        "بانک اقتصاد نوین|\\ben ?bank",
        "500015 200050",
    ),
    KARAFARIN(
        R.string.bank_name_karafarin,
        R.drawable.bank_karafarin,
        "بانک کار[آا]فرین|karafarin",
    ),
    SINA(
        R.string.bank_name_sina,
        R.drawable.bank_sina,
        "بانک سینا|sina ?bank",
        "200038 300028 500048",
    ),
    SARMAYEH(
        R.string.bank_name_sarmayeh,
        R.drawable.bank_sarmayeh,
        "بانک سرمایه|sarmayeh",
        "100088",
    ),
    SHAHR(
        R.string.bank_name_shahr,
        R.drawable.bank_shahr,
        "بانک شهر|bank ?shahr|shahr ?bank",
        "200035",
    ),
    DEY(
        R.string.bank_name_dey,
        R.drawable.bank_dey,
        "بانک دی|\\b(?:bank ?dey|day ?bank)",
        "2000266 2000766",
    ),
    GARDESHGARI(
        R.string.bank_name_gardeshgari,
        R.drawable.bank_gardeshgari,
        "بانک گردشگری|tourism ?bank",
    ),
    IRAN_ZAMIN(
        R.string.bank_name_iran_zamin,
        R.drawable.bank_iran_zamin,
        "بانک ایران ?زمین|iran ?zamin",
    ),
    KHAVARMIANEH(
        R.string.bank_name_khavarmianeh,
        R.drawable.bank_khavarmianeh,
        "بانک خاور ?میانه|kh ?m ?bank|middle east bank",
        "20004860 20004861",
    ),
    MEHR_IRAN(
        R.string.bank_name_mehr_iran,
        R.drawable.bank_mehr_iran,
        "مهر ایران|mehr ?iran",
        "10008528",
    ),
    RESALAT(
        R.string.bank_name_resalat,
        R.drawable.bank_resalat,
        "بانک (?:قرض[ \\u200C]?الحسنه )?رسالت|resalat",
    ),
    IRAN_VENEZUELA(
        R.string.bank_name_iran_venezuela,
        R.drawable.bank_iran_venezuela,
        "بانک (?:مشترک )?ایران ?[-–و]? ?ونزوئلا",
    ),

    // Banks with no branches; their accounts are at one of the others.
    BLU(
        R.string.bank_name_blu,
        R.drawable.bank_blu,
        "(?:^|\\n)\\s*بلو(?:[ \\u200C]?بانک)?\\s*(?=\\n|$)|blu ?bank",
        "9999987641 300087641 90000258",
    ),
    HIBANK(
        R.string.bank_name_hibank,
        R.drawable.bank_hibank,
        "\\bhibank|(?:^|\\n)[ *]*های[ \\u200C]?بانک",
        "1000004",
    ),
    BANKINO(
        R.string.bank_name_bankino,
        R.drawable.bank_bankino,
        "بانکینو|bankino",
    ),
    WEPOD(
        R.string.bank_name_wepod,
        R.drawable.bank_wepod,
        "وی\\u200C?پاد|wepod",
    ),
    TOBANK(
        R.string.bank_name_tobank,
        R.drawable.bank_tobank,
        "تو\\u200C?بانک|tobank",
    ),
    OMIDBANK(
        R.string.bank_name_omidbank,
        R.drawable.bank_omidbank,
        "امید\\u200C?بانک|omid ?bank",
    ),
    MELAL(
        R.string.bank_name_melal,
        R.drawable.bank_melal,
        "$INSTITUTION ملل",
    ),
    AYANDEH(
        R.string.bank_name_ayandeh,
        R.drawable.bank_ayandeh,
        "بانک [آا]ینده|ayandeh",
    ),
    NOOR(
        R.string.bank_name_noor,
        R.drawable.bank_noor,
        "$INSTITUTION نور",
    ),
    CASPIAN(
        R.string.bank_name_caspian,
        R.drawable.bank_caspian,
        "$INSTITUTION کاسپین",
    ),
    TOSEE(
        R.string.bank_name_tosee,
        R.drawable.bank_tosee,
        "$INSTITUTION توسعه",
    ),
    KOSAR(
        R.string.bank_name_kosar,
        R.drawable.bank_kosar,
        "$INSTITUTION کوثر",
    ),
    ANSAR(
        R.string.bank_name_ansar,
        R.drawable.bank_ansar,
        "بانک انصار|ansar ?bank",
    ),
    GHAVAMIN(
        R.string.bank_name_ghavamin,
        R.drawable.bank_ghavamin,
        "بانک قوامین|ghavamin",
        "1000222",
    ),
    HEKMAT(
        R.string.bank_name_hekmat,
        R.drawable.bank_hekmat,
        "بانک حکمت|hekmat ?bank",
    ),
    MEHR_EGHTESAD(
        R.string.bank_name_mehr_eghtesad,
        R.drawable.bank_mehr_eghtesad,
        "مهر اقتصاد|mehr ?eghtesad",
    ),
    ;

    /** Not inside a longer word: "بانک دیجیتال" is not Bank Dey. */
    private val names = Regex("(?:$pattern)(?![\\u0621-\\u06CC])", RegexOption.IGNORE_CASE)
    internal val numbers = senders.split(' ').toSet()

    companion object {
        private val COUNTRY_CODE = Regex("^(?:\\+|00)?(?:98)*0?")

        /** The bank that sends as [sender], a name or a number, or null. */
        fun ofSender(sender: String): Bank? {
            val from = sender.foldForRules()
            named(from)?.let { return it }
            val number = from.filterNot { it.isWhitespace() || it == '-' }.replace(COUNTRY_CODE, "")
            return if (number.isEmpty()) null else entries.firstOrNull { number in it.numbers }
        }

        /** The bank that [sender] or the first bank name in [body] says it is, or null. */
        fun of(sender: String, body: String): Bank? = ofSender(sender) ?: named(body.foldForRules())

        private fun named(text: String): Bank? =
            entries.mapNotNull { bank -> bank.names.find(text)?.let { bank to it.range.first } }
                .minByOrNull { it.second }?.first
    }
}
