package com.example.btcchart.domain

enum class Timeframe(val exchangeInterval: String) {
    M1("1m"),
    M5("5m"),
    M15("15m"),
    H1("1h"),
    H4("4h"),
    D1("1d"),
}
