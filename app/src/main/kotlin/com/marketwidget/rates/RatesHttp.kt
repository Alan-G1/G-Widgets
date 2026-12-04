package com.marketwidget.rates

import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset

internal object RatesHttp {
    fun get(address: String, connectTimeoutMs: Int = 10_000, readTimeoutMs: Int = 12_000,
            accept: String = "application/json, application/xml, text/xml, */*",
            userAgent: String = "ALAN-G-RATES/1.1 Android", maxChars: Int = 1024 * 1024): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.useCaches = false
            connection.setRequestProperty("Accept", accept)
            connection.setRequestProperty("User-Agent", userAgent)
            val status = connection.responseCode
            check(status in 200..299) { "HTTP $status" }
            val charset = if (connection.contentType.orEmpty().contains("windows-1251", ignoreCase = true)) {
                Charset.forName("windows-1251")
            } else Charsets.UTF_8
            return connection.inputStream.bufferedReader(charset).use { reader ->
                val body = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    check(body.length + count <= maxChars) { "Response too large" }
                    body.append(buffer, 0, count)
                }
                body.toString()
            }
        } finally {
            connection.disconnect()
        }
    }
}
