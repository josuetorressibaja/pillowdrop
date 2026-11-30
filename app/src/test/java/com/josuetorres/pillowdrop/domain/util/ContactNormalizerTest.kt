package com.josuetorres.pillowdrop.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactNormalizerTest {

    @Test
    fun `normalizes accents emojis and casing`() {
        assertEquals("alex", ContactNormalizer.normalize("Álex 🌙"))
        assertEquals("buenas noches", ContactNormalizer.normalize("  ¡Buenas   Noches! ✨🌙 "))
    }

    @Test
    fun `matches a saved contact across accents and emojis`() {
        assertTrue(
            ContactNormalizer.matchesWhitelist(
                notificationTitle = "Álex 🌙",
                keyword = "álex",
                matchAnyWhatsAppCall = false
            )
        )
        assertTrue(
            ContactNormalizer.matchesWhitelist(
                notificationTitle = "Álex 🌙",
                keyword = "ALEX",
                matchAnyWhatsAppCall = false
            )
        )
        assertFalse(
            ContactNormalizer.matchesWhitelist(
                notificationTitle = "Grupo Trabajo UCR",
                keyword = "alex",
                matchAnyWhatsAppCall = false
            )
        )
    }

    @Test
    fun `blank keyword never matches unless any call is allowed`() {
        assertFalse(
            ContactNormalizer.matchesWhitelist(
                notificationTitle = "Álex 🌙",
                keyword = "",
                matchAnyWhatsAppCall = false
            )
        )
        assertTrue(
            ContactNormalizer.matchesWhitelist(
                notificationTitle = "Álex 🌙",
                keyword = "",
                matchAnyWhatsAppCall = true
            )
        )
    }

    @Test
    fun `detects bilingual hangup buttons without false positives`() {
        assertTrue(ContactNormalizer.isHangUpActionLabel("Colgar"))
        assertTrue(ContactNormalizer.isHangUpActionLabel("Finalizar llamada"))
        assertTrue(ContactNormalizer.isHangUpActionLabel("Hang up"))
        assertTrue(ContactNormalizer.isHangUpActionLabel("End call"))
        assertTrue(ContactNormalizer.isHangUpActionLabel("Decline"))
        assertTrue(ContactNormalizer.isHangUpActionLabel("Rechazar"))

        // Must never match unrelated words containing "end"
        assertFalse(ContactNormalizer.isHangUpActionLabel("Send message"))
        assertFalse(ContactNormalizer.isHangUpActionLabel("Silenciar"))
        assertFalse(ContactNormalizer.isHangUpActionLabel("Altavoz"))
        assertFalse(ContactNormalizer.isHangUpActionLabel("Mute"))
    }
}
