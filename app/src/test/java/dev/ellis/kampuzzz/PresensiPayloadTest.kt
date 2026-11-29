package dev.ellis.kampuzzz

import dev.ellis.kampuzzz.data.PresensiPayload
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresensiPayloadTest {
    @Test
    fun acceptsTwoFilledHalves() {
        assertTrue(PresensiPayload.isValid("TI-B2::FVK25614025"))
        assertTrue(PresensiPayload.isValid("  TI-B2  ::  FVK25614025  "))
        assertTrue(PresensiPayload.isValid("TI-B2::FVK::extra"))
    }

    @Test
    fun rejectsMissingOrEmptyHalves() {
        assertFalse(PresensiPayload.isValid(""))
        assertFalse(PresensiPayload.isValid("TI-B2"))
        assertFalse(PresensiPayload.isValid("TI-B2::"))
        assertFalse(PresensiPayload.isValid("::FVK25614025"))
        assertFalse(PresensiPayload.isValid("   ::   "))
        assertFalse(PresensiPayload.isValid("TI-B2: :FVK"))
    }
}
