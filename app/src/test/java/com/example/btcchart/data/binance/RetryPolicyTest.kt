package com.example.btcchart.data.binance

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class RetryPolicyTest {
    @Test
    fun transientIoFailuresAreRetryable() {
        assertTrue(isRetryableIo(IOException("timeout")))
    }

    @Test
    fun dnsAndTlsFailuresAreTerminal() {
        assertFalse(isRetryableIo(UnknownHostException("no dns")))
        assertFalse(isRetryableIo(SSLException("bad cert")))
    }
}
