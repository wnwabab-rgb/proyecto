package app.done.dynamic

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageCacheSizingTest {

    private val mb = 1024L * 1024

    @Test
    fun `128 MB heap is 12 percent`() {
        assertEquals((128L * mb * 0.12).toLong(), imageMemoryCacheBytes(128L * mb, lowRam = false))
    }

    @Test
    fun `1 GB heap hits the 32 MB cap`() {
        assertEquals(32L * mb, imageMemoryCacheBytes(1024L * mb, lowRam = false))
    }

    @Test
    fun `low-RAM keeps 10 percent capped at 20 MB`() {
        assertEquals((128L * mb * 0.10).toLong(), imageMemoryCacheBytes(128L * mb, lowRam = true))
    }
}
