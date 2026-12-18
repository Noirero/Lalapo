package eu.kanade.tachiyomi.network

import android.webkit.CookieManager
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCookiesTest {
    @Test
    fun reportsSharedCookiesInsteadOfClearingTheParentDomain() {
        val manager = CookieManager.getInstance()
        val page = "https://a.example.com/show/1"
        val shared = "Domain=example.com; Path=/; Secure"
        try {
            manager.setCookie(page, "shared=x; $shared")
            assertTrue(manager.getCookie(page).orEmpty().contains("shared=x"))
            assertFalse(AndroidCookieJar().clearPage(page.toHttpUrl()))
            assertTrue(manager.getCookie("https://b.example.com/").orEmpty().contains("shared=x"))
        } finally {
            manager.setCookie(page, "shared=; Max-Age=0; $shared")
        }
    }

    @Test
    fun clearsMatchingPathsWithoutTouchingOtherPagesOrHosts() {
        val manager = CookieManager.getInstance()
        val jar = AndroidCookieJar()
        val page = "https://a.example.invalid/show/1"
        val other = "https://b.example.invalid/show/1"
        val sibling = "https://a.example.invalid/other"
        try {
            for (path in listOf("/", "/show", "/show/", "/show/1")) {
                manager.setCookie(page, "pref=x; Path=$path; Secure")
            }
            manager.setCookie(other, "pref=x; Path=/")
            manager.setCookie(sibling, "pref=x; Path=/other")
            assertFalse(manager.getCookie(page).isNullOrBlank())
            assertTrue(jar.clearPage(page.toHttpUrl()))
            assertTrue(manager.getCookie(page).isNullOrBlank())
            assertTrue(jar.clearPage(page.toHttpUrl()))
            assertTrue(manager.getCookie(other).orEmpty().contains("pref=x"))
            assertTrue(manager.getCookie(sibling).orEmpty().contains("pref=x"))
        } finally {
            for (url in listOf(page, other, sibling)) jar.clearPage(url.toHttpUrl())
        }
    }
}
