package dev.bartuzen.qbitcontroller.network

import dev.bartuzen.qbitcontroller.data.SettingsManager
import dev.bartuzen.qbitcontroller.generated.BuildConfig
import dev.bartuzen.qbitcontroller.model.JellyfinAuthRequest
import dev.bartuzen.qbitcontroller.model.JellyfinAuthResponse
import dev.bartuzen.qbitcontroller.model.JellyfinConnectionError
import dev.bartuzen.qbitcontroller.model.JellyfinConnectionTestState
import dev.bartuzen.qbitcontroller.model.JellyfinDuplicateCheckState
import dev.bartuzen.qbitcontroller.model.JellyfinItemsResponse
import dev.bartuzen.qbitcontroller.model.JellyfinLibrarySearchState
import dev.bartuzen.qbitcontroller.model.JellyfinLoginState
import dev.bartuzen.qbitcontroller.model.JellyfinMediaItem
import dev.bartuzen.qbitcontroller.model.JellyfinSearchMode
import dev.bartuzen.qbitcontroller.model.JellyfinSystemInfo
import dev.bartuzen.qbitcontroller.model.JellyfinUserInfo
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
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Url
import io.ktor.http.appendEncodedPathSegments
import io.ktor.http.contentType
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
            connectTimeoutMillis = 8_000
            requestTimeoutMillis = 15_000
            socketTimeoutMillis = 15_000
        }
    }

    private fun buildAuthorizationHeader(token: String? = null): String = buildString {
        append("MediaBrowser Client=\"qBitController\", ")
        append("Device=\"qBitController\", ")
        append("DeviceId=\"qbitcontroller-app\", ")
        append("Version=\"${BuildConfig.Version}\"")
        val trimmedToken = token?.trim()
        if (!trimmedToken.isNullOrEmpty()) {
            append(", Token=\"$trimmedToken\"")
        }
    }

    suspend fun searchItems(
        serverUrl: String,
        apiKey: String,
        searchTerm: String? = null,
        person: String? = null,
        minPremiereDate: String? = null,
        includePeople: Boolean = false,
        sortByPremiereDateDesc: Boolean = false,
        limit: Int = 3,
        userId: String = "",
    ): Result<List<JellyfinMediaItem>> = withContext(Dispatchers.IO) {
        try {
            val normalizedUrl = normalizeBaseUrl(serverUrl)
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid Jellyfin server URL"))

            val trimmedUserId = userId.trim()
            val trimmedToken = apiKey.trim()
            val fieldsValue = if (includePeople) {
                "Path,MediaSources,OriginalTitle,People"
            } else {
                "Path,MediaSources,OriginalTitle"
            }

            suspend fun executeSearch(useLegacyUserPath: Boolean): HttpResponse = httpClient.get {
                url {
                    takeFrom(normalizedUrl)
                    if (useLegacyUserPath && trimmedUserId.isNotEmpty()) {
                        appendEncodedPathSegments("Users", trimmedUserId, "Items")
                    } else {
                        appendEncodedPathSegments("Items")
                        if (trimmedUserId.isNotEmpty()) {
                            parameters.append("userId", trimmedUserId)
                        }
                    }
                    searchTerm?.takeIf { it.isNotBlank() }?.let {
                        parameters.append("searchTerm", it)
                    }
                    person?.takeIf { it.isNotBlank() }?.let {
                        parameters.append("person", it)
                    }
                    minPremiereDate?.takeIf { it.isNotBlank() }?.let {
                        parameters.append("minPremiereDate", it)
                    }
                    parameters.append("recursive", "true")
                    parameters.append("includeItemTypes", "Movie,Series,Episode,Video")
                    parameters.append("fields", fieldsValue)
                    parameters.append("enableImages", "false")
                    if (sortByPremiereDateDesc) {
                        parameters.append("sortBy", "PremiereDate,SortName")
                        parameters.append("sortOrder", "Descending")
                    }
                    parameters.append("limit", limit.toString())
                }
                header("Authorization", buildAuthorizationHeader(trimmedToken))
                header("X-Emby-Token", trimmedToken)
            }

            var response = executeSearch(useLegacyUserPath = false)
            if (response.status.value == 404 && trimmedUserId.isNotEmpty()) {
                response = executeSearch(useLegacyUserPath = true)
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

    suspend fun searchLibrary(
        rawQuery: String,
        mode: JellyfinSearchMode,
        minPremiereDate: String? = null,
    ): JellyfinLibrarySearchState {
        val serverUrl = settingsManager.jellyfinServerUrl.value.trim()
        val apiKey = settingsManager.jellyfinApiKey.value.trim()
        val userId = settingsManager.jellyfinUserId.value.trim()
        if (serverUrl.isEmpty() || apiKey.isEmpty()) {
            return JellyfinLibrarySearchState.NotConfigured
        }

        val trimmed = rawQuery.trim()
        val normalizedStartDate = minPremiereDate?.trim()?.takeIf { it.isNotEmpty() }
        if (trimmed.isEmpty() && normalizedStartDate == null) {
            return JellyfinLibrarySearchState.Idle
        }

        if (trimmed.isEmpty() && normalizedStartDate != null) {
            val result = searchItems(
                serverUrl = serverUrl,
                apiKey = apiKey,
                minPremiereDate = normalizedStartDate,
                includePeople = true,
                sortByPremiereDateDesc = true,
                limit = 50,
                userId = userId,
            )
            return result.fold(
                onSuccess = { items ->
                    JellyfinLibrarySearchState.Results(
                        query = "",
                        mode = mode,
                        normalizedCode = null,
                        minPremiereDate = normalizedStartDate,
                        items = items,
                    )
                },
                onFailure = { error ->
                    JellyfinLibrarySearchState.Error(
                        query = "",
                        mode = mode,
                        minPremiereDate = normalizedStartDate,
                        reason = error.message,
                    )
                },
            )
        }

        if (mode == JellyfinSearchMode.ACTOR) {
            val result = searchItems(
                serverUrl = serverUrl,
                apiKey = apiKey,
                person = trimmed,
                minPremiereDate = normalizedStartDate,
                includePeople = true,
                sortByPremiereDateDesc = true,
                limit = 50,
                userId = userId,
            )
            return result.fold(
                onSuccess = { items ->
                    JellyfinLibrarySearchState.Results(
                        query = trimmed,
                        mode = mode,
                        normalizedCode = null,
                        minPremiereDate = normalizedStartDate,
                        items = items,
                    )
                },
                onFailure = { error ->
                    JellyfinLibrarySearchState.Error(
                        query = trimmed,
                        mode = mode,
                        minPremiereDate = normalizedStartDate,
                        reason = error.message,
                    )
                },
            )
        }

        val effectiveQuery = if (
            trimmed.startsWith("magnet:", ignoreCase = true) ||
            trimmed.startsWith("ed2k://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            MediaTitleParser.extractTitleFromLink(trimmed) ?: trimmed
        } else {
            trimmed
        }

        val parsed = MediaTitleParser.parse(effectiveQuery)
        if (parsed != null && parsed.isCodeMatch) {
            val variants = MediaTitleParser.codeSearchVariants(parsed.query)
                .ifEmpty { listOf(parsed.query) }

            val results = coroutineScope {
                variants.map { variant ->
                    async {
                        searchItems(
                            serverUrl = serverUrl,
                            apiKey = apiKey,
                            searchTerm = variant,
                            minPremiereDate = normalizedStartDate,
                            includePeople = true,
                            sortByPremiereDateDesc = true,
                            limit = 20,
                            userId = userId,
                        )
                    }
                }.awaitAll()
            }

            val succeededLists = results.mapNotNull { it.getOrNull() }
            if (succeededLists.isEmpty()) {
                val firstError = results.firstNotNullOfOrNull { it.exceptionOrNull() }
                return JellyfinLibrarySearchState.Error(
                    query = effectiveQuery,
                    mode = mode,
                    minPremiereDate = normalizedStartDate,
                    reason = firstError?.message,
                )
            }

            val merged = succeededLists
                .flatten()
                .distinctBy { item -> item.id.ifBlank { item.displayPath ?: item.name } }

            val exactMatches = merged.filter { item ->
                item.searchableTexts.any { MediaTitleParser.matchesCode(parsed.query, it) }
            }

            val finalItems = (
                if (exactMatches.isNotEmpty()) {
                    exactMatches
                } else {
                    merged.filterNot { item ->
                        item.searchableTexts.any { MediaTitleParser.isLongerCodeCollision(parsed.query, it) }
                    }
                }
                )
                .sortedByDescending { it.releaseDateText.orEmpty() }
                .take(30)

            return JellyfinLibrarySearchState.Results(
                query = effectiveQuery,
                mode = mode,
                normalizedCode = parsed.query,
                minPremiereDate = normalizedStartDate,
                items = finalItems,
            )
        }

        val searchKeyword = if (effectiveQuery != trimmed) {
            parsed?.query ?: effectiveQuery
        } else {
            trimmed
        }

        val result = searchItems(
            serverUrl = serverUrl,
            apiKey = apiKey,
            searchTerm = searchKeyword,
            minPremiereDate = normalizedStartDate,
            includePeople = true,
            sortByPremiereDateDesc = true,
            limit = 30,
            userId = userId,
        )
        return result.fold(
            onSuccess = { items ->
                JellyfinLibrarySearchState.Results(
                    query = searchKeyword,
                    mode = mode,
                    normalizedCode = null,
                    minPremiereDate = normalizedStartDate,
                    items = items,
                )
            },
            onFailure = { error ->
                JellyfinLibrarySearchState.Error(
                    query = searchKeyword,
                    mode = mode,
                    minPremiereDate = normalizedStartDate,
                    reason = error.message,
                )
            },
        )
    }

    suspend fun checkDuplicates(parsedTitle: ParsedMediaTitle): JellyfinDuplicateCheckState {
        if (!settingsManager.jellyfinDuplicateCheckEnabled.value) {
            return JellyfinDuplicateCheckState.Disabled
        }

        val serverUrl = settingsManager.jellyfinServerUrl.value.trim()
        val apiKey = settingsManager.jellyfinApiKey.value.trim()
        val userId = settingsManager.jellyfinUserId.value.trim()
        if (serverUrl.isEmpty() || apiKey.isEmpty()) {
            return JellyfinDuplicateCheckState.Disabled
        }

        if (parsedTitle.isCodeMatch) {
            return checkCodeDuplicates(serverUrl, apiKey, userId, parsedTitle)
        }

        val result = searchItems(
            serverUrl = serverUrl,
            apiKey = apiKey,
            searchTerm = parsedTitle.query,
            limit = 3,
            userId = userId,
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
                        incomingCodeTags = parsedTitle.codeTags,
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
        userId: String,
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
                        userId = userId,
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
                incomingCodeTags = parsedTitle.codeTags,
                items = finalItems,
            )
        }
    }

    suspend fun authenticateByName(
        serverUrl: String,
        username: String,
        password: String,
    ): JellyfinLoginState = withContext(Dispatchers.IO) {
        val normalizedUrl = validateServerUrl(serverUrl)
            ?: return@withContext JellyfinLoginState.Failure(
                if (serverUrl.isBlank()) {
                    JellyfinConnectionError.EmptyServerUrl
                } else {
                    JellyfinConnectionError.InvalidUrl
                },
            )

        val trimmedUsername = username.trim()
        if (trimmedUsername.isEmpty()) {
            return@withContext JellyfinLoginState.Failure(JellyfinConnectionError.EmptyUsername)
        }

        val requestResult = catchRequestError(
            block = {
                val response = try {
                    httpClient.post {
                        url {
                            takeFrom(normalizedUrl)
                            appendEncodedPathSegments("Users", "AuthenticateByName")
                        }
                        header("Authorization", buildAuthorizationHeader())
                        contentType(ContentType.Application.Json)
                        setBody(JellyfinAuthRequest(username = trimmedUsername, pw = password))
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
                    val auth = response.body<JellyfinAuthResponse>()
                    val token = auth.accessToken?.takeIf { it.isNotBlank() }
                    val user = auth.user
                    if (token == null || user == null || user.id.isBlank()) {
                        RequestResult.Success(
                            JellyfinLoginState.Failure(JellyfinConnectionError.UnexpectedResponse(null)),
                        )
                    } else {
                        val resolvedUsername = user.name?.takeIf { it.isNotBlank() } ?: trimmedUsername
                        settingsManager.jellyfinApiKey.value = token
                        settingsManager.jellyfinUserId.value = user.id
                        settingsManager.jellyfinUsername.value = resolvedUsername

                        val publicInfo = fetchPublicSystemInfo(normalizedUrl)
                        RequestResult.Success(
                            JellyfinLoginState.Success(
                                username = resolvedUsername,
                                serverName = publicInfo?.serverName?.takeIf { it.isNotBlank() },
                                version = publicInfo?.version?.takeIf { it.isNotBlank() },
                            ),
                        )
                    }
                } catch (e: NoTransformationFoundException) {
                    RequestResult.Success(
                        JellyfinLoginState.Failure(JellyfinConnectionError.UnexpectedResponse(e.message)),
                    )
                } catch (e: JsonConvertException) {
                    RequestResult.Success(
                        JellyfinLoginState.Failure(JellyfinConnectionError.UnexpectedResponse(e.message)),
                    )
                } catch (e: SerializationException) {
                    RequestResult.Success(
                        JellyfinLoginState.Failure(JellyfinConnectionError.UnexpectedResponse(e.message)),
                    )
                }
            },
        )

        when (requestResult) {
            is RequestResult.Success -> requestResult.data
            is RequestResult.Error -> JellyfinLoginState.Failure(
                mapRequestError(requestResult, isPasswordAuth = true),
            )
        }
    }

    suspend fun testConnection(
        serverUrl: String,
        apiKey: String,
        userId: String = settingsManager.jellyfinUserId.value,
    ): JellyfinConnectionTestState = withContext(Dispatchers.IO) {
        val normalizedUrl = validateServerUrl(serverUrl)
            ?: return@withContext JellyfinConnectionTestState.Failure(
                if (serverUrl.isBlank()) {
                    JellyfinConnectionError.EmptyServerUrl
                } else {
                    JellyfinConnectionError.InvalidUrl
                },
            )

        val trimmedKey = apiKey.trim()
        if (trimmedKey.isEmpty()) {
            return@withContext JellyfinConnectionTestState.Failure(JellyfinConnectionError.EmptyApiKey)
        }

        val requestResult = catchRequestError(
            block = {
                if (userId.isNotBlank()) {
                    return@catchRequestError testNormalUserToken(normalizedUrl, trimmedKey, fallbackToAdmin = true)
                }

                val response = try {
                    httpClient.get {
                        url {
                            takeFrom(normalizedUrl)
                            appendEncodedPathSegments("System", "Info")
                        }
                        header("Authorization", buildAuthorizationHeader(trimmedKey))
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
                if (code == 403) {
                    // Normal user tokens receive 403 on /System/Info; verify via /Users/Me instead
                    return@catchRequestError testNormalUserToken(normalizedUrl, trimmedKey, fallbackToAdmin = false)
                }
                if (!response.status.isSuccess()) {
                    return@catchRequestError RequestResult.Error.ApiError(code)
                }

                parseAdminSystemInfo(response)
            },
        )

        when (requestResult) {
            is RequestResult.Success -> requestResult.data
            is RequestResult.Error -> JellyfinConnectionTestState.Failure(
                mapRequestError(requestResult, isPasswordAuth = false),
            )
        }
    }

    private suspend fun testNormalUserToken(
        normalizedUrl: String,
        token: String,
        fallbackToAdmin: Boolean,
    ): RequestResult<JellyfinConnectionTestState> {
        val meResponse = try {
            httpClient.get {
                url {
                    takeFrom(normalizedUrl)
                    appendEncodedPathSegments("Users", "Me")
                }
                header("Authorization", buildAuthorizationHeader(token))
                header("X-Emby-Token", token)
            }
        } catch (_: HttpRequestTimeoutException) {
            return RequestResult.Error.RequestError.Timeout
        } catch (_: ConnectTimeoutException) {
            return RequestResult.Error.RequestError.Timeout
        } catch (_: SocketTimeoutException) {
            return RequestResult.Error.RequestError.Timeout
        }

        val meCode = meResponse.status.value
        if (fallbackToAdmin && (meCode == 400 || meCode == 404)) {
            val adminResponse = httpClient.get {
                url {
                    takeFrom(normalizedUrl)
                    appendEncodedPathSegments("System", "Info")
                }
                header("Authorization", buildAuthorizationHeader(token))
                header("X-Emby-Token", token)
            }
            if (!adminResponse.status.isSuccess()) {
                return RequestResult.Error.ApiError(adminResponse.status.value)
            }
            return parseAdminSystemInfo(adminResponse)
        }

        if (!meResponse.status.isSuccess()) {
            return RequestResult.Error.ApiError(meCode)
        }

        return try {
            val userInfo = meResponse.body<JellyfinUserInfo>()
            if (userInfo.id.isBlank()) {
                RequestResult.Success(
                    JellyfinConnectionTestState.Failure(JellyfinConnectionError.UnexpectedResponse(null)),
                )
            } else {
                settingsManager.jellyfinUserId.value = userInfo.id
                userInfo.name?.takeIf { it.isNotBlank() }?.let {
                    settingsManager.jellyfinUsername.value = it
                }
                val publicInfo = fetchPublicSystemInfo(normalizedUrl)
                RequestResult.Success(
                    JellyfinConnectionTestState.Success(
                        serverName = publicInfo?.serverName?.takeIf { it.isNotBlank() },
                        version = publicInfo?.version?.takeIf { it.isNotBlank() },
                        username = userInfo.name?.takeIf { it.isNotBlank() },
                    ),
                )
            }
        } catch (e: NoTransformationFoundException) {
            RequestResult.Success(
                JellyfinConnectionTestState.Failure(JellyfinConnectionError.UnexpectedResponse(e.message)),
            )
        } catch (e: JsonConvertException) {
            RequestResult.Success(
                JellyfinConnectionTestState.Failure(JellyfinConnectionError.UnexpectedResponse(e.message)),
            )
        } catch (e: SerializationException) {
            RequestResult.Success(
                JellyfinConnectionTestState.Failure(JellyfinConnectionError.UnexpectedResponse(e.message)),
            )
        }
    }

    private suspend fun parseAdminSystemInfo(response: HttpResponse): RequestResult<JellyfinConnectionTestState> = try {
        val info = response.body<JellyfinSystemInfo>()
        if (info.serverName.isNullOrBlank() && info.version.isNullOrBlank()) {
            RequestResult.Success(
                JellyfinConnectionTestState.Failure(JellyfinConnectionError.UnexpectedResponse(null)),
            )
        } else {
            RequestResult.Success(
                JellyfinConnectionTestState.Success(
                    serverName = info.serverName?.takeIf { it.isNotBlank() },
                    version = info.version?.takeIf { it.isNotBlank() },
                    username = null,
                ),
            )
        }
    } catch (e: NoTransformationFoundException) {
        RequestResult.Success(
            JellyfinConnectionTestState.Failure(JellyfinConnectionError.UnexpectedResponse(e.message)),
        )
    } catch (e: JsonConvertException) {
        RequestResult.Success(
            JellyfinConnectionTestState.Failure(JellyfinConnectionError.UnexpectedResponse(e.message)),
        )
    } catch (e: SerializationException) {
        RequestResult.Success(
            JellyfinConnectionTestState.Failure(JellyfinConnectionError.UnexpectedResponse(e.message)),
        )
    }

    private suspend fun fetchPublicSystemInfo(normalizedUrl: String): JellyfinSystemInfo? = runCatching {
        val response = httpClient.get {
            url {
                takeFrom(normalizedUrl)
                appendEncodedPathSegments("System", "Info", "Public")
            }
        }
        if (response.status.isSuccess()) {
            response.body<JellyfinSystemInfo>()
        } else {
            null
        }
    }.getOrNull()

    private fun validateServerUrl(serverUrl: String): String? {
        val normalizedUrl = normalizeBaseUrl(serverUrl) ?: return null
        val parsedUrl = runCatching { Url(normalizedUrl) }.getOrNull()
        return if (parsedUrl == null || parsedUrl.host.isBlank()) null else normalizedUrl
    }

    private fun mapRequestError(
        error: RequestResult.Error,
        isPasswordAuth: Boolean,
    ): JellyfinConnectionError = when (error) {
        is RequestResult.Error.ApiError -> when (error.code) {
            401 -> if (isPasswordAuth) {
                JellyfinConnectionError.InvalidCredentials
            } else {
                JellyfinConnectionError.InvalidApiKey
            }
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
