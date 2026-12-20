package de.cresol.calendula

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.UUID
import java.util.prefs.Preferences

class CalDavAccountSettingsTest {
    @Test
    fun `account settings persist metadata and keep passwords in secret store`() {
        val preferences = testPreferences()
        val secretStore = FakeSecretStore()
        try {
            val settings = CalDavAccountSettings(preferences, secretStore, defaultServiceUrl = null)

            val configuration =
                settings.save(
                    serviceUrl = "http://127.0.0.1:5232",
                    username = "cresol",
                    password = "private-test-password",
                )

            assertEquals("http://127.0.0.1:5232/", configuration.serviceUrl)
            assertEquals("cresol", configuration.username)
            assertTrue(configuration.hasSavedPassword)
            assertEquals("private-test-password", settings.credentials(configuration)?.password)
            assertTrue(preferences.keys().all { key -> !preferences.get(key, "").contains("private-test-password") })
            assertEquals(AppearanceMode.SYSTEM.name, AppearanceModeSettings(preferences).load().name)
        } finally {
            preferences.removeNode()
        }
    }

    @Test
    fun `blank password preserves the unchanged account secret`() {
        val preferences = testPreferences()
        val secretStore = FakeSecretStore()
        try {
            val settings = CalDavAccountSettings(preferences, secretStore, defaultServiceUrl = null)
            val saved = settings.save("https://calendar.example/", "person", "secret")

            val updated = settings.save(saved.serviceUrl, saved.username, "")

            assertTrue(updated.hasSavedPassword)
            assertEquals("secret", settings.credentials(updated)?.password)
        } finally {
            preferences.removeNode()
        }
    }

    @Test
    fun `switching account clears prior secret and never reuses its password`() {
        val preferences = testPreferences()
        val secretStore = FakeSecretStore()
        try {
            val settings = CalDavAccountSettings(preferences, secretStore, defaultServiceUrl = null)
            settings.save("https://calendar.example/", "first", "secret")

            val updated = settings.save("https://other.example/", "second", "")

            assertFalse(updated.hasSavedPassword)
            assertNull(settings.credentials(updated))
            assertTrue(secretStore.entries.isEmpty())
        } finally {
            preferences.removeNode()
        }
    }

    @Test
    fun `account URL rejects embedded credentials and resource paths`() {
        val preferences = testPreferences()
        try {
            val settings = CalDavAccountSettings(preferences, FakeSecretStore(), defaultServiceUrl = null)

            assertThrows(IllegalArgumentException::class.java) {
                settings.save("https://person:secret@calendar.example/", "person", "")
            }
            assertThrows(IllegalArgumentException::class.java) {
                settings.save("https://calendar.example/caldav/", "person", "")
            }
        } finally {
            preferences.removeNode()
        }
    }

    @Test
    fun `checkCalDavSyncConfig verifies saved credentials and surfaces HTTP 401 cleanly`() {
        val server =
            HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
                createContext("/") { exchange ->
                    val expectedAuth =
                        "Basic " +
                            Base64.getEncoder().encodeToString("cresol:radicale-pass".toByteArray(StandardCharsets.UTF_8))
                    val auth = exchange.requestHeaders.getFirst("Authorization")
                    if (auth != expectedAuth) {
                        exchange.responseHeaders.add("WWW-Authenticate", "Basic realm=\"Test\"")
                        exchange.sendResponseHeaders(401, -1)
                        exchange.close()
                        return@createContext
                    }
                    val body =
                        when (exchange.requestURI.rawPath) {
                            "/.well-known/caldav" ->
                                """<d:multistatus xmlns:d="DAV:"><d:response><d:propstat><d:prop><d:current-user-principal><d:href>/p/</d:href></d:current-user-principal></d:prop></d:propstat></d:response></d:multistatus>"""
                            "/p/" ->
                                """<d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"><d:response><d:propstat><d:prop><c:calendar-home-set><d:href>/cresol/</d:href></c:calendar-home-set></d:prop></d:propstat></d:response></d:multistatus>"""
                            "/cresol/" ->
                                """
                                <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                                  <d:response>
                                    <d:href>/cresol/official/</d:href>
                                    <d:propstat><d:prop>
                                      <d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                                      <d:displayname>Official</d:displayname>
                                      <d:current-user-privilege-set><d:privilege><d:write/></d:privilege></d:current-user-privilege-set>
                                    </d:prop></d:propstat>
                                  </d:response>
                                </d:multistatus>
                                """.trimIndent()
                            else -> ""
                        }.toByteArray(StandardCharsets.UTF_8)
                    exchange.sendResponseHeaders(207, body.size.toLong())
                    exchange.responseBody.use { it.write(body) }
                    exchange.close()
                }
                start()
            }
        val preferences = testPreferences()
        val secretStore = FakeSecretStore()
        try {
            val url = "http://127.0.0.1:${server.address.port}/"
            val settings = CalDavAccountSettings(preferences, secretStore, defaultServiceUrl = null)
            settings.save(url, "cresol", "radicale-pass")

            val okResult =
                runBlocking {
                    checkCalDavSyncConfig(settings, url, "cresol", "")
                }
            assertTrue(okResult.ok)
            assertTrue(okResult.summary.contains("1 calendar(s)"))
            assertTrue(okResult.summary.contains("keyring password"))
            assertTrue(okResult.detail.contains("Official (writable)"))

            val badPass =
                runBlocking {
                    checkCalDavSyncConfig(settings, url, "cresol", "wrong-pass")
                }
            assertFalse(badPass.ok)
            assertTrue(badPass.summary.contains("rejected") || badPass.detail.contains("401"))

            val badUrl =
                runBlocking {
                    checkCalDavSyncConfig(settings, "https://example.com/with/path/", "cresol", "x")
                }
            assertFalse(badUrl.ok)
            assertTrue(badUrl.summary.contains("Invalid"))
        } finally {
            server.stop(0)
            preferences.removeNode()
        }
    }

    private fun testPreferences(): Preferences = Preferences.userRoot().node("de/cresol/calendula/tests/${UUID.randomUUID()}")

    private class FakeSecretStore : CalDavSecretStore {
        val entries = mutableMapOf<String, String>()

        override fun store(
            serviceUrl: String,
            username: String,
            password: String,
        ) {
            entries[key(serviceUrl, username)] = password
        }

        override fun lookup(
            serviceUrl: String,
            username: String,
        ): String? = entries[key(serviceUrl, username)]

        override fun clear(
            serviceUrl: String,
            username: String,
        ) {
            entries.remove(key(serviceUrl, username))
        }

        private fun key(
            serviceUrl: String,
            username: String,
        ) = "$serviceUrl|$username"
    }
}
