package com.letsdrive.app

import com.letsdrive.app.data.share.InviteShareMessages
import com.letsdrive.app.data.share.QrCodeEncoder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QrCodeAndInviteTest {

    @Test
    fun normalizeAndBuildQrPayloadUsesCustomScheme() {
        assertEquals("#K7P4M9Q2", QrCodeEncoder.normalizeInviteCode("  k7p4m9q2 "))
        assertEquals("#K7P4M9Q2", QrCodeEncoder.normalizeInviteCode("#K7P4M9Q2"))

        val payload = QrCodeEncoder.buildQrPayload("#K7P4M9Q2")
        assertEquals("letsdrive://join/K7P4M9Q2", payload)
        assertTrue(payload.encodeToByteArray().size <= 32)
    }

    @Test
    fun extractInviteCodeSupportsLinksAndWhatsAppMessages() {
        assertEquals("#K7P4M9Q2", QrCodeEncoder.extractInviteCode("letsdrive://join/k7p4m9q2"))
        assertEquals("#K7P4M9Q2", QrCodeEncoder.extractInviteCode("letsdrive://K7P4M9Q2"))
        assertEquals("#AB12CD34", QrCodeEncoder.extractInviteCode("https://letsdrive.app/join/ab12cd34"))
        assertEquals("#XY98ZT12", QrCodeEncoder.extractInviteCode("https://example.com/?join=xy98zt12"))

        val whatsappMessage = InviteShareMessages.buildInviteText(
            inviteCode = "PQ45RS67",
            destinationName = "Praia do Francês",
            inviteLink = "letsdrive://join/PQ45RS67"
        )
        assertEquals("#PQ45RS67", QrCodeEncoder.extractInviteCode(whatsappMessage))
        assertNull(QrCodeEncoder.extractInviteCode("   "))
        assertNull(QrCodeEncoder.extractInviteCode("texto qualquer sem codigo"))
    }

    @Test
    fun qrMatrixVersion2FollowsIsoLayoutInvariants() {
        val payload = QrCodeEncoder.buildQrPayload("#K7P4M9Q2")
        val matrix = QrCodeEncoder.encodeVersion2EccL(payload)

        assertEquals(25, matrix.size)
        matrix.forEach { row -> assertEquals(25, row.size) }

        // Três finder patterns 7x7: cantos superior-esquerdo, superior-direito e inferior-esquerdo
        val corners = listOf(0 to 0, 0 to 18, 18 to 0)
        corners.forEach { (r0, c0) ->
            assertTrue(matrix[r0][c0])
            assertTrue(matrix[r0 + 3][c0 + 3])
            assertFalse(matrix[r0 + 1][c0 + 1])
        }

        // Módulo escuro fixo ISO em (4*2 + 9, 8) = (17, 8)
        assertTrue(matrix[17][8])
    }
}

