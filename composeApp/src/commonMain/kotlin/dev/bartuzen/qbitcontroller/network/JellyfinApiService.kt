package dev.bartuzen.qbitcontroller.network

import dev.bartuzen.qbitcontroller.data.SettingsManager
import dev.bartuzen.qbitcontroller.model.JellyfinConnectionError
import dev.bartuzen.qbitcontroller.model.JellyfinConnectionTestState
import dev.bartuzen.qbitcontroller.model.JellyfinDuplicateCheckState
import dev.bartuzen.qbitcontroller.model.JellyfinItemsResponse
import dev.bartuzen.qbitcontroller.model.JellyfinMediaItem
import dev.bartuzen.qbitcontroller.model.JellyfinSystemInfo
import dev.bartuzen.qbitcontroller.utils.MediaTitleParser
import dev.bartuzen.qbitcontroller.utils.ParsedMediaTitle
import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.Url
import io.ktor.http.appendEncodedPathSegments
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import io.ktor.serialization.JsonConvertException
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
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
                    parameters.append("fields", "Path,MediaSources,ProductionYear,OriginalTitle")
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

        if (parsedTitle.isCodeMatch) {
            return checkCodeDuplicates(serverUrl, apiKey, parsedTitle)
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
                        rawInputTitle = parsedTitle.rawTitle,
                        isCodeMatch = false,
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

    private suspend fun checkCodeDuplicates(
        serverUrl: String,
        apiKey: String,
        parsedTitle: ParsedMediaTitle,
    ): JellyfinDuplicateCheckState {
        val variants = MediaTitleParser.codeSearchVariants(parsedTitle.query)
            .ifEmpty { listOf(parsedTitle.query) }

        val results = coroutineScope {
            variants.map { variant ->
                async {
                    searchItems(
                        serverUrl = serverUrl,
                        apiKey = apiKey,
                        searchTerm = variant,
                        limit = 10,
                    )
                }
            }.awaitAll()
        }

        val succeededLists = results.mapNotNull { it.getOrNull() }
        if (succeededLists.isEmpty()) {
            val firstError = results.firstNotNullOfOrNull { it.exceptionOrNull() }
            return JellyfinDuplicateCheckState.Unavailable(
                query = parsedTitle.query,
                reason = firstError?.message,
            )
        }

        val merged = succeededLists
            .flatten()
            .distinctBy { item -> item.id.ifBlank { item.displayPath ?: item.name } }

        val exactMatches = merged.filter { item ->
            item.searchableTexts.any { MediaTitleParser.matchesCode(parsedTitle.query, it) }
        }

        val finalItems = if (exactMatches.isNotEmpty()) {
            exactMatches.take(5)
        } else {
            merged.filterNot { item ->
                item.searchableTexts.any { MediaTitleParser.isLongerCodeCollision(parsedTitle.query, it) }
            }.take(5)
        }

        return if (finalItems.isEmpty()) {
            JellyfinDuplicateCheckState.NoDuplicates(parsedTitle.query)
        } else {
            JellyfinDuplicateCheckState.DuplicatesFound(
                query = parsedTitle.query,
                rawInputTitle = parsedTitle.rawTitle,
                isCodeMatch = true,
                items = finalItems,
            )
        }
    }

    suspend fun testConnection(serverUrl: String, apiKey: String): JellyfinConnectionTestState =
        withContext(Dispatchers.IO) {
            val trimmedUrl = serverUrl.trim()
            if (trimmedUrl.isEmpty()) {
                return@withContext JellyfinConnectionTestState.Failure(JellyfinConnectionError.EmptyServerUrl)
            }

            val trimmedKey = apiKey.trim()
            if (trimmedKey.isEmpty()) {
                return@withContext JellyfinConnectionTestState.Failure(JellyfinConnectionError.EmptyApiKey)
            }

            val normalizedUrl = normalizeBaseUrl(trimmedUrl)
                ?: return@withContext JellyfinConnectionTestState.Failure(JellyfinConnectionError.InvalidUrl)

            val parsedUrl = runCatching { Url(normalizedUrl) }.getOrNull()
            if (parsedUrl == null || parsedUrl.host.isBlank()) {
                return@withContext JellyfinConnectionTestState.Failure(JellyfinConnectionError.InvalidUrl)
            }

            val requestResult = catchRequestError(
                block = {
                    val response = try {
                        httpClient.get {
                            url {
                                takeFrom(normalizedUrl)
                                appendEncodedPathSegments("System", "Info")
                            }
                            header("X-Emby-Token", trimmedKey)
                        }
                    } catch (_: HttpRequestTimeoutException) {
                        return@catchRequestError RequestResult.Error.RequestError.Timeout
                    } catch (_: ConnectTimeoutException) {
                        return@catchRequestError RequestResult.Error.RequestError.Timeout
                    } catch (_: SocketTimeoutException) {
                        return@catchRequestError RequestResult.Error.RequestError.Timeout
                    }

                    val code = response.status.value
                    if (!response.status.isSuccess()) {
                        return@catchRequestError RequestResult.Error.ApiError(code)
                    }

                    try {
                        val info = response.body<JellyfinSystemInfo>()
                        if (info.serverName.isNullOrBlank() && info.version.isNullOrBlank()) {
                            RequestResult.Success(
                                JellyfinConnectionTestState.Failure(
                                    JellyfinConnectionError.UnexpectedResponse(null),
                                ),
                            )
                        } else {
                            RequestResult.Success(
                                JellyfinConnectionTestState.Success(
                                    serverName = info.serverName?.takeIf { it.isNotBlank() },
                                    version = info.version?.takeIf { it.isNotBlank() },
                                ),
                            )
                        }
                    } catch (e: NoTransformationFoundException) {
                        RequestResult.Success(
                            JellyfinConnectionTestState.Failure(
                                JellyfinConnectionError.UnexpectedResponse(e.message),
                            ),
                        )
                    } catch (e: JsonConvertException) {
                        RequestResult.Success(
                            JellyfinConnectionTestState.Failure(
                                JellyfinConnectionError.UnexpectedResponse(e.message),
                            ),
                        )
                    } catch (e: SerializationException) {
                        RequestResult.Success(
                            JellyfinConnectionTestState.Failure(
                                JellyfinConnectionError.UnexpectedResponse(e.message),
                            ),
                        )
                    }
                },
            )

            when (requestResult) {
                is RequestResult.Success -> requestResult.data
                is RequestResult.Error -> JellyfinConnectionTestState.Failure(mapRequestError(requestResult))
            }
        }

    private fun mapRequestError(error: RequestResult.Error): JellyfinConnectionError = when (error) {
        is RequestResult.Error.ApiError -> when (error.code) {
            401 -> JellyfinConnectionError.InvalidApiKey
            403 -> JellyfinConnectionError.Forbidden
            404 -> JellyfinConnectionError.EndpointNotFound
            else -> JellyfinConnectionError.HttpError(error.code)
        }
        RequestResult.Error.RequestError.CannotConnect -> JellyfinConnectionError.CannotConnect
        RequestResult.Error.RequestError.UnknownHost -> JellyfinConnectionError.UnknownHost
        RequestResult.Error.RequestError.Timeout -> JellyfinConnectionError.Timeout
        RequestResult.Error.RequestError.NoInternet -> JellyfinConnectionError.NoInternet
        is RequestResult.Error.RequestError.Unknown -> classifyUnknownError(error.message)
        else -> JellyfinConnectionError.Unknown(error.toString())
    }

    private fun classifyUnknownError(message: String): JellyfinConnectionError {
        val lower = message.lowercase()
        return when {
            lower.contains("ssl") ||
                lower.contains("cert") ||
                lower.contains("handshake") ||
                lower.contains("trust") ||
                lower.contains("tls") -> JellyfinConnectionError.SslError(message)
            lower.contains("timeout") || lower.contains("timed out") -> JellyfinConnectionError.Timeout
            lower.contains("unresolvedaddress") ||
                lower.contains("unknownhost") ||
                lower.contains("no address associated") -> JellyfinConnectionError.UnknownHost
            lower.contains("connection refused") ||
                lower.contains("failed to connect") ||
                lower.contains("network is unreachable") ||
                lower.contains("no route to host") -> JellyfinConnectionError.CannotConnect
            else -> JellyfinConnectionError.Unknown(message)
        }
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
