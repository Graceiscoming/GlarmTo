package com.example.glarmto

import com.example.glarmto.data.util.OneRepMax
import org.junit.Assert.assertEquals
import org.junit.Test

class OneRepMaxTest {
    @Test
    fun `one rep is the weight itself`() = assertEquals(100.0, OneRepMax.epley(100.0, 1), 0.0)

    @Test
    fun `five reps at 100 kg is about 116_7`() = assertEquals(116.65, OneRepMax.epley(100.0, 5), 0.001)

    @Test
    fun `no weight or reps gives zero`() {
        assertEquals(0.0, OneRepMax.epley(0.0, 5), 0.0)
        assertEquals(0.0, OneRepMax.epley(100.0, 0), 0.0)
    }
}
