package de.cresol.calendula

import de.cresol.calendula.core.caldav.CalDavClient
import de.cresol.calendula.core.caldav.CalDavCredentials
import de.cresol.calendula.core.caldav.CalDavHttpException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.prefs.Preferences

/** Result of validating CalDAV settings, keyring secret lookup, and server discovery. */
internal data class SyncConfigCheckResult(
    val ok: Boolean,
    val summary: String,
    val detail: String,
)

internal data class ResolvedAccountCheckInput(
    val configuration: CalDavAccountConfiguration,
    val credentials: CalDavCredentials?,
    val usingSavedPassword: Boolean,
)

/** Non-secret CalDAV account preferences. Passwords never enter this value. */
internal data class CalDavAccountConfiguration(
    val serviceUrl: String,
    val username: String,
    val hasSavedPassword: Boolean,
)

internal class CalDavAccountSettings(
    private val preferences: Preferences = Preferences.userRoot().node(PREFERENCES_NODE),
    private val secretStore: CalDavSecretStore = SecretToolSecretStore(),
    defaultServiceUrl: String? = System.getenv("CALENDULA_CALDAV_URL"),
) {
    private val defaultServiceUrl = normalizeServiceUrl(defaultServiceUrl ?: DEFAULT_SERVICE_URL)

    fun load(): CalDavAccountConfiguration {
        val serviceUrl =
            runCatching {
                normalizeServiceUrl(preferences.get(KEY_SERVICE_URL, defaultServiceUrl))
            }.getOrDefault(defaultServiceUrl)
        return CalDavAccountConfiguration(
            serviceUrl = serviceUrl,
            username = preferences.get(KEY_USERNAME, ""),
            hasSavedPassword = preferences.getBoolean(KEY_HAS_PASSWORD, false),
        )
    }

    fun credentials(configuration: CalDavAccountConfiguration = load()): CalDavCredentials? {
        if (configuration.username.isBlank() || !configuration.hasSavedPassword) return null
        val password = secretStore.lookup(configuration.serviceUrl, configuration.username) ?: return null
        return CalDavCredentials(configuration.username, password)
    }

    /**
     * Resolves and validates candidate CalDAV inputs for diagnostics without
     * mutating saved preferences or Secret Service entries.
     */
    fun resolveForConnectionCheck(
        serviceUrl: String,
        username: String,
        password: String,
    ): ResolvedAccountCheckInput {
        val (normalizedUrl, normalizedUsername) = validateInputs(serviceUrl, username, password)
        val current = load()
        val sameAccount = current.serviceUrl == normalizedUrl && current.username == normalizedUsername
        return when {
            normalizedUsername.isEmpty() ->
                ResolvedAccountCheckInput(
                    configuration = CalDavAccountConfiguration(normalizedUrl, "", hasSavedPassword = false),
                    credentials = null,
                    usingSavedPassword = false,
                )

            password.isNotEmpty() ->
                ResolvedAccountCheckInput(
                    configuration = CalDavAccountConfiguration(normalizedUrl, normalizedUsername, hasSavedPassword = true),
                    credentials = CalDavCredentials(normalizedUsername, password),
                    usingSavedPassword = false,
                )

            sameAccount && current.hasSavedPassword -> {
                val saved =
                    secretStore.lookup(normalizedUrl, normalizedUsername)
                        ?: throw IllegalStateException(
                            "No password was found in the desktop keyring for $normalizedUsername. Re-enter your password.",
                        )
                ResolvedAccountCheckInput(
                    configuration = CalDavAccountConfiguration(normalizedUrl, normalizedUsername, hasSavedPassword = true),
                    credentials = CalDavCredentials(normalizedUsername, saved),
                    usingSavedPassword = true,
                )
            }

            else ->
                ResolvedAccountCheckInput(
                    configuration = CalDavAccountConfiguration(normalizedUrl, normalizedUsername, hasSavedPassword = false),
                    credentials = null,
                    usingSavedPassword = false,
                )
        }
    }

    /**
     * Saves account metadata to Java Preferences and a supplied password to the
     * desktop Secret Service. An empty password preserves the current secret
     * only when the account identity has not changed.
     */
    fun save(
        serviceUrl: String,
        username: String,
        password: String,
    ): CalDavAccountConfiguration {
        val (normalizedUrl, normalizedUsername) = validateInputs(serviceUrl, username, password)

        val current = load()
        val sameAccount = current.serviceUrl == normalizedUrl && current.username == normalizedUsername
        val hasPassword =
            when {
                normalizedUsername.isEmpty() -> false

                password.isNotEmpty() -> {
                    secretStore.store(normalizedUrl, normalizedUsername, password)
                    true
                }

                sameAccount -> current.hasSavedPassword

                else -> false
            }

        preferences.put(KEY_SERVICE_URL, normalizedUrl)
        preferences.put(KEY_USERNAME, normalizedUsername)
        preferences.putBoolean(KEY_HAS_PASSWORD, hasPassword)
        preferences.flush()
        if (!sameAccount && current.username.isNotEmpty()) {
            // Keep the old credential until the new preferences are durable.
            // Failure to clean it up is harmless: its old lookup attributes no
            // longer match this account and the secret is never sent.
            runCatching { secretStore.clear(current.serviceUrl, current.username) }
        }
        return CalDavAccountConfiguration(normalizedUrl, normalizedUsername, hasPassword)
    }

    private fun validateInputs(
        serviceUrl: String,
        username: String,
        password: String,
    ): Pair<String, String> {
        val normalizedUrl = normalizeServiceUrl(serviceUrl)
        val normalizedUsername = username.trim()
        require(':' !in normalizedUsername) { "Username must not contain a colon." }
        require(normalizedUsername.isNotEmpty() || password.isEmpty()) {
            "Enter a username to save a password."
        }
        require('\n' !in password && '\r' !in password) { "Password must not contain line breaks." }
        return normalizedUrl to normalizedUsername
    }

    private fun normalizeServiceUrl(input: String): String {
        val url =
            input.trim().toHttpUrlOrNull()
                ?: throw IllegalArgumentException("Enter a valid HTTP or HTTPS CalDAV server URL.")
        require(url.scheme == "http" || url.scheme == "https") {
            "CalDAV server URL must use HTTP or HTTPS."
        }
        require(url.username.isEmpty() && url.password.isEmpty()) {
            "Do not include credentials in the CalDAV server URL."
        }
        require(url.encodedPath == "/" && url.query == null && url.fragment == null) {
            "Enter the CalDAV server origin only, without a path, query, or fragment."
        }
        return url.toString()
    }

    private companion object {
        const val PREFERENCES_NODE = "de/cresol/calendula/desktop/caldav"
        const val KEY_SERVICE_URL = "service-url"
        const val KEY_USERNAME = "username"
        const val KEY_HAS_PASSWORD = "has-password"
        const val DEFAULT_SERVICE_URL = "http://127.0.0.1:5232/"
    }
}

internal interface CalDavSecretStore {
    fun store(
        serviceUrl: String,
        username: String,
        password: String,
    )

    fun lookup(
        serviceUrl: String,
        username: String,
    ): String?

    fun clear(
        serviceUrl: String,
        username: String,
    )
}

/**
 * Linux Secret Service adapter using `secret-tool`. Secrets are sent through
 * stdin for writes and are never placed in command arguments or log messages.
 */
internal class SecretToolSecretStore(
    private val command: String = "secret-tool",
) : CalDavSecretStore {
    override fun store(
        serviceUrl: String,
        username: String,
        password: String,
    ) {
        val args =
            listOf(
                "store",
                "--label=Calendula Desktop CalDAV credentials",
                "application",
                SECRET_APPLICATION,
                "server",
                serviceUrl,
                "username",
                username,
            )
        val result = run(args, "$password\n")
        check(result.exitCode == 0) {
            "Could not store the CalDAV password in the desktop Secret Service."
        }
    }

    override fun lookup(
        serviceUrl: String,
        username: String,
    ): String? {
        val result =
            run(
                listOf(
                    "lookup",
                    "application",
                    SECRET_APPLICATION,
                    "server",
                    serviceUrl,
                    "username",
                    username,
                ),
            )
        if (result.exitCode != 0) return null
        return result.output
            .removeSuffix("\n")
            .removeSuffix("\r")
            .takeIf(String::isNotEmpty)
    }

    override fun clear(
        serviceUrl: String,
        username: String,
    ) {
        val result =
            run(
                listOf(
                    "clear",
                    "application",
                    SECRET_APPLICATION,
                    "server",
                    serviceUrl,
                    "username",
                    username,
                ),
            )
        check(result.exitCode == 0) {
            "Could not remove the old CalDAV password from the desktop Secret Service."
        }
    }

    private fun run(
        arguments: List<String>,
        input: String? = null,
    ): CommandResult {
        val process =
            try {
                hostCommandProcessBuilder(command, *arguments.toTypedArray()).redirectErrorStream(true).start()
            } catch (failure: Exception) {
                throw IllegalStateException(
                    "The Linux Secret Service is unavailable; install and unlock a Secret Service provider.",
                    failure,
                )
            }

        if (input == null) {
            process.outputStream.close()
        } else {
            process.outputStream.bufferedWriter(StandardCharsets.UTF_8).use { writer ->
                writer.write(input)
            }
        }
        if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw IllegalStateException("The desktop Secret Service did not respond in time.")
        }
        val output =
            process.inputStream
                .bufferedReader(StandardCharsets.UTF_8)
                .use { it.readText() }
                .take(MAX_COMMAND_OUTPUT_CHARS)
        return CommandResult(process.exitValue(), output)
    }

    private data class CommandResult(
        val exitCode: Int,
        val output: String,
    )

    private companion object {
        const val SECRET_APPLICATION = "calendula-desktop"
        const val COMMAND_TIMEOUT_SECONDS = 10L
        const val MAX_COMMAND_OUTPUT_CHARS = 512
    }
}

internal suspend fun checkCalDavSyncConfig(
    settings: CalDavAccountSettings,
    serviceUrl: String,
    username: String,
    password: String,
    clientFactory: (HttpUrl, CalDavCredentials?) -> CalDavClient = { url, creds ->
        CalDavClient(url, credentials = creds)
    },
): SyncConfigCheckResult =
    withContext(Dispatchers.IO) {
        val resolved =
            try {
                settings.resolveForConnectionCheck(serviceUrl, username, password)
            } catch (failure: Exception) {
                return@withContext SyncConfigCheckResult(
                    ok = false,
                    summary = "Invalid sync config",
                    detail = failure.message ?: "Check the CalDAV URL and account fields.",
                )
            }

        val discovery =
            try {
                clientFactory(resolved.configuration.serviceUrl.toHttpUrl(), resolved.credentials).discover()
            } catch (httpFailure: CalDavHttpException) {
                val hint =
                    if (httpFailure.statusCode == 401 || httpFailure.statusCode == 403) {
                        val user = resolved.configuration.username.ifBlank { "<blank>" }
                        "Authentication failed (HTTP ${httpFailure.statusCode}) for '$user'. Enter the Radicale password and retry."
                    } else {
                        "${httpFailure.method} ${httpFailure.url} returned HTTP ${httpFailure.statusCode}."
                    }
                return@withContext SyncConfigCheckResult(
                    ok = false,
                    summary = "Server rejected sync check",
                    detail = hint,
                )
            } catch (failure: Exception) {
                return@withContext SyncConfigCheckResult(
                    ok = false,
                    summary = "Could not reach CalDAV server",
                    detail = failure.message ?: "Ensure your CalDAV server is running.",
                )
            }

        if (discovery.calendars.isEmpty()) {
            return@withContext SyncConfigCheckResult(
                ok = false,
                summary = "Connected, no calendars found",
                detail = "Verified ${resolved.configuration.serviceUrl}, but no VEVENT calendars were returned.",
            )
        }

        val authLabel =
            when {
                resolved.usingSavedPassword -> "keyring password"
                resolved.credentials != null -> "entered password"
                else -> "no password"
            }
        val calendarLines =
            discovery.calendars.joinToString("\n") { cal ->
                val name =
                    cal.displayName?.takeIf(String::isNotBlank)
                        ?: cal.href.encodedPathSegments.lastOrNull(String::isNotBlank)
                        ?: cal.href.encodedPath
                val mode = if (cal.writable) "writable" else "read-only"
                "• $name ($mode)"
            }
        SyncConfigCheckResult(
            ok = true,
            summary = "Sync config verified (${discovery.calendars.size} calendar(s), $authLabel)",
            detail = calendarLines,
        )
    }
