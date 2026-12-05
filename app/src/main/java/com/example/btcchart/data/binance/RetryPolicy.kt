package com.example.btcchart.data.binance

import java.io.IOException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** DNS/TLS/configuration faults do not heal by retrying; transient I/O faults do. */
internal fun isRetryableIo(error: IOException): Boolean = when (error) {
    is UnknownHostException, is SSLException -> false
    else -> true
}

internal fun isRetryable(error: Throwable): Boolean = when (error) {
    is UnknownHostException, is SSLException -> false
    else -> true
}
