package com.abu3lhassan.daydan.settings

import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/**
 * Opens a Google Maps link (short maps.app.goo.gl links included) to find the point it shows.
 * Only https Google hosts are contacted, redirects are followed by hand and checked one by one,
 * and nothing about the person is sent: just the link they pasted.
 */
object MapsLink {
    private const val MAX_HOPS = 6
    private const val MAX_PAGE_BYTES = 1 shl 20
    private val GOOGLE_HOST = Regex("""^([a-z0-9-]+\.)*google\.(com|[a-z]{2}|com?\.[a-z]{2})$""")
    private val LINK = Regex("""https?://\S+""")

    fun isGoogleMaps(url: URL): Boolean {
        if (url.protocol != "https") return false
        val host = url.host.lowercase()
        return host == "maps.app.goo.gl" || host == "goo.gl" || GOOGLE_HOST.matches(host)
    }

    /** The first web link in shared or pasted text. */
    fun linkIn(text: String): String? = LINK.find(text)?.value?.trimEnd('.', ',', ')', '،')

    /** Coordinates the link leads to, or null (not Google, no point, no connection). Blocking: call off the main thread. */
    fun resolve(link: String, allow: (URL) -> Boolean = ::isGoogleMaps): Pair<Double, Double>? {
        var url = runCatching { URL(link) }.getOrNull() ?: return null
        for (hop in 0 until MAX_HOPS) {
            if (!allow(url)) return null
            Places.coordinatesIn(decoded(url.toString()))?.let { return it }
            val c = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 8_000; readTimeout = 8_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) Daydan")
            }
            try {
                val code = c.responseCode
                if (code in 300..399) { url = URL(url, c.getHeaderField("Location") ?: return null); continue }
                if (code !in 200..299) return null
                val page = c.inputStream.use { readUpTo(it, MAX_PAGE_BYTES) }
                return Places.coordinatesIn(page) ?: Places.coordinatesIn(decoded(page))
            } catch (_: java.io.IOException) {
                return null
            } finally {
                c.disconnect()
            }
        }
        return null
    }

    private fun decoded(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    private fun readUpTo(input: InputStream, max: Int): String {
        val buf = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(16 * 1024)
        while (buf.size() < max) {
            val n = input.read(chunk); if (n < 0) break
            buf.write(chunk, 0, n)
        }
        return buf.toString("UTF-8")
    }
}
