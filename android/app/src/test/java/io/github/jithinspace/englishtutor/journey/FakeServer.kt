package io.github.jithinspace.englishtutor.journey

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.io.File

/**
 * A fake tutor server for journey tests: HTTPS on this machine (the app refuses plain http), answering with the
 * real answers the server's own tests save in `server/tests/fixtures/app/` (placeholders instead of tokens).
 * The app's HTTP client trusts only this server's certificate, and only inside tests ([TestNetworkModule]).
 */
object FakeServer {
    private val certificate: HeldCertificate =
        HeldCertificate
            .Builder()
            .commonName("localhost")
            .addSubjectAlternativeName("localhost")
            .build()

    val serverCertificates: HandshakeCertificates =
        HandshakeCertificates.Builder().heldCertificate(certificate).build()

    val clientCertificates: HandshakeCertificates =
        HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()

    fun start(): MockWebServer =
        MockWebServer().apply {
            useHttps(serverCertificates.sslSocketFactory(), false)
            start()
        }

    /**
     * Answers by "METHOD /path" instead of in order, for journeys where the app asks several things. A `*` in a
     * path stands for one part of it (an id). Anything not listed gets a quick 404, so a stray request can never
     * hang a test (and shows up in [MockWebServer.takeRequest]).
     */
    fun routes(vararg routes: Pair<String, () -> MockResponse>): Dispatcher {
        val table = routes.map { (route, answer) -> Regex(route.replace("*", "[^/]+")) to answer }
        return object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val key = request.method + " " + request.path?.substringBefore('?')
                return table.firstOrNull { it.first.matches(key) }?.second?.invoke()
                    ?: MockResponse().setResponseCode(NOT_FOUND)
            }
        }
    }

    /** The address a learner would type for [server]. */
    fun address(server: MockWebServer): String = "https://localhost:${server.port}"

    /** A saved answer of the real server, by file name (for example `join.json`). */
    fun fixture(name: String): String = File(FIXTURES, name).readText()

    fun answer(
        fixture: String,
        status: Int = 200,
    ): MockResponse =
        MockResponse()
            .setResponseCode(status)
            .setHeader("Content-Type", "application/json")
            .setBody(fixture(fixture))

    private const val NOT_FOUND = 404

    private val FIXTURES = File("../../server/tests/fixtures/app")
}
