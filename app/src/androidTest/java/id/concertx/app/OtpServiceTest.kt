package id.concertx.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpServiceTest {
    @Test
    fun expiresAtThreeMinutesAndEnforcesResendCooldownAndLimit() {
        var clock = 1_000L
        val sent = mutableListOf<String>()
        val account = Account(2, "tester", "tester@example.com", "081200001234")
        val service = OtpService(SmsSender { phone, code ->
            assertEquals(account.phone, phone)
            assertTrue(code.matches(Regex("[0-9]{6}")))
            sent.add(code)
        }) { clock }

        service.start(account)
        val first = sent.single()
        assertEquals(OtpService.Verification.ACCEPTED, service.verify(first))
        clock += 179_999
        assertEquals(OtpService.Verification.ACCEPTED, service.verify(first))
        clock++
        assertEquals(OtpService.Verification.EXPIRED, service.verify(first))

        assertTrue(service.resend())
        assertNotEquals(first, sent.last())
        assertEquals(OtpService.Verification.INCORRECT, service.verify(first))
        assertFalse(service.resend())
        clock += 29_999
        assertFalse(service.resend())
        clock++
        assertTrue(service.resend())
        clock += 30_000
        assertTrue(service.resend())
        clock += 30_000
        assertFalse(service.resend())
        assertEquals(4, sent.size)
        service.clear()
        assertEquals(OtpService.Verification.EXPIRED, service.verify(sent.last()))
    }
}
