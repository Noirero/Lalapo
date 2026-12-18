package eu.kanade.tachiyomi.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

class AndroidCookieJar : CookieJar {

    private val manager = CookieManager.getInstance()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val urlString = url.toString()

        cookies.forEach { manager.setCookie(urlString, it.toString()) }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        return get(url)
    }

    fun get(url: HttpUrl): List<Cookie> {
        val cookies = manager.getCookie(url.toString())

        return if (cookies != null && cookies.isNotEmpty()) {
            cookies.split(";").mapNotNull { Cookie.parse(url, it) }
        } else {
            emptyList()
        }
    }

    fun remove(url: HttpUrl, cookieNames: List<String>? = null, maxAge: Int = -1): Int {
        val urlString = url.toString()
        val cookies = manager.getCookie(urlString) ?: return 0

        fun List<String>.filterNames(): List<String> {
            return if (cookieNames != null) {
                this.filter { it in cookieNames }
            } else {
                this
            }
        }

        return cookies.split(";")
            .map { it.substringBefore("=") }
            .filterNames()
            .onEach { manager.setCookie(urlString, "$it=;Max-Age=$maxAge") }
            .count()
    }

    fun removeAll() {
        manager.removeAllCookies {}
    }

    /** Clear only cookies visible to this page, without guessing a parent domain. */
    fun clearPage(url: HttpUrl): Boolean {
        val address = url.toString()
        val names = manager.getCookie(address).orEmpty().split(';')
            .map { it.substringBefore('=').trim() }
            .filter { it.isNotEmpty() && it.all { char -> char.code in 33..126 } }
            .distinct()
        if (names.isEmpty()) return manager.getCookie(address).isNullOrBlank()

        // CookieManager omits Path. RFC 6265 §5.1.4 allows both /show and /show/ on /show/1.
        val path = url.encodedPath
        val paths = linkedSetOf("/")
        for (i in path.indices) {
            if (path[i] == ';' || i >= 4096 || paths.size * names.size >= 1024) break
            if (i > 0 && path[i] == '/') {
                paths.add(path.substring(0, i))
                paths.add(path.substring(0, i + 1))
            }
        }
        if (';' !in path && path.length <= 4096) paths.add(path)
        val secure = if (url.isHttps) "; Secure" else ""
        for (candidate in paths) {
            for (name in names) {
                manager.setCookie(address, "$name=; Max-Age=0; Path=$candidate$secure")
            }
        }
        return manager.getCookie(address).isNullOrBlank()
    }
}
