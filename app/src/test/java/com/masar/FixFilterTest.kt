package com.masar

import com.masar.data.location.FixFilter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FixFilterTest {

    @Test
    fun `a coarse network fix right after a good gps fix is dropped`() {
        val filter = FixFilter()
        assertTrue(filter.accept(1_000, 5f))
        assertFalse("Wi-Fi à 60 m juste après un GPS à 5 m", filter.accept(1_400, 60f))
        assertTrue(filter.accept(1_500, 6f))
    }

    @Test
    fun `older fixes never replace a newer one`() {
        val filter = FixFilter()
        assertTrue(filter.accept(2_000, 5f))
        assertFalse(filter.accept(1_900, 4f))
    }

    @Test
    fun `without gps for a while, coarser fixes are used again`() {
        val filter = FixFilter()
        assertTrue(filter.accept(1_000, 5f))
        assertTrue("plus de GPS depuis 4 s (parking couvert)", filter.accept(5_000, 60f))
        assertTrue(filter.accept(5_500, 50f))
    }
}
