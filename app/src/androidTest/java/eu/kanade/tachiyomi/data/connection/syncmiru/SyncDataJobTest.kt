package eu.kanade.tachiyomi.data.connection.syncmiru

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.testing.TestListenableWorkerBuilder
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyncDataJobTest {
    @Test
    fun workManagerCanConstructSyncDataJobWithTheAppGraph() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext

        val worker = TestListenableWorkerBuilder<SyncDataJob>(context).build()

        assertSame(context, worker.applicationContext)
    }
}
