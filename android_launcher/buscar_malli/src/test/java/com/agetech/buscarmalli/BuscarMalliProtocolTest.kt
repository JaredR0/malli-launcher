package com.agetech.buscarmalli

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BuscarMalliProtocolTest {

    @Test
    fun buildsAndParsesOfflineSmsLocationProtocol() {
        assertEquals("MALLI_LOC 842915", BuscarMalliProtocol.buildRequestSms("842915"))

        val reply = "MALLI_POS 842915 14.634915,-90.506882 14m 76% 14:35 https://maps.google.com/?q=14.634915,-90.506882"
        val parsed = BuscarMalliProtocol.parseLocationReply(reply)
        assertNotNull(parsed)
        assertEquals("842915", parsed!!.code)
        assertEquals(14.634915, parsed.latitude, 0.00001)
        assertEquals(-90.506882, parsed.longitude, 0.00001)
        assertEquals(14, parsed.accuracyMeters)
        assertEquals(76, parsed.batteryPercent)
        assertEquals("14:35", parsed.timeLabel)

        val mapUrl = BuscarMalliProtocol.buildOsmEmbedUrl(parsed.latitude, parsed.longitude)
        assertTrue(mapUrl.contains("openstreetmap.org/export/embed.html"))
        assertTrue(mapUrl.contains("marker=14.634915%2C-90.506882"))

        assertNull(BuscarMalliProtocol.parseLocationReply("Mensaje normal sin coordenadas"))

        val cipher = FreeCloudLocatorClient.encryptForCode("842915", reply)
        assertTrue(cipher.startsWith("ENC1:"))
        assertEquals(reply, FreeCloudLocatorClient.decryptForCode("842915", cipher))
        assertNull(FreeCloudLocatorClient.decryptForCode("000000", cipher))
    }
}
