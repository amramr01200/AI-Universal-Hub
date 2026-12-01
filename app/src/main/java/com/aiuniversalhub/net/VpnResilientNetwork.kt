package com.aiuniversalhub.net

import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

object VpnResilientNetwork {
    fun buildClient(
        connectSec: Long = 30,
        readSec: Long = 150,
        writeSec: Long = 45,
        callSec: Long = 180
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(connectSec, TimeUnit.SECONDS)
        .readTimeout(readSec, TimeUnit.SECONDS)
        .writeTimeout(writeSec, TimeUnit.SECONDS)
        .callTimeout(callSec, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun executeSyncWithRetry(
        client: OkHttpClient,
        request: Request,
        maxRetries: Int = 3,
        baseDelayMs: Long = 450L
    ): Response {
        var attempt = 0
        var lastException: IOException? = null
        while (attempt <= maxRetries) {
            try {
                return client.newCall(request).execute()
            } catch (ex: IOException) {
                lastException = ex
                if (attempt == maxRetries) break
                try {
                    Thread.sleep(baseDelayMs * (attempt + 1))
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
                attempt++
            }
        }
        throw lastException ?: IOException("Network request failed after VPN retries")
    }

    suspend fun <T> runSuspendWithRetry(
        maxRetries: Int = 3,
        baseDelayMs: Long = 450L,
        block: suspend () -> T
    ): T {
        var attempt = 0
        while (true) {
            try {
                return block()
            } catch (ex: IOException) {
                if (attempt >= maxRetries) throw ex
                delay(baseDelayMs * (attempt + 1))
                attempt++
            }
        }
    }
}
