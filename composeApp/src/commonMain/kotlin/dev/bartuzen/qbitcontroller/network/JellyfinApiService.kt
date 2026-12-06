package dev.bartuzen.qbitcontroller.network

import dev.bartuzen.qbitcontroller.data.SettingsManager
import dev.bartuzen.qbitcontroller.model.JellyfinDuplicateCheckState
import dev.bartuzen.qbitcontroller.model.JellyfinItemsResponse
import dev.bartuzen.qbitcontroller.model.JellyfinMediaItem
import dev.bartuzen.qbitcontroller.utils.ParsedMediaTitle
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.appendEncodedPathSegments
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

class JellyfinApiService(
    private val settingsManager: SettingsManager,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val httpClient = HttpClient {
        install(ContentNegotiation) {
            json(json)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 5_000
            requestTimeoutMillis = 8_000
            socketTimeoutMillis = 8_000
        }
    }

    suspend fun searchItems(
        serverUrl: String,
        apiKey: String,
        searchTerm: String,
        limit: Int = 3,
    ): Result<List<JellyfinMediaItem>> = withContext(Dispatchers.IO) {
        try {
            val normalizedUrl = normalizeBaseUrl(serverUrl)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid Jellyfin server URL"))

            val response = httpClient.get {
                url {
                    takeFrom(normalizedUrl)
                    appendEncodedPathSegments("Items")
                    parameters.append("searchTerm", searchTerm)
                    parameters.append("recursive", "true")
                    parameters.append("includeItemTypes", "Movie,Series,Episode")
                    parameters.append("fields", "Path,MediaSources,ProductionYear")
                    parameters.append("limit", limit.toString())
                }
                header("X-Emby-Token", apiKey.trim())
            }

            if (!response.status.isSuccess()) {
                return@withContext Result.failure(
                    IllegalStateException("HTTP ${response.status.value}"),
                )
            }

            val body = response.body<JellyfinItemsResponse>()
            Result.success(body.items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun checkDuplicates(parsedTitle: ParsedMediaTitle): JellyfinDuplicateCheckState {
        if (!settingsManager.jellyfinDuplicateCheckEnabled.value) {
            return JellyfinDuplicateCheckState.Disabled
        }

        val serverUrl = settingsManager.jellyfinServerUrl.value.trim()
        val apiKey = settingsManager.jellyfinApiKey.value.trim()
        if (serverUrl.isEmpty() || apiKey.isEmpty()) {
            return JellyfinDuplicateCheckState.Disabled
        }

        val result = searchItems(
            serverUrl = serverUrl,
            apiKey = apiKey,
            searchTerm = parsedTitle.query,
            limit = 3,
        )

        return result.fold(
            onSuccess = { items ->
                if (items.isEmpty()) {
                    JellyfinDuplicateCheckState.NoDuplicates(parsedTitle.query)
                } else {
                    val sortedItems = if (parsedTitle.year != null) {
                        items.sortedByDescending { it.productionYear == parsedTitle.year }
                    } else {
                        items
                    }
                    JellyfinDuplicateCheckState.DuplicatesFound(
                        query = parsedTitle.query,
                        items = sortedItems,
                    )
                }
            },
            onFailure = { error ->
                JellyfinDuplicateCheckState.Unavailable(
                    query = parsedTitle.query,
                    reason = error.message,
                )
            },
        )
    }

    private fun normalizeBaseUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return null
        }
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "http://$trimmed"
        }
    }
}
