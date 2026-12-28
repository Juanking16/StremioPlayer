package com.juanking16.stremioplayer

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MagnetBuilderTest {

    @Test
    fun buildsMagnetWithTrackers() {
        val stream = JSONObject()
            .put("title", "Mi vídeo")
            .put(
                "sources", JSONArray()
                    .put("tracker:udp://tracker.example:80")
                    .put("https://other.example/announce")
                    .put("dht:")
            )
        val magnet = MagnetBuilder.build(stream, "0123456789abcdef0123456789abcdef01234567")
        assertTrue(magnet.startsWith("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567"))
        assertTrue(magnet.contains("dn="))
        assertTrue(magnet.contains("tr="))
        assertFalse(magnet.contains("dht:"))
    }

    @Test
    fun videoDetection() {
        assertTrue(MagnetBuilder.isVideo("Movie.MP4"))
        assertTrue(MagnetBuilder.isVideo("show/s01e01.mkv"))
        assertFalse(MagnetBuilder.isVideo("subs.srt"))
    }
}
