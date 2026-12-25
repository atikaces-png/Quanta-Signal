package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.engine.ExecutionCostModel
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.AssetClass
import com.example.model.BacktestResult
import com.example.model.BotStrategy
import com.example.model.PaperAccount
import com.example.model.Position
import com.example.model.SignalScanRecord
import com.example.model.StrategyEngine
import com.example.model.TradeOrder
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.math.abs

private const val TAG = "TradingFirestoreRepo"
private const val PRIMARY_ACCOUNT_ID = "primary"

class TradingFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> handleStreamCatch(
        error: Throwable,
        uid: String,
        path: String
    ): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        return firestoreError ?: error
    }

    fun observeAccount(userId: String): Flow<PaperAccount?> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/accounts/$PRIMARY_ACCOUNT_ID"
        emitAll(
            db.collection("users").document(userId).collection("accounts")
                .document(PRIMARY_ACCOUNT_ID)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(
                            PaperAccount::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    throw handleStreamCatch<PaperAccount?>(error, userId, path)
                }
        )
    }

    fun observePositions(userId: String): Flow<List<Position>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/positions"
        emitAll(
            db.collection("users").document(userId).collection("positions")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        Position::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    throw handleStreamCatch<List<Position>>(error, userId, path)
                }
        )
    }

    fun observeOrders(userId: String): Flow<List<TradeOrder>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/orders"
        emitAll(
            db.collection("users").document(userId).collection("orders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        TradeOrder::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    throw handleStreamCatch<List<TradeOrder>>(error, userId, path)
                }
        )
    }

    fun observeStrategies(userId: String): Flow<List<BotStrategy>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/strategies"
        emitAll(
            db.collection("users").document(userId).collection("strategies")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        BotStrategy::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    throw handleStreamCatch<List<BotStrategy>>(error, userId, path)
                }
        )
    }

    fun observeBacktests(userId: String): Flow<List<BacktestResult>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/backtests"
        emitAll(
            db.collection("users").document(userId).collection("backtests")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        BacktestResult::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    throw handleStreamCatch<List<BacktestResult>>(error, userId, path)
                }
        )
    }

    fun observeSignalScans(userId: String): Flow<List<SignalScanRecord>> = flow {
        require(userId.isNotBlank())
        val path = "users/$userId/signal_scans"
        emitAll(
            db.collection("users").document(userId).collection("signal_scans")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(
                        SignalScanRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    throw handleStreamCatch<List<SignalScanRecord>>(error, userId, path)
                }
        )
    }

    suspend fun ensureAccountInitialized(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val accountRef = db.collection("users").document(uid)
            .collection("accounts").document(PRIMARY_ACCOUNT_ID)
        return try {
            val snap = accountRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "cashBalance" to 100_000.0,
                    "initialCapital" to 100_000.0,
                    "realizedPnl" to 0.0,
                    "maxDailyDrawdownPct" to 10.0,
                    "defaultRiskPerTradePct" to 2.0,
                    "killSwitchEnabled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                accountRef.set(payload).await()
                seedDefaultInstitutionalBots(uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, accountRef.path)
            Result.failure(e)
        }
    }

    private suspend fun seedDefaultInstitutionalBots(uid: String) {
        val stratCol = db.collection("users").document(uid).collection("strategies")
        val existing = stratCol.limit(1).get().await()
        if (!existing.isEmpty) return

        val defaults = listOf(
            BotStrategy(
                userId = uid,
                name = "Nautilus EMA Trend Alpha",
                engine = StrategyEngine.NAUTILUS.name,
                symbol = "BTC/USDT",
                timeframe = "15m",
                fastPeriod = 9L,
                slowPeriod = 21L,
                rsiBuyThreshold = 35.0,
                rsiSellThreshold = 68.0,
                stopLossPct = 2.0,
                takeProfitPct = 5.0,
                riskPerTradePct = 10.0,
                active = false,
                notes = "Institutional EMA 9/21 crossover with ATR volatility protection"
            ),
            BotStrategy(
                userId = uid,
                name = "Freqtrade RSI BB Reversion",
                engine = StrategyEngine.FREQTRADE.name,
                symbol = "ETH/USDT",
                timeframe = "15m",
                fastPeriod = 7L,
                slowPeriod = 21L,
                rsiBuyThreshold = 30.0,
                rsiSellThreshold = 72.0,
                stopLossPct = 1.8,
                takeProfitPct = 3.8,
                riskPerTradePct = 8.0,
                active = false,
                notes = "Mean-reversion scalp on Bollinger Band extremes + RSI"
            ),
            BotStrategy(
                userId = uid,
                name = "Qlib Alpha158 Multi-Factor",
                engine = StrategyEngine.QLIB.name,
                symbol = "NVDA",
                timeframe = "1h",
                fastPeriod = 8L,
                slowPeriod = 24L,
                rsiBuyThreshold = 34.0,
                rsiSellThreshold = 70.0,
                stopLossPct = 2.5,
                takeProfitPct = 6.0,
                riskPerTradePct = 12.0,
                active = false,
                notes = "Cross-factor momentum and mean-reversion Z-score ranking"
            )
        )
        for (bot in defaults) {
            val docRef = stratCol.document()
            docRef.set(strategyCreateMap(uid, bot)).await()
        }
    }

    suspend fun executePaperOrder(
        symbol: String,
        assetClass: AssetClass,
        side: String,
        orderType: String,
        quantity: Double,
        executionPrice: Double,
        limitPrice: Double?,
        leverage: Double,
        stopLoss: Double?,
        takeProfit: Double?,
        strategyName: String,
        source: String,
        trailingStopPct: Double? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/orders"
        return try {
            val uid = requireUserId()
            require(symbol.isNotBlank() && symbol.length <= 24) { "Invalid symbol" }
            require(quantity > 0.0) { "Quantity must be positive" }
            require(executionPrice > 0.0) { "Execution price must be positive" }
            require(leverage in 1.0..20.0) { "Leverage must be between 1x and 20x" }
            if (orderType != "MARKET") {
                require(limitPrice != null && limitPrice > 0.0) { "Trigger price must be positive for $orderType orders" }
            }
            if (trailingStopPct != null) {
                require(trailingStopPct in 0.1..50.0) { "Trailing stop must be between 0.1% and 50%" }
            }

            val spreadBps = MarketCatalog.find(symbol).defaultSpreadBps
            val fillEstimate = if (orderType == "MARKET") {
                ExecutionCostModel.estimateEntryFill(
                    assetClass = assetClass,
                    side = side,
                    orderType = orderType,
                    rawPrice = executionPrice,
                    quantity = quantity,
                    spreadBps = spreadBps
                )
            } else null
            val effectiveFillPrice = fillEstimate?.fillPrice ?: executionPrice
            val entryFeeUsd = fillEstimate?.feeUsd ?: 0.0
            val fillRefPrice = if (orderType == "MARKET") effectiveFillPrice else (limitPrice ?: executionPrice)
            validateSlTpDirection(side = side, refPrice = fillRefPrice, stopLoss = stopLoss, takeProfit = takeProfit)

            val accountRef = db.collection("users").document(uid)
                .collection("accounts").document(PRIMARY_ACCOUNT_ID)
            val accountSnap = accountRef.get().await()
            val account = accountSnap.toObject(
                PaperAccount::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: PaperAccount(userId = uid, cashBalance = 100_000.0)

            if (account.killSwitchEnabled) {
                return Result.failure(IllegalStateException("Risk Kill-Switch is active. Disable it in Risk settings before placing orders."))
            }

            val requiredMargin = (quantity * fillRefPrice) / leverage
            val totalUpfront = requiredMargin + entryFeeUsd
            if (totalUpfront > account.cashBalance) {
                return Result.failure(
                    IllegalStateException(
                        "Insufficient buying power. Required $${String.format("%.2f", totalUpfront)} (incl. $${String.format("%.2f", entryFeeUsd)} fee), available $${String.format("%.2f", account.cashBalance)}."
                    )
                )
            }

            val cleanStrategy = strategyName.take(64).ifBlank { "Manual" }
            val orderStatus = if (orderType == "MARKET") "FILLED" else "PENDING"
            val orderRef = db.collection("users").document(uid).collection("orders").document()
            path = orderRef.path
            val orderPayload = mapOf(
                "userId" to uid,
                "symbol" to symbol,
                "assetClass" to assetClass.name,
                "side" to side,
                "orderType" to orderType,
                "quantity" to quantity,
                "limitPrice" to if (orderType == "MARKET") null else limitPrice,
                "fillPrice" to if (orderStatus == "FILLED") effectiveFillPrice else null,
                "stopLoss" to stopLoss,
                "takeProfit" to takeProfit,
                "strategyName" to cleanStrategy,
                "leverage" to leverage,
                "status" to orderStatus,
                "source" to source,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(orderRef, orderPayload)

            if (orderStatus == "FILLED") {
                val posRef = db.collection("users").document(uid).collection("positions").document()
                val posSide = if (side == "BUY") "LONG" else "SHORT"
                val effectiveSl = stopLoss ?: trailingStopPct?.let { pct ->
                    if (posSide == "LONG") effectiveFillPrice * (1.0 - pct / 100.0)
                    else effectiveFillPrice * (1.0 + pct / 100.0)
                }
                val posPayload = mapOf(
                    "userId" to uid,
                    "symbol" to symbol,
                    "assetClass" to assetClass.name,
                    "side" to posSide,
                    "quantity" to quantity,
                    "entryPrice" to effectiveFillPrice,
                    "leverage" to leverage,
                    "stopLoss" to effectiveSl,
                    "takeProfit" to takeProfit,
                    "trailingStopPct" to trailingStopPct,
                    "peakPrice" to if (trailingStopPct != null) effectiveFillPrice else null,
                    "strategyName" to cleanStrategy,
                    "status" to "OPEN",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                batch.set(posRef, posPayload)
                batch.update(
                    accountRef,
                    mapOf(
                        "cashBalance" to (account.cashBalance - requiredMargin - entryFeeUsd).coerceAtLeast(0.0),
                        "realizedPnl" to (account.realizedPnl - entryFeeUsd),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun closePosition(
        position: Position,
        currentPrice: Double,
        closeReason: String = "MANUAL"
    ): Result<Double> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/positions/${position.id}"
        return try {
            val uid = requireUserId()
            require(position.id.isNotBlank()) { "Position ID missing" }
            require(position.status == "OPEN") { "Position already closed" }
            require(currentPrice > 0.0) { "Invalid close price" }
            val safeReason = if (closeReason in setOf("MANUAL", "STOP_LOSS", "TAKE_PROFIT", "TRAILING_STOP")) {
                closeReason
            } else {
                "MANUAL"
            }

            val accountRef = db.collection("users").document(uid)
                .collection("accounts").document(PRIMARY_ACCOUNT_ID)
            val posRef = db.collection("users").document(uid)
                .collection("positions").document(position.id)
            path = posRef.path

            val accountSnap = accountRef.get().await()
            val account = accountSnap.toObject(
                PaperAccount::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: throw IllegalStateException("Account missing")

            val spec = MarketCatalog.find(position.symbol)
            val exitEstimate = ExecutionCostModel.estimateExitFill(
                assetClass = AssetClass.fromRaw(position.assetClass),
                positionSide = position.side,
                closeReason = safeReason,
                rawPrice = currentPrice,
                quantity = position.quantity,
                spreadBps = spec.defaultSpreadBps
            )
            val effectiveExitPrice = exitEstimate.fillPrice
            val grossPnl = position.unrealizedPnl(effectiveExitPrice)
            val netPnl = grossPnl - exitEstimate.feeUsd
            val marginReleased = position.marginUsedUsd()
            val newCash = (account.cashBalance + marginReleased + netPnl).coerceAtLeast(0.0)

            val closeOrderRef = db.collection("users").document(uid).collection("orders").document()
            val closeSide = if (position.side == "LONG") "SELL" else "BUY"
            val closeOrderPayload = mapOf(
                "userId" to uid,
                "symbol" to position.symbol,
                "assetClass" to position.assetClass,
                "side" to closeSide,
                "orderType" to if (safeReason == "TAKE_PROFIT") "LIMIT" else "MARKET",
                "quantity" to position.quantity,
                "fillPrice" to effectiveExitPrice,
                "strategyName" to position.strategyName.take(64).ifBlank { "Manual" },
                "leverage" to position.leverage,
                "status" to "FILLED",
                "source" to if (safeReason == "MANUAL") "MANUAL" else "BOT",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.update(
                posRef,
                mapOf(
                    "status" to "CLOSED",
                    "exitPrice" to effectiveExitPrice,
                    "realizedPnl" to netPnl,
                    "closeReason" to safeReason,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                accountRef,
                mapOf(
                    "cashBalance" to newCash,
                    "realizedPnl" to (account.realizedPnl + netPnl),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(closeOrderRef, closeOrderPayload)
            batch.commit().await()
            Result.success(netPnl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun partialClosePosition(
        position: Position,
        fraction: Double,
        currentPrice: Double
    ): Result<Double> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/positions/${position.id}"
        return try {
            val uid = requireUserId()
            require(position.id.isNotBlank()) { "Position ID missing" }
            require(position.status == "OPEN") { "Position already closed" }
            require(currentPrice > 0.0) { "Invalid close price" }
            val safeFraction = fraction.coerceIn(0.05, 0.99)
            val closeQty = position.quantity * safeFraction
            val remainingQty = position.quantity - closeQty
            require(closeQty > 0.0 && remainingQty > 1e-8) { "Remaining size too small; use full Close" }

            val accountRef = db.collection("users").document(uid)
                .collection("accounts").document(PRIMARY_ACCOUNT_ID)
            val posRef = db.collection("users").document(uid)
                .collection("positions").document(position.id)
            path = posRef.path

            val accountSnap = accountRef.get().await()
            val account = accountSnap.toObject(
                PaperAccount::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: throw IllegalStateException("Account missing")

            val spec = MarketCatalog.find(position.symbol)
            val exitEstimate = ExecutionCostModel.estimateExitFill(
                assetClass = AssetClass.fromRaw(position.assetClass),
                positionSide = position.side,
                closeReason = "MANUAL",
                rawPrice = currentPrice,
                quantity = closeQty,
                spreadBps = spec.defaultSpreadBps
            )
            val effectiveExitPrice = exitEstimate.fillPrice
            val priceDelta = if (position.side == "LONG") {
                effectiveExitPrice - position.entryPrice
            } else {
                position.entryPrice - effectiveExitPrice
            }
            val grossPnl = priceDelta * closeQty
            val netPnl = grossPnl - exitEstimate.feeUsd
            val marginReleased = (closeQty * position.entryPrice) / position.leverage.coerceAtLeast(1.0)
            val newCash = (account.cashBalance + marginReleased + netPnl).coerceAtLeast(0.0)
            val cumulativeRealized = (position.realizedPnl ?: 0.0) + netPnl

            val partialOrderRef = db.collection("users").document(uid).collection("orders").document()
            val closeSide = if (position.side == "LONG") "SELL" else "BUY"
            val pctLabel = "${(safeFraction * 100.0).toInt()}%"
            val partialOrderPayload = mapOf(
                "userId" to uid,
                "symbol" to position.symbol,
                "assetClass" to position.assetClass,
                "side" to closeSide,
                "orderType" to "MARKET",
                "quantity" to closeQty,
                "fillPrice" to effectiveExitPrice,
                "strategyName" to "${position.strategyName.take(54).ifBlank { "Manual" }} ($pctLabel)".take(64),
                "leverage" to position.leverage,
                "status" to "FILLED",
                "source" to "MANUAL",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.update(
                posRef,
                mapOf(
                    "quantity" to remainingQty,
                    "realizedPnl" to cumulativeRealized,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                accountRef,
                mapOf(
                    "cashBalance" to newCash,
                    "realizedPnl" to (account.realizedPnl + netPnl),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(partialOrderRef, partialOrderPayload)
            batch.commit().await()
            Result.success(netPnl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePositionProtection(
        position: Position,
        stopLoss: Double?,
        takeProfit: Double?,
        trailingStopPct: Double?,
        currentMarkPrice: Double?
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/positions/${position.id}"
        return try {
            val uid = requireUserId()
            require(position.id.isNotBlank() && position.status == "OPEN") { "Position must be OPEN" }
            if (stopLoss != null) require(stopLoss > 0.0) { "Stop-Loss must be positive" }
            if (takeProfit != null) require(takeProfit > 0.0) { "Take-Profit must be positive" }
            if (trailingStopPct != null) require(trailingStopPct in 0.1..50.0) { "Trailing stop must be 0.1%–50%" }

            val sideOrder = if (position.side == "LONG") "BUY" else "SELL"
            val refPrice = currentMarkPrice?.takeIf { it > 0.0 } ?: position.entryPrice
            validateSlTpDirection(side = sideOrder, refPrice = refPrice, stopLoss = stopLoss, takeProfit = takeProfit)

            val posRef = db.collection("users").document(uid)
                .collection("positions").document(position.id)
            path = posRef.path

            val peakAnchor = if (trailingStopPct != null) {
                if (position.side == "LONG") maxOf(position.entryPrice, refPrice)
                else minOf(position.entryPrice, refPrice)
            } else null

            val effectiveSl = stopLoss ?: trailingStopPct?.let { pct ->
                if (position.side == "LONG") peakAnchor!! * (1.0 - pct / 100.0)
                else peakAnchor!! * (1.0 + pct / 100.0)
            }

            val updates = mapOf<String, Any>(
                "stopLoss" to (effectiveSl ?: FieldValue.delete()),
                "takeProfit" to (takeProfit ?: FieldValue.delete()),
                "trailingStopPct" to (trailingStopPct ?: FieldValue.delete()),
                "peakPrice" to (peakAnchor ?: FieldValue.delete()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            posRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun syncTrailingStopWatermark(
        position: Position,
        newPeakPrice: Double,
        newStopLoss: Double
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/positions/${position.id}"
        return try {
            val uid = requireUserId()
            require(position.id.isNotBlank() && position.status == "OPEN")
            require(newPeakPrice > 0.0 && newStopLoss > 0.0)
            val posRef = db.collection("users").document(uid)
                .collection("positions").document(position.id)
            path = posRef.path
            posRef.update(
                mapOf(
                    "peakPrice" to newPeakPrice,
                    "stopLoss" to newStopLoss,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePendingOrder(
        order: TradeOrder,
        newLimitPrice: Double,
        newQuantity: Double,
        newStopLoss: Double?,
        newTakeProfit: Double?
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/orders/${order.id}"
        return try {
            val uid = requireUserId()
            require(order.id.isNotBlank() && order.status == "PENDING") { "Order is no longer pending" }
            require(newLimitPrice > 0.0) { "Trigger price must be positive" }
            require(newQuantity > 0.0) { "Quantity must be positive" }
            validateSlTpDirection(side = order.side, refPrice = newLimitPrice, stopLoss = newStopLoss, takeProfit = newTakeProfit)

            val accountRef = db.collection("users").document(uid)
                .collection("accounts").document(PRIMARY_ACCOUNT_ID)
            val account = accountRef.get().await().toObject(
                PaperAccount::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: throw IllegalStateException("Account missing")

            val requiredMargin = (newQuantity * newLimitPrice) / order.leverage.coerceAtLeast(1.0)
            if (requiredMargin > account.cashBalance) {
                return Result.failure(
                    IllegalStateException("Insufficient cash balance for updated order margin ($${String.format("%.2f", requiredMargin)})")
                )
            }

            val orderRef = db.collection("users").document(uid)
                .collection("orders").document(order.id)
            path = orderRef.path
            orderRef.update(
                mapOf<String, Any>(
                    "limitPrice" to newLimitPrice,
                    "quantity" to newQuantity,
                    "stopLoss" to (newStopLoss ?: FieldValue.delete()),
                    "takeProfit" to (newTakeProfit ?: FieldValue.delete()),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelPendingOrder(orderId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/orders/$orderId"
        return try {
            val uid = requireUserId()
            require(orderId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("orders").document(orderId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "status" to "CANCELLED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun fillPendingOrder(order: TradeOrder, fillPrice: Double): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/orders/${order.id}"
        return try {
            val uid = requireUserId()
            require(order.id.isNotBlank() && order.status == "PENDING")
            val accountRef = db.collection("users").document(uid)
                .collection("accounts").document(PRIMARY_ACCOUNT_ID)
            val orderRef = db.collection("users").document(uid).collection("orders").document(order.id)
            path = orderRef.path
            val account = accountRef.get().await().toObject(
                PaperAccount::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Account missing"))

            val spec = MarketCatalog.find(order.symbol)
            val fillEstimate = ExecutionCostModel.estimateEntryFill(
                assetClass = AssetClass.fromRaw(order.assetClass),
                side = order.side,
                orderType = order.orderType,
                rawPrice = fillPrice,
                quantity = order.quantity,
                spreadBps = spec.defaultSpreadBps
            )
            val effectiveFillPrice = fillEstimate.fillPrice
            val entryFeeUsd = fillEstimate.feeUsd

            val requiredMargin = (order.quantity * effectiveFillPrice) / order.leverage.coerceAtLeast(1.0)
            if (requiredMargin + entryFeeUsd > account.cashBalance) {
                return Result.failure(IllegalStateException("Insufficient cash to fill ${order.orderType.lowercase()} order (incl. $${String.format("%.2f", entryFeeUsd)} fee)"))
            }

            val posRef = db.collection("users").document(uid).collection("positions").document()
            val posSide = if (order.side == "BUY") "LONG" else "SHORT"
            val stratLabel = order.strategyName.take(64).ifBlank {
                if (order.orderType == "STOP") "Stop Trigger" else "Limit Fill"
            }
            val posPayload = mapOf(
                "userId" to uid,
                "symbol" to order.symbol,
                "assetClass" to order.assetClass,
                "side" to posSide,
                "quantity" to order.quantity,
                "entryPrice" to effectiveFillPrice,
                "leverage" to order.leverage,
                "stopLoss" to order.stopLoss,
                "takeProfit" to order.takeProfit,
                "strategyName" to stratLabel,
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.update(
                orderRef,
                mapOf(
                    "status" to "FILLED",
                    "fillPrice" to effectiveFillPrice,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(posRef, posPayload)
            batch.update(
                accountRef,
                mapOf(
                    "cashBalance" to (account.cashBalance - requiredMargin - entryFeeUsd).coerceAtLeast(0.0),
                    "realizedPnl" to (account.realizedPnl - entryFeeUsd),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun validateSlTpDirection(
        side: String,
        refPrice: Double,
        stopLoss: Double?,
        takeProfit: Double?
    ) {
        if (stopLoss != null) {
            require(stopLoss > 0.0) { "Stop-Loss must be positive" }
            if (side == "BUY") {
                require(stopLoss < refPrice) { "For BUY / LONG, Stop-Loss must be below trigger/entry price" }
            } else {
                require(stopLoss > refPrice) { "For SELL / SHORT, Stop-Loss must be above trigger/entry price" }
            }
        }
        if (takeProfit != null) {
            require(takeProfit > 0.0) { "Take-Profit must be positive" }
            if (side == "BUY") {
                require(takeProfit > refPrice) { "For BUY / LONG, Take-Profit must be above trigger/entry price" }
            } else {
                require(takeProfit < refPrice) { "For SELL / SHORT, Take-Profit must be below trigger/entry price" }
            }
        }
    }

    suspend fun saveStrategy(strategy: BotStrategy): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/strategies"
        return try {
            val uid = requireUserId()
            require(strategy.name.isNotBlank() && strategy.name.length <= 80)
            val colRef = db.collection("users").document(uid).collection("strategies")
            val docRef = if (strategy.id.isNotBlank()) colRef.document(strategy.id) else colRef.document()
            path = docRef.path

            if (strategy.id.isNotBlank()) {
                val updates = mapOf(
                    "name" to strategy.name.take(80),
                    "engine" to strategy.engine,
                    "symbol" to strategy.symbol,
                    "timeframe" to strategy.timeframe,
                    "fastPeriod" to strategy.fastPeriod.coerceIn(2L, 100L),
                    "slowPeriod" to strategy.slowPeriod.coerceIn(5L, 250L),
                    "rsiBuyThreshold" to strategy.rsiBuyThreshold.coerceIn(5.0, 60.0),
                    "rsiSellThreshold" to strategy.rsiSellThreshold.coerceIn(40.0, 95.0),
                    "stopLossPct" to strategy.stopLossPct.coerceIn(0.2, 50.0),
                    "takeProfitPct" to strategy.takeProfitPct.coerceIn(0.2, 200.0),
                    "riskPerTradePct" to strategy.riskPerTradePct.coerceIn(0.5, 50.0),
                    "active" to strategy.active,
                    "lastSharpe" to strategy.lastSharpe,
                    "lastReturnPct" to strategy.lastReturnPct,
                    "lastWinRatePct" to strategy.lastWinRatePct,
                    "notes" to strategy.notes?.take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updates).await()
            } else {
                docRef.set(strategyCreateMap(uid, strategy)).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleStrategyActive(strategyId: String, active: Boolean): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/strategies/$strategyId"
        return try {
            val uid = requireUserId()
            require(strategyId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("strategies").document(strategyId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStrategy(strategyId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/strategies/$strategyId"
        return try {
            val uid = requireUserId()
            require(strategyId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("strategies").document(strategyId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveBacktestResult(
        result: BacktestResult,
        strategyIdToUpdate: String? = null
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/backtests"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("backtests").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "strategyName" to result.strategyName.take(80).ifBlank { "Backtest" },
                "engine" to result.engine,
                "symbol" to result.symbol.take(24),
                "timeframe" to result.timeframe.take(10),
                "totalReturnPct" to result.totalReturnPct,
                "sharpeRatio" to result.sharpeRatio,
                "sortinoRatio" to result.sortinoRatio,
                "maxDrawdownPct" to abs(result.maxDrawdownPct),
                "winRatePct" to result.winRatePct.coerceIn(0.0, 100.0),
                "profitFactor" to result.profitFactor.coerceAtLeast(0.0),
                "totalTrades" to result.totalTrades.coerceAtLeast(0L),
                "equityCurveSummary" to result.equityCurveSummary.take(60),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val batch = db.batch()
            batch.set(docRef, payload)
            if (!strategyIdToUpdate.isNullOrBlank()) {
                val stratRef = db.collection("users").document(uid)
                    .collection("strategies").document(strategyIdToUpdate)
                batch.update(
                    stratRef,
                    mapOf(
                        "lastSharpe" to result.sharpeRatio,
                        "lastReturnPct" to result.totalReturnPct,
                        "lastWinRatePct" to result.winRatePct.coerceIn(0.0, 100.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSignalScans(records: List<SignalScanRecord>): Result<Unit> {
        if (records.isEmpty()) return Result.success(Unit)
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/signal_scans"
        return try {
            val uid = requireUserId()
            val colRef = db.collection("users").document(uid).collection("signal_scans")
            for (chunk in records.chunked(25)) {
                val batch = db.batch()
                for (r in chunk) {
                    val docRef = colRef.document()
                    path = docRef.path
                    val payload = mapOf(
                        "userId" to uid,
                        "symbol" to r.symbol.take(24).ifBlank { "EUR/USD" },
                        "assetClass" to r.assetClass,
                        "timeframe" to r.timeframe.take(10).ifBlank { "5m" },
                        "signal" to r.signal,
                        "confidencePct" to r.confidencePct.coerceIn(0L, 100L),
                        "confluenceCount" to r.confluenceCount.coerceIn(0L, 11L),
                        "backtestAccuracyPct" to r.backtestAccuracyPct.coerceIn(0.0, 100.0),
                        "totalSignalsTested" to r.totalSignalsTested.coerceAtLeast(0L),
                        "winningSignals" to r.winningSignals.coerceAtLeast(0L),
                        "entryPrice" to r.entryPrice.coerceAtLeast(0.0001),
                        "stopLoss" to r.stopLoss.coerceAtLeast(0.0001),
                        "takeProfit" to r.takeProfit.coerceAtLeast(0.0001),
                        "sharpeRatio" to r.sharpeRatio,
                        "profitFactor" to r.profitFactor.coerceAtLeast(0.0),
                        "nautilusVote" to r.nautilusVote,
                        "freqtradeVote" to r.freqtradeVote,
                        "jesseVote" to r.jesseVote,
                        "qlibVote" to r.qlibVote,
                        "backtestingPyVote" to r.backtestingPyVote,
                        "dayTraderVote" to r.dayTraderVote,
                        "tradingAgentsVote" to r.tradingAgentsVote,
                        "aiTraderVote" to r.aiTraderVote,
                        "tradingBotVote" to r.tradingBotVote,
                        "xTechnicalVote" to r.xTechnicalVote,
                        "mlForexVote" to r.mlForexVote,
                        "mlForecastUpPct" to r.mlForecastUpPct.coerceIn(0.0, 100.0),
                        "timeMachineWinProbPct" to r.timeMachineWinProbPct.coerceIn(0.0, 100.0),
                        "newsImpactLevel" to r.newsImpactLevel.ifBlank { "CALM" },
                        "newsHeadline" to r.newsHeadline.take(120),
                        "equityCurveSummary" to r.equityCurveSummary.take(45),
                        "qualified90Pct" to r.qualified90Pct,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    batch.set(docRef, payload)
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSignalScan(scanId: String): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/signal_scans/$scanId"
        return try {
            val uid = requireUserId()
            require(scanId.isNotBlank())
            val docRef = db.collection("users").document(uid).collection("signal_scans").document(scanId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateRiskSettings(
        maxDailyDrawdownPct: Double,
        defaultRiskPerTradePct: Double,
        killSwitchEnabled: Boolean
    ): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/accounts/$PRIMARY_ACCOUNT_ID"
        return try {
            val uid = requireUserId()
            val accountRef = db.collection("users").document(uid)
                .collection("accounts").document(PRIMARY_ACCOUNT_ID)
            path = accountRef.path
            accountRef.update(
                mapOf(
                    "maxDailyDrawdownPct" to maxDailyDrawdownPct.coerceIn(1.0, 50.0),
                    "defaultRiskPerTradePct" to defaultRiskPerTradePct.coerceIn(0.25, 25.0),
                    "killSwitchEnabled" to killSwitchEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetPaperAccount(initialCapital: Double = 100_000.0): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/accounts/$PRIMARY_ACCOUNT_ID"
        return try {
            val uid = requireUserId()
            val accountRef = db.collection("users").document(uid)
                .collection("accounts").document(PRIMARY_ACCOUNT_ID)
            path = accountRef.path
            val openPositions = db.collection("users").document(uid)
                .collection("positions").whereEqualTo("status", "OPEN").get().await()
            val batch = db.batch()
            for (doc in openPositions.documents) {
                batch.update(
                    doc.reference,
                    mapOf(
                        "status" to "CLOSED",
                        "exitPrice" to (doc.getDouble("entryPrice") ?: 0.0),
                        "realizedPnl" to 0.0,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.update(
                accountRef,
                mapOf(
                    "cashBalance" to initialCapital,
                    "initialCapital" to initialCapital,
                    "realizedPnl" to 0.0,
                    "killSwitchEnabled" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun strategyCreateMap(uid: String, strategy: BotStrategy): Map<String, Any> {
        @Suppress("UNCHECKED_CAST")
        return mapOf(
            "userId" to uid,
            "name" to strategy.name.take(80).ifBlank { "Quant Strategy" },
            "engine" to strategy.engine,
            "symbol" to strategy.symbol.take(24),
            "timeframe" to strategy.timeframe.take(10),
            "fastPeriod" to strategy.fastPeriod.coerceIn(2L, 100L),
            "slowPeriod" to strategy.slowPeriod.coerceIn(5L, 250L),
            "rsiBuyThreshold" to strategy.rsiBuyThreshold.coerceIn(5.0, 60.0),
            "rsiSellThreshold" to strategy.rsiSellThreshold.coerceIn(40.0, 95.0),
            "stopLossPct" to strategy.stopLossPct.coerceIn(0.2, 50.0),
            "takeProfitPct" to strategy.takeProfitPct.coerceIn(0.2, 200.0),
            "riskPerTradePct" to strategy.riskPerTradePct.coerceIn(0.5, 50.0),
            "active" to strategy.active,
            "lastSharpe" to strategy.lastSharpe,
            "lastReturnPct" to strategy.lastReturnPct,
            "lastWinRatePct" to strategy.lastWinRatePct,
            "notes" to strategy.notes?.take(500),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null } as Map<String, Any>
    }
}
