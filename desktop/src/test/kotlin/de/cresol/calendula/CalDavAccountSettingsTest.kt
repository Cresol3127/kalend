package de.cresol.calendula

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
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
