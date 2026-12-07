package com.example.btcchart.chart.lwc

internal enum class AlertDirection { UP, DOWN }

internal data class SidewayAlert(
    val openTime: Long,
    val direction: AlertDirection,
    val price: Double,
    val isBreakout: Boolean = false,
)