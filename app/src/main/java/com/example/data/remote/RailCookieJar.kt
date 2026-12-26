package com.example.data.remote

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared thread-safe CookieJar that bridges OkHttp and Android WebView CookieManager
 * so official 12306 WebView logins and Retrofit API calls share the exact same session.
 */
class RailCookieJar : CookieJar {
    private val cookieStore = ConcurrentHashMap<String, MutableMap<String, Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val domainKey = normalizeDomain(url.host)
        val bucket = cookieStore.getOrPut(domainKey) { ConcurrentHashMap() }
        val webCookieManager = safeCookieManager()

        cookies.forEach { cookie ->
            if (cookie.expiresAt < System.currentTimeMillis() || cookie.value.isEmpty()) {
                bucket.remove(cookie.name)
            } else {
                bucket[cookie.name] = cookie
            }
            try {
                webCookieManager?.setCookie("https://${cookie.domain.trimStart('.')}", cookie.toString())
            } catch (_: Throwable) {
                // Ignore WebView CookieManager unavailability in unit tests
            }
        }
        try {
            webCookieManager?.flush()
        } catch (_: Throwable) {
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val domainKey = normalizeDomain(url.host)
        val result = linkedMapOf<String, Cookie>()

        // Load in-memory cookies first
        cookieStore[domainKey]?.values?.forEach { cookie ->
            if (cookie.expiresAt >= now) {
                result[cookie.name] = cookie
            }
        }

        // Overlay latest cookies from WebView CookieManager (authoritative after web login)
        parseWebCookies(url)?.forEach { cookie ->
            result[cookie.name] = cookie
        }
        return result.values.toList()
    }

    fun syncFromWebView(urlString: String = "https://kyfw.12306.cn/") {
        val webCookieManager = safeCookieManager() ?: return
        val rawHeader = try {
            webCookieManager.getCookie(urlString)
        } catch (_: Throwable) {
            null
        } ?: return
        val domainKey = normalizeDomain("kyfw.12306.cn")
        val bucket = cookieStore.getOrPut(domainKey) { ConcurrentHashMap() }
        rawHeader.split(";").forEach { part ->
            val trimmed = part.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx > 0) {
                val name = trimmed.substring(0, eqIdx).trim()
                val value = trimmed.substring(eqIdx + 1).trim()
                if (name.isNotEmpty() && value.isNotEmpty()) {
                    bucket[name] = Cookie.Builder()
                        .name(name)
                        .value(value)
                        .domain("12306.cn")
                        .path("/")
                        .build()
                }
            }
        }
    }

    fun hasAuthCookie(): Boolean {
        syncFromWebView()
        val bucket = cookieStore[normalizeDomain("kyfw.12306.cn")] ?: return false
        return bucket.containsKey("tk") ||
            bucket.containsKey("uKey") ||
            bucket.containsKey("JSESSIONID")
    }

    fun getCookieValue(name: String): String? {
        syncFromWebView()
        return cookieStore[normalizeDomain("kyfw.12306.cn")]?.get(name)?.value
    }

    fun clearAll() {
        cookieStore.clear()
        try {
            safeCookieManager()?.let { manager ->
                manager.removeAllCookies(null)
                manager.flush()
            }
        } catch (_: Throwable) {
        }
    }

    private fun parseWebCookies(url: HttpUrl): List<Cookie>? {
        val webCookieManager = safeCookieManager() ?: return null
        val header = try {
            webCookieManager.getCookie(url.toString())
        } catch (_: Throwable) {
            null
        } ?: return null

        return header.split(";").mapNotNull { part ->
            val trimmed = part.trim()
            val eq = trimmed.indexOf('=')
            if (eq <= 0) return@mapNotNull null
            val name = trimmed.substring(0, eq).trim()
            val value = trimmed.substring(eq + 1).trim()
            if (name.isEmpty()) return@mapNotNull null
            Cookie.Builder()
                .name(name)
                .value(value)
                .domain("12306.cn")
                .path("/")
                .build()
        }
    }

    private fun normalizeDomain(host: String): String {
        val clean = host.lowercase()
        return if (clean.endsWith("12306.cn")) "12306.cn" else clean
    }

    private fun safeCookieManager(): CookieManager? = try {
        CookieManager.getInstance()
    } catch (_: Throwable) {
        null
    }
}
