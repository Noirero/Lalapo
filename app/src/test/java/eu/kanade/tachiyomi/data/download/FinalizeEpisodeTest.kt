package eu.kanade.tachiyomi.data.download

import com.hippo.unifile.UniFile
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class FinalizeEpisodeTest {
    private val parent = mockk<UniFile>()
    private val temp = mockk<UniFile>()
    private val destination = mockk<UniFile>()
    private val file = mockk<UniFile> {
        every { name } returns "One.mkv"
        every { type } returns "video/x-matroska"
        every { isFile } returns true
        every { length() } returns 42L
    }

    init {
        every { temp.listFiles() } returns arrayOf(file)
        every { parent.findFile("episode") } returns null
    }

    private fun finish() = finalizeEpisode(parent, temp, "episode", "One")

    @Test
    fun `a rejected rename can be retried with the same completed file`() {
        every { temp.renameTo("episode") } returns false andThen true
        assertThrows(IllegalStateException::class.java) { finish() }
        every { parent.findFile("episode") } returns null andThen destination
        every { destination.listFiles() } returns arrayOf(file)
        assertSame(destination, finish())
    }

    @Test
    fun `reject empty media and an existing destination before moving anything`() {
        every { file.length() } returns 0L andThen 42L
        assertThrows(IllegalStateException::class.java) { finish() }
        every { parent.findFile("episode") } returns destination
        assertThrows(IllegalStateException::class.java) { finish() }
        verify(exactly = 0) { temp.renameTo(any()) }
    }

    @Test
    fun `a successful rename alone does not prove offline availability`() {
        every { temp.renameTo("episode") } returns true
        every { parent.findFile("episode") } returns null andThen destination
        every { destination.listFiles() } returns emptyArray()
        assertThrows(IllegalStateException::class.java) { finish() }
    }
}
