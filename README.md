# QuantSignal (`v7.8.6`)

An institutional-grade Android multi-asset trading simulator, 11-engine quantitative signal scanner, and AI trading committee built with **Kotlin**, **Jetpack Compose (Material 3)**, **Cloud Firestore**, and **Firebase AI Logic**.

---

## Core Capabilities

### 1. Live Multi-Asset Trade Terminal (`Trade`)
- **Multi-Asset Coverage:** Real-time market feeds and interactive candlestick charts across **Crypto**, **Forex**, and **Stocks**.
- **Interactive Charts & Overlays:** Zoomable candlestick charts supporting `1m`, `5m`, `10m`, `15m`, `1h`, `4h`, and `1d` intervals with **EMA**, **Bollinger Bands**, **Volume**, and on-chart **BUY/SELL confluence markers**.
- **Paper Execution Ticket:** Simulate **Market** and **Limit** orders (`LONG`/`SHORT`) with configurable leverage (`1x`–`20x`), Stop-Loss, Take-Profit, and a collapsible Level-2 Order Book depth view.
- **Quick Decision Strip:** Live summary combining 11-skill consensus, backtest win rate, Time Machine target odds, ML Up% probability, and active Forex Factory news impact.

### 2. Multi-Timeframe Signal Scanner (`Signals`)
- Scans currency and crypto pairs across **`1m`**, **`5m`**, **`10m`**, and **`15m`** candles with historical backtest calibration targeting **≥90% accuracy** and persists full scan history to Cloud Firestore.
- **Graphical Result Card:** Accuracy ring gauge, Win/Loss ratio bar, 600-session **Time Machine** win odds, **ML Up%** forecast, Sharpe Ratio, Profit Factor, simulated Equity Curve chart, and 1-tap paper trade execution.
- **11 Quantitative Strategy Skills Integrated:**
  1. **[Nautilus Trader](https://github.com/nautechsystems/nautilus_trader)** — EMA trend structure and directional momentum
  2. **[Freqtrade](https://github.com/freqtrade/freqtrade)** — RSI & Bollinger Band mean-reversion triggers
  3. **[Jesse AI](https://github.com/jesse-ai/jesse)** — Donchian Channel breakout with volume surge confirmation
  4. **[Microsoft Qlib](https://github.com/microsoft/qlib)** — Alpha158 multi-factor Z-score ranking & inverse-volatility risk parity
  5. **[Backtesting.py](https://github.com/kernc/backtesting.py)** — MACD histogram momentum & event-driven backtest engine
  6. **[Day-Trader-Skill](https://github.com/Jakeschincariol/day-trader-skill)** — Opening Range Breakout (ORB), VWAP pullback bounce, and 600-session bootstrap **Time Machine** TP/SL probabilities
  7. **[TradingAgents](https://github.com/TauricResearch/TradingAgents)** — Quantitative Bull vs. Bear researcher debate gated by news volatility risk
  8. **[HKUDS/AI-Trader](https://github.com/HKUDS/AI-Trader)** — Collective multi-agent peer-review and copy-trade conviction validation
  9. **[raidastauras/Trading-Bot](https://github.com/raidastauras/Trading-Bot)** — Non-collinear feature scoring weighted by global session operating hours & spread-cost hurdles
  10. **[LimiNode/xtechnical_analysis](https://github.com/LimiNode/xtechnical_analysis)** — Kaufman Adaptive Moving Average Efficiency Ratio (`AMA`), `WMA(9)` slope, and rolling `StdDev(14)` Z-score
  11. **[hayatoy/ml-forex-prediction](https://github.com/hayatoy/ml-forex-prediction)** — 60-bar chronological gradient-boosted classifier forecasting directional `P(Up)` odds
- **Forex Factory Economic Calendar:** Fetches and caches weekly macro news events with per-pair severity filtering (`HIGH`, `MEDIUM`, `LOW`, `CALM`) and confidence risk adjustments.

### 3. AI Trading Committee & Automated Bot Lab (`AI & Bots`)
- **Multi-Agent AI Desk:** Uses **Firebase AI Logic (Gemini)** with structured JSON schemas to convene Technical, Qlib Alpha158, Risk Manager, Bull vs. Bear Debate, Day-Trader ORB/Time Machine, AI-Trader Peer Review, and Forex Factory analysts—delivering concrete Entry, Stop-Loss, Take-Profit, and Half-Kelly position sizing.
- **Research Copilot:** Streaming Q&A grounded in live spot prices, RSI/MACD/ATR telemetry, and portfolio risk metrics.
- **Natural-Language Strategy Architect & Bot Fleet:** Describe a trading idea in plain English to generate and backtest custom bot parameters (`EMA`, `RSI`, `SL/TP`, risk per trade) and save strategies to Firestore.

### 4. Portfolio & Live Advanced Risk Telemetry (`Portfolio`)
- **Live Risk Engine:** Real-time calculation from live quotes, cached candle empirical volatility, open exposure, and closed trade ledger:
  - **Value at Risk (VaR)** (`95%` & `99%` confidence toggle)
  - **Expected Shortfall (ES / CVaR)** (`95%` & `99%` extreme tail average loss)
  - **Annualized Sharpe Ratio**, **Sortino Ratio**, **Annualized Volatility (%)**, **Max Drawdown (%)**, and **Calmar Ratio**
  - **Simulated 1D P&L Tail-Risk Chart** highlighting Expected Shortfall tail and VaR cutoff zones
- **Portfolio Controls:** Microsoft Qlib risk-parity allocation weights, interactive max drawdown & per-trade risk sliders, emergency **Kill-Switch**, open position mark-to-market tracking, and 1-tap **$100,000 Paper Account Reset**.

---

## Tech Stack

| Layer | Technologies |
| :--- | :--- |
| **Language & UI** | Kotlin, Jetpack Compose, Material Design 3, Navigation Compose |
| **Architecture** | MVVM (`ViewModel`, `StateFlow`, `collectAsStateWithLifecycle`) |
| **Networking** | Retrofit, OkHttp, Moshi (`kotlinx.coroutines` + `Flow`) |
| **Auth & Cloud Data** | Firebase Authentication (Google Sign-In via Jetpack `CredentialManager`), Cloud Firestore |
| **Generative AI & Security** | Firebase AI Logic (`Firebase.ai`), Firebase App Check (Debug & Play/reCAPTCHA) |
| **Testing & Rules** | `@firebase/rules-unit-testing`, `node:test`, JUnit 4 |

---

## Project Structure

```text
├── app/
│   ├── build.gradle.kts                # App configuration (versionName "7.8.6") & dependencies
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/example/
│       │   ├── MainActivity.kt         # App Check, Google Sign-In gating & 4-tab navigation shell
│       │   ├── data/                   # MarketDataRepository, ForexFactoryRepository, AiTradingRepository, TradingFirestoreRepository
│       │   ├── engine/                 # SignalScannerEngine, QuantBacktestEngine, RiskAnalyticsEngine
│       │   ├── firebase/               # App Check configuration helper
│       │   ├── model/                  # Domain models & Firestore schemas
│       │   └── ui/
│       │       ├── TradingViewModel.kt # Real-time streams, scanner, AI tasks & live risk telemetry
│       │       ├── auth/               # Credential Manager Google Sign-In UI
│       │       ├── components/         # Charts, OrderTicketSheet, SignalGraphics, AboutSection
│       │       ├── screens/            # Trade, Signals, AI & Bots, Portfolio & Risk screens
│       │       └── theme/              # Material 3 Obsidian dark color palette & typography
│       └── res/                        # Drawables, launcher icons, and string resources
├── firebase-blueprint.json             # Firestore entity schema blueprint
├── firestore.rules                     # Zero-trust per-user Firestore security rules
├── firestore.test.js                   # Automated Firestore rules unit tests
└── firebase.json                       # Single-database Firestore emulator config
```

---

## Setup & Build

### Prerequisites
- Android Studio (AGP 9.1.1 / Gradle 9+) with JDK 11+
- Android SDK (`compileSdk` 36, `minSdk` 24, `targetSdk` 36)
- Firebase project configured with:
  - `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` (containing `default_web_client_id` and `firestore_database_id`)
  - **Google Sign-In** enabled in Firebase Authentication
  - **Cloud Firestore** & **Firebase AI Logic** + **App Check** enabled

### Build & Run
```bash
# Compile debug Kotlin & Compose targets
./gradlew :app:compileDebugKotlin

# Build debug APK
./gradlew :app:assembleDebug
```

### Verify Firestore Security Rules Locally
```bash
# Run automated security rules tests via Firebase Firestore Emulator
firebase emulators:exec --only firestore "node --test firestore.test.js"
```

---

## Developer & About

- **App Name:** QuantSignal
- **Build Version:** `7.8.6`
- **Developer:** **MD Atikul Islam**
- **Repository:** [github.com/atikaces-png/Quanta-Signal](https://github.com/atikaces-png/Quanta-Signal)

> *Disclaimer: QuantSignal is a quantitative paper trading simulator and educational research tool. Simulated performance, backtests, and AI outputs do not constitute financial advice.*
