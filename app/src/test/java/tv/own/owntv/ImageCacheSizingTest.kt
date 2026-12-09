package tv.own.owntv

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageCacheSizingTest {

    private val mb = 1024L * 1024

    @Test
    fun `128 MB heap is 10 percent`() {
        assertEquals((128L * mb * 0.10).toLong(), imageMemoryCacheBytes(128L * mb, lowRam = false))
    }

    @Test
    fun `1 GB heap hits the 20 MB cap`() {
        assertEquals(20L * mb, imageMemoryCacheBytes(1024L * mb, lowRam = false))
    }

    @Test
    fun `low-RAM keeps 8 percent capped at 16 MB`() {
        assertEquals((128L * mb * 0.08).toLong(), imageMemoryCacheBytes(128L * mb, lowRam = true))
    }
}
