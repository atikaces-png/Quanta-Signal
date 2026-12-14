package com.example.data

import com.example.model.AssetClass
import com.example.model.InstrumentSpec

object MarketCatalog {
    val instruments: List<InstrumentSpec> = listOf(
        // Crypto (CCXT / Freqtrade / Jesse)
        InstrumentSpec(
            symbol = "BTC/USDT",
            displayName = "Bitcoin / Tether",
            assetClass = AssetClass.CRYPTO,
            binanceSymbol = "BTCUSDT",
            coinbaseProduct = "BTC-USD",
            priceDecimals = 2,
            defaultSpreadBps = 1.5
        ),
        InstrumentSpec(
            symbol = "ETH/USDT",
            displayName = "Ethereum / Tether",
            assetClass = AssetClass.CRYPTO,
            binanceSymbol = "ETHUSDT",
            coinbaseProduct = "ETH-USD",
            priceDecimals = 2,
            defaultSpreadBps = 2.0
        ),
        InstrumentSpec(
            symbol = "SOL/USDT",
            displayName = "Solana / Tether",
            assetClass = AssetClass.CRYPTO,
            binanceSymbol = "SOLUSDT",
            coinbaseProduct = "SOL-USD",
            priceDecimals = 2,
            defaultSpreadBps = 3.0
        ),
        InstrumentSpec(
            symbol = "BNB/USDT",
            displayName = "BNB / Tether",
            assetClass = AssetClass.CRYPTO,
            binanceSymbol = "BNBUSDT",
            coinbaseProduct = null,
            priceDecimals = 2,
            defaultSpreadBps = 2.5
        ),
        InstrumentSpec(
            symbol = "XRP/USDT",
            displayName = "Ripple / Tether",
            assetClass = AssetClass.CRYPTO,
            binanceSymbol = "XRPUSDT",
            coinbaseProduct = "XRP-USD",
            priceDecimals = 4,
            defaultSpreadBps = 3.5
        ),
        // Major & Cross Currency Pairs (Forex)
        InstrumentSpec(
            symbol = "EUR/USD",
            displayName = "Euro / US Dollar",
            assetClass = AssetClass.FOREX,
            forexBase = "EUR",
            forexQuote = "USD",
            yahooSymbol = "EURUSD=X",
            priceDecimals = 5,
            defaultSpreadBps = 0.8
        ),
        InstrumentSpec(
            symbol = "GBP/USD",
            displayName = "British Pound / US Dollar",
            assetClass = AssetClass.FOREX,
            forexBase = "GBP",
            forexQuote = "USD",
            yahooSymbol = "GBPUSD=X",
            priceDecimals = 5,
            defaultSpreadBps = 1.1
        ),
        InstrumentSpec(
            symbol = "USD/JPY",
            displayName = "US Dollar / Japanese Yen",
            assetClass = AssetClass.FOREX,
            forexBase = "USD",
            forexQuote = "JPY",
            yahooSymbol = "USDJPY=X",
            priceDecimals = 3,
            defaultSpreadBps = 1.0
        ),
        InstrumentSpec(
            symbol = "USD/CHF",
            displayName = "US Dollar / Swiss Franc",
            assetClass = AssetClass.FOREX,
            forexBase = "USD",
            forexQuote = "CHF",
            yahooSymbol = "USDCHF=X",
            priceDecimals = 5,
            defaultSpreadBps = 1.2
        ),
        InstrumentSpec(
            symbol = "AUD/USD",
            displayName = "Australian Dollar / US Dollar",
            assetClass = AssetClass.FOREX,
            forexBase = "AUD",
            forexQuote = "USD",
            yahooSymbol = "AUDUSD=X",
            priceDecimals = 5,
            defaultSpreadBps = 1.2
        ),
        InstrumentSpec(
            symbol = "USD/CAD",
            displayName = "US Dollar / Canadian Dollar",
            assetClass = AssetClass.FOREX,
            forexBase = "USD",
            forexQuote = "CAD",
            yahooSymbol = "USDCAD=X",
            priceDecimals = 5,
            defaultSpreadBps = 1.3
        ),
        InstrumentSpec(
            symbol = "EUR/GBP",
            displayName = "Euro / British Pound",
            assetClass = AssetClass.FOREX,
            forexBase = "EUR",
            forexQuote = "GBP",
            yahooSymbol = "EURGBP=X",
            priceDecimals = 5,
            defaultSpreadBps = 1.4
        ),
        InstrumentSpec(
            symbol = "EUR/JPY",
            displayName = "Euro / Japanese Yen",
            assetClass = AssetClass.FOREX,
            forexBase = "EUR",
            forexQuote = "JPY",
            yahooSymbol = "EURJPY=X",
            priceDecimals = 3,
            defaultSpreadBps = 1.5
        ),
        // Stocks (OpenBB / Stock Market)
        InstrumentSpec(
            symbol = "AAPL",
            displayName = "Apple Inc.",
            assetClass = AssetClass.STOCKS,
            yahooSymbol = "AAPL",
            priceDecimals = 2,
            defaultSpreadBps = 1.5
        ),
        InstrumentSpec(
            symbol = "NVDA",
            displayName = "NVIDIA Corp.",
            assetClass = AssetClass.STOCKS,
            yahooSymbol = "NVDA",
            priceDecimals = 2,
            defaultSpreadBps = 2.0
        ),
        InstrumentSpec(
            symbol = "MSFT",
            displayName = "Microsoft Corp.",
            assetClass = AssetClass.STOCKS,
            yahooSymbol = "MSFT",
            priceDecimals = 2,
            defaultSpreadBps = 1.5
        ),
        InstrumentSpec(
            symbol = "SPY",
            displayName = "SPDR S&P 500 ETF",
            assetClass = AssetClass.STOCKS,
            yahooSymbol = "SPY",
            priceDecimals = 2,
            defaultSpreadBps = 1.0
        ),
        InstrumentSpec(
            symbol = "TSLA",
            displayName = "Tesla Inc.",
            assetClass = AssetClass.STOCKS,
            yahooSymbol = "TSLA",
            priceDecimals = 2,
            defaultSpreadBps = 2.5
        )
    )

    val allCurrencyAndCryptoPairs: List<InstrumentSpec>
        get() = instruments.filter { it.assetClass == AssetClass.FOREX || it.assetClass == AssetClass.CRYPTO }

    fun find(symbol: String): InstrumentSpec =
        instruments.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) } ?: instruments.first()
}
