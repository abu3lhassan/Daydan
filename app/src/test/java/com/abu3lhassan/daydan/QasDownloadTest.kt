package com.abu3lhassan.daydan

import com.abu3lhassan.daydan.calendar.QasCalendar
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress

class QasDownloadTest {
    private lateinit var server: HttpServer
    private val base get() = "http://127.0.0.1:${server.address.port}"

    @Before fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/files/calendars/1448.xls") { ex ->
            val body = byteArrayOf(1, 2, 3)
            ex.sendResponseHeaders(200, body.size.toLong()); ex.responseBody.use { it.write(body) }
        }
        server.createContext("/files/calendars/big.xls") { ex ->
            ex.sendResponseHeaders(200, 0); ex.responseBody.use { it.write(ByteArray(64)) }
        }
        server.start()
    }

    @After fun stop() = server.stop(0)

    @Test fun downloadsTheYearFile() =
        assertArrayEquals(byteArrayOf(1, 2, 3), QasCalendar.download("$base/files/calendars/1448.xls"))

    @Test fun missingYearGivesNull() = assertNull(QasCalendar.download("$base/files/calendars/1449.xls"))

    @Test fun anOversizedFileIsRefused() = assertNull(QasCalendar.download("$base/files/calendars/big.xls", maxBytes = 32))
}
