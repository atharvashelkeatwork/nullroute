package io.github.atharvashelkeatwork.nullroute.upstream

import java.io.IOException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class OkHttpDohTransportTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `posts the wire query as a dns message`() = runBlocking {
        val query = UpstreamTestData.query()
        val expected = UpstreamTestData.response(query)
        server.enqueue(
            MockResponse()
                .setHeader("Content-Type", OkHttpDohTransport.DNS_MESSAGE)
                .setBody(Buffer().write(expected)),
        )
        val transport = OkHttpDohTransport(OkHttpDohTransport.defaultClient(timeoutMillis = 2000))

        val response = transport.post(server.url("/dns-query").toString(), query)

        assertArrayEquals(expected, response)
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/dns-query", recorded.path)
        assertEquals(OkHttpDohTransport.DNS_MESSAGE, recorded.getHeader("Content-Type"))
        assertEquals(OkHttpDohTransport.DNS_MESSAGE, recorded.getHeader("Accept"))
        assertArrayEquals(query, recorded.body.readByteArray())
    }

    @Test
    fun `http error surfaces as an io failure`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        val transport = OkHttpDohTransport(OkHttpDohTransport.defaultClient(timeoutMillis = 2000))

        val error = runCatching {
            transport.post(server.url("/dns-query").toString(), UpstreamTestData.query())
        }.exceptionOrNull()

        assertTrue(error is IOException)
    }

    @Test
    fun `read timeout surfaces as an io failure`() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val transport = OkHttpDohTransport(OkHttpDohTransport.defaultClient(timeoutMillis = 200))

        val error = runCatching {
            transport.post(server.url("/dns-query").toString(), UpstreamTestData.query())
        }.exceptionOrNull()

        assertTrue(error is IOException)
    }
}
