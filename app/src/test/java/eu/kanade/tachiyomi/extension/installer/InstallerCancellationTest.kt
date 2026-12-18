package eu.kanade.tachiyomi.extension.installer

import android.content.Context
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.extension.util.ExtensionInstaller
import eu.kanade.tachiyomi.network.NetworkHelper
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.Call
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.io.IOException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class InstallerCancellationTest {
    @Test
    fun `a cancelled request and its collector cannot own the retry`(@TempDir dir: File) = runBlocking {
        val calls = LinkedBlockingQueue<Call>()
        val release = java.util.concurrent.CountDownLatch(1)
        val client = OkHttpClient.Builder().addInterceptor {
            calls.add(it.call())
            release.await(10, TimeUnit.SECONDS)
            throw IOException("closed")
        }.build()
        val context = mockk<Context>()
        every { context.cacheDir } returns dir
        val network = mockk<NetworkHelper>()
        every { network.client } returns client
        val installer = ExtensionInstaller(context, mockk<BasePreferences>(relaxed = true), network)
        val extension = mockk<Extension.Available>()
        every { extension.pkgName } returns "example.extension"
        fun start() = installer.downloadAndInstall("https://example.invalid/test.apk", extension)
        try {
            val first = start()
            val a = checkNotNull(calls.poll(5, TimeUnit.SECONDS))
            installer.cancelInstall(extension.pkgName)
            assertTrue(a.isCanceled())
            val retry = start()
            val b = checkNotNull(calls.poll(5, TimeUnit.SECONDS))
            assertEquals(InstallStep.Idle, withTimeout(5000) { first.first() })
            assertTrue(!b.isCanceled())
            installer.cancelInstall(extension.pkgName)
            assertTrue(b.isCanceled())
            assertEquals(InstallStep.Idle, withTimeout(5000) { retry.first() })
        } finally {
            release.countDown()
        }
    }

    @Test
    fun `an unknown or expired operation cannot cancel the current installation`() {
        val active = Installer.Entry(12, mockk())
        val queued = Installer.Entry(-23, mockk())
        assertNull(Installer.cancellationTarget(13, emptyList(), active))
        assertSame(queued, Installer.cancellationTarget(-23, listOf(queued), active))
        assertSame(active, Installer.cancellationTarget(12, listOf(queued), active))
        assertNull(Installer.cancellationTarget(12, emptyList(), queued))
    }
}
