package com.tilelauncher.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class Quote(
    val symbol: String,
    val price: Double = 0.0,
    val changePct: Double = 0.0,
    val spark: List<Double> = emptyList(),
    val currency: String = "USD",
    val error: String? = null
)

/**
 * Live market data with no API key required:
 *  - crypto tickers (BTC, ETH, ...) come from CoinGecko
 *  - anything else is treated as a stock/ETF/index ticker and comes from Yahoo Finance
 */
class MarketSource {

    private val http = HttpClient()

    private val cryptoIds = mapOf(
        "BTC" to "bitcoin", "ETH" to "ethereum", "SOL" to "solana", "DOGE" to "dogecoin",
        "ADA" to "cardano", "XRP" to "ripple", "BNB" to "binancecoin", "MATIC" to "matic-network",
        "DOT" to "polkadot", "AVAX" to "avalanche-2", "LINK" to "chainlink", "LTC" to "litecoin",
        "TRX" to "tron", "SHIB" to "shiba-inu", "ATOM" to "cosmos", "XLM" to "stellar"
    )

    suspend fun fetch(symbols: List<String>): Map<String, Quote> = withContext(Dispatchers.IO) {
        val result = HashMap<String, Quote>()
        val wanted = symbols.map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
        if (wanted.isEmpty()) return@withContext result

        val crypto = wanted.filter { cryptoIds.containsKey(it) }
        val stocks = wanted - crypto.toSet()

        if (crypto.isNotEmpty()) {
            runCatching {
                val ids = crypto.joinToString(",") { cryptoIds.getValue(it) }
                val json = http.get(
                    "https://api.coingecko.com/api/v3/coins/markets" +
                        "?vs_currency=usd&ids=$ids&sparkline=true&price_change_percentage=24h"
                )
                val arr = org.json.JSONArray(json)
                for (i in 0 until arr.length()) {
                    val coin = arr.getJSONObject(i)
                    val ticker = crypto.firstOrNull { cryptoIds[it] == coin.optString("id") } ?: continue
                    val sparkArr = coin.optJSONObject("sparkline_in_7d")?.optJSONArray("price")
                    val spark = sparkArr?.let { s -> (0 until s.length()).map { s.optDouble(it, 0.0) } }
                        ?: emptyList()
                    result[ticker] = Quote(
                        symbol = ticker,
                        price = coin.optDouble("current_price", 0.0),
                        changePct = coin.optDouble("price_change_percentage_24h", 0.0),
                        spark = spark
                    )
                }
            }.onFailure { error ->
                crypto.forEach { result[it] = Quote(it, error = error.message ?: "offline") }
            }
        }

        for (ticker in stocks) {
            result[ticker] = fetchStock(ticker)
        }
        result
    }

    private fun fetchStock(ticker: String): Quote = runCatching {
        val json = http.get(
            "https://query1.finance.yahoo.com/v8/finance/chart/" +
                "$ticker?range=1d&interval=15m"
        )
        val meta = JSONObject(json).getJSONObject("chart").getJSONArray("result")
            .getJSONObject(0).getJSONObject("meta")
        val price = meta.optDouble("regularMarketPrice", 0.0)
        val previous = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price))
        val change = if (previous > 0) (price - previous) / previous * 100.0 else 0.0
        val closes = JSONObject(json).getJSONObject("chart").getJSONArray("result")
            .getJSONObject(0).optJSONObject("indicators")?.optJSONArray("quote")
            ?.optJSONObject(0)?.optJSONArray("close")
        val spark = closes?.let { arr ->
            (0 until arr.length()).mapNotNull { idx ->
                if (arr.isNull(idx)) null else arr.optDouble(idx, 0.0)
            }
        } ?: emptyList()
        Quote(
            symbol = ticker,
            price = price,
            changePct = change,
            spark = spark,
            currency = meta.optString("currency", "USD")
        )
    }.getOrElse { Quote(ticker, error = it.message ?: "offline") }
}
