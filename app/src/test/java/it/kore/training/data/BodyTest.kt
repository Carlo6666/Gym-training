package it.kore.training.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BodyTest {
    private val m7 = mapOf("pettorale" to 14.0, "ascellare" to 16.0, "tricipite" to 12.0, "sottoscapolare" to 18.0, "addominale" to 26.0, "soprailiaca" to 20.0, "coscia" to 16.0)

    @Test fun seven_sites_male() {
        val f = Body.bodyFat(m7, Sex.M, 34)!!
        assertEquals(122.0, f.sum, 0.0)
        assertEquals(18.2, f.pct, 0.1)   // densità 1,0573 -> Siri
    }

    @Test fun three_sites_used_when_seven_missing() {
        val f = Body.bodyFat(mapOf("pettorale" to 10.0, "addominale" to 20.0, "coscia" to 15.0), Sex.M, 30)!!
        assertEquals("Jackson e Pollock, 3 pliche", f.method)
        assertEquals(13.6, f.pct, 0.1)
    }

    @Test fun not_enough_sites() {
        assertNull(Body.bodyFat(mapOf("pettorale" to 10.0), Sex.M, 30))
    }
}
