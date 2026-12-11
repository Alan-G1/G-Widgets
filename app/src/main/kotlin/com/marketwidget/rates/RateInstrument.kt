package com.marketwidget.rates

internal enum class RateInstrument(
    val quoteKey: String,
    val switchId: Int,
    val rowId: Int,
    val valueId: Int,
    val chartId: Int,
    val dividerId: Int? = null,
    val cbrId: String? = null,
    val precision: Int = 2,
) {
    USD("usd_rub", R.id.show_usd, R.id.row_usd, R.id.usd_value, R.id.usd_chart, R.id.divider_1, "R01235"),
    EUR("eur_rub", R.id.show_eur, R.id.row_eur, R.id.eur_value, R.id.eur_chart, R.id.divider_2, "R01239"),
    CNY("cny_rub", R.id.show_cny, R.id.row_cny, R.id.cny_value, R.id.cny_chart, R.id.divider_3, "R01375"),
    XAUT("xaut_usdt", R.id.show_xaut, R.id.row_xaut, R.id.xaut_value, R.id.xaut_chart, R.id.divider_xaut),
    GRAM("gram_usdt", R.id.show_gram, R.id.row_gram, R.id.gram_value, R.id.gram_chart, R.id.divider_4, precision = 8),
    MNT("mnt_usdt", R.id.show_mnt, R.id.row_mnt, R.id.mnt_value, R.id.mnt_chart, R.id.divider_5, precision = 8),
    BTC("btc_usdt", R.id.show_btc, R.id.row_btc, R.id.btc_value, R.id.btc_chart, R.id.divider_6),
    ETH("eth_usdt", R.id.show_eth, R.id.row_eth, R.id.eth_value, R.id.eth_chart, R.id.divider_7),
    BNB("bnb_usdt", R.id.show_bnb, R.id.row_bnb, R.id.bnb_value, R.id.bnb_chart, R.id.divider_8),
    SOL("sol_usdt", R.id.show_sol, R.id.row_sol, R.id.sol_value, R.id.sol_chart, R.id.divider_9),
    TRX("trx_usdt", R.id.show_trx, R.id.row_trx, R.id.trx_value, R.id.trx_chart, R.id.divider_10, precision = 6),
    XRP("xrp_usdt", R.id.show_xrp, R.id.row_xrp, R.id.xrp_value, R.id.xrp_chart, R.id.divider_11, precision = 6),
    DOGE("doge_usdt", R.id.show_doge, R.id.row_doge, R.id.doge_value, R.id.doge_chart, precision = 6);

    val pair get() = name + if (cbrId != null) " / RUB" else " / USDT"
    val showKey = "show_" + quoteKey.substringBefore('_')
    val defaultVisible get() = this == BTC || this == ETH || this == GRAM || this == XAUT
    internal val legacyDefaultVisible get() = this != XAUT && this != BNB && this != SOL && this != TRX && this != XRP && this != DOGE
    val spotSymbol get() = name + "USDT"
}
