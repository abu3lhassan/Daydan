package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.settings.MapsLink
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URL

class MapsLinkTest {
    private lateinit var server: HttpServer
    private lateinit var base: String
    private val anyHost: (URL) -> Boolean = { true }

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun redirect(path: String, to: String) = server.createContext(path) { ex ->
            ex.responseHeaders.add("Location", to); ex.sendResponseHeaders(302, -1); ex.close()
        }
        fun page(path: String, body: String) = server.createContext(path) { ex ->
            val b = body.toByteArray(); ex.sendResponseHeaders(200, b.size.toLong()); ex.responseBody.use { it.write(b) }
        }
        redirect("/short", "/maps/place/Qatif/@26.5711,50.0123,15z/data=!3m1")
        redirect("/plain", "/maps/place/Home")
        page("/maps/place/Home", "<html><script>var x=\"/maps/place/Home/data=!4m2!3d26.57!4d50.01\";</script></html>")
        redirect("/away", "https://example.com/@26.5,50.0")
        redirect("/loop", "/loop")
        page("/nothing", "<html>no map here</html>")
        server.start()
        base = "http://127.0.0.1:${server.address.port}"
    }

    @After fun stop() = server.stop(0)

    @Test fun followsShortLinkToCoordinatesInTheRedirect() {
        assertEquals(26.5711 to 50.0123, MapsLink.resolve("$base/short", anyHost))
    }

    @Test fun readsCoordinatesFromThePageWhenTheAddressHasNone() {
        assertEquals(26.57 to 50.01, MapsLink.resolve("$base/plain", anyHost))
    }

    @Test fun neverFollowsALinkOffGoogle() {
        val onlyLocal: (URL) -> Boolean = { it.host == "127.0.0.1" }
        assertNull(MapsLink.resolve("$base/away", onlyLocal))
    }

    @Test fun givesUpOnLoopsAndPagesWithoutAPoint() {
        assertNull(MapsLink.resolve("$base/loop", anyHost))
        assertNull(MapsLink.resolve("$base/nothing", anyHost))
    }

    @Test fun onlyGoogleMapsLinksOverHttpsGoOnline() {
        assertTrue(MapsLink.isGoogleMaps(URL("https://maps.app.goo.gl/AbC123")))
        assertTrue(MapsLink.isGoogleMaps(URL("https://www.google.com/maps/place/X")))
        assertTrue(MapsLink.isGoogleMaps(URL("https://maps.google.com.sa/?q=Qatif")))
        assertTrue(MapsLink.isGoogleMaps(URL("https://consent.google.com/m?continue=x")))
        assertFalse(MapsLink.isGoogleMaps(URL("http://maps.app.goo.gl/AbC123")))
        assertFalse(MapsLink.isGoogleMaps(URL("https://google.com.evil.example/maps")))
        assertFalse(MapsLink.isGoogleMaps(URL("https://example.com/maps")))
    }

    @Test fun findsTheLinkInSharedText() {
        assertEquals("https://maps.app.goo.gl/AbC123", MapsLink.linkIn("حسينية الرسول\nhttps://maps.app.goo.gl/AbC123"))
        assertNull(MapsLink.linkIn("26.5711, 50.0123"))
    }
}
