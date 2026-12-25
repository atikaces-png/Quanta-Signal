package com.example.engine

import com.example.model.AssetClass
import kotlin.math.max

data class FillCostEstimate(
    val rawPrice: Double,
    val fillPrice: Double,
    val notionalUsd: Double,
    val slippageBps: Double,
    val slippageUsd: Double,
    val feeBps: Double,
    val feeUsd: Double,
    val isMaker: Boolean
) {
    val totalFrictionUsd: Double get() = slippageUsd + feeUsd
    val totalBps: Double get() = slippageBps + feeBps
}

/**
 * Single source of truth for simulated paper-trading commissions and slippage.
 * Aligned with SignalScannerEngine round-trip asset-class friction assumptions.
 */
object ExecutionCostModel {

    fun takerFeeBps(assetClass: AssetClass): Double = when (assetClass) {
        AssetClass.CRYPTO -> 5.0
        AssetClass.FOREX -> 0.4
        AssetClass.STOCKS -> 0.8
    }

    fun makerFeeBps(assetClass: AssetClass): Double = when (assetClass) {
        AssetClass.CRYPTO -> 2.0
        AssetClass.FOREX -> 0.2
        AssetClass.STOCKS -> 0.4
    }

    fun marketSlippageBps(assetClass: AssetClass, spreadBps: Double = 0.0): Double {
        val base = when (assetClass) {
            AssetClass.CRYPTO -> 2.0
            AssetClass.FOREX -> 0.6
            AssetClass.STOCKS -> 0.8
        }
        val halfSpread = max(spreadBps, 0.0) * 0.5
        return (base + halfSpread * 0.35).coerceAtMost(15.0)
    }

    /**
     * Estimates entry fill price (with adverse slippage on MARKET/STOP orders) and commission.
     * LIMIT orders act as passive maker fills with zero slippage and maker fee rate.
     */
    fun estimateEntryFill(
        assetClass: AssetClass,
        side: String,
        orderType: String,
        rawPrice: Double,
        quantity: Double,
        spreadBps: Double = 0.0
    ): FillCostEstimate {
        val safePrice = rawPrice.coerceAtLeast(1e-8)
        val safeQty = quantity.coerceAtLeast(0.0)
        val isMaker = orderType.equals("LIMIT", ignoreCase = true)
        val slipBps = if (isMaker) 0.0 else marketSlippageBps(assetClass, spreadBps)
        val feeBps = if (isMaker) makerFeeBps(assetClass) else takerFeeBps(assetClass)

        val adverseMult = if (side.equals("BUY", ignoreCase = true)) {
            1.0 + slipBps / 10_000.0
        } else {
            1.0 - slipBps / 10_000.0
        }
        val fillPrice = (safePrice * adverseMult).coerceAtLeast(1e-8)
        val notional = fillPrice * safeQty
        val slipUsd = (slipBps / 10_000.0) * (safePrice * safeQty)
        val feeUsd = (feeBps / 10_000.0) * notional

        return FillCostEstimate(
            rawPrice = safePrice,
            fillPrice = fillPrice,
            notionalUsd = notional,
            slippageBps = slipBps,
            slippageUsd = slipUsd,
            feeBps = feeBps,
            feeUsd = feeUsd,
            isMaker = isMaker
        )
    }

    /**
     * Estimates exit fill price and commission when closing a position.
     * TAKE_PROFIT closes as a passive limit (maker fee, zero slippage);
     * MANUAL, STOP_LOSS, and TRAILING_STOP execute as aggressive taker fills.
     */
    fun estimateExitFill(
        assetClass: AssetClass,
        positionSide: String,
        closeReason: String,
        rawPrice: Double,
        quantity: Double,
        spreadBps: Double = 0.0
    ): FillCostEstimate {
        val closeOrderSide = if (positionSide.equals("LONG", ignoreCase = true)) "SELL" else "BUY"
        val effectiveType = if (closeReason.equals("TAKE_PROFIT", ignoreCase = true)) "LIMIT" else "MARKET"
        return estimateEntryFill(
            assetClass = assetClass,
            side = closeOrderSide,
            orderType = effectiveType,
            rawPrice = rawPrice,
            quantity = quantity,
            spreadBps = spreadBps
        )
    }

    fun estimateRoundTripCostUsd(
        assetClass: AssetClass,
        orderType: String,
        notionalUsd: Double,
        spreadBps: Double = 0.0
    ): Double {
        val safeNotional = notionalUsd.coerceAtLeast(0.0)
        val entrySlip = if (orderType.equals("LIMIT", ignoreCase = true)) 0.0 else marketSlippageBps(assetClass, spreadBps)
        val entryFee = if (orderType.equals("LIMIT", ignoreCase = true)) makerFeeBps(assetClass) else takerFeeBps(assetClass)
        val exitSlip = marketSlippageBps(assetClass, spreadBps)
        val exitFee = takerFeeBps(assetClass)
        return ((entrySlip + entryFee + exitSlip + exitFee) / 10_000.0) * safeNotional
    }
}
