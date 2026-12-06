package dev.bartuzen.qbitcontroller.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class JellyfinItemsResponse(
    @SerialName("Items")
    val items: List<JellyfinMediaItem> = emptyList(),
    @SerialName("TotalRecordCount")
    val totalRecordCount: Int = 0,
)

@Serializable
data class JellyfinMediaItem(
    @SerialName("Id")
    val id: String = "",
    @SerialName("Name")
    val name: String = "",
    @SerialName("OriginalTitle")
    val originalTitle: String? = null,
    @SerialName("SeriesName")
    val seriesName: String? = null,
    @SerialName("Type")
    val type: String? = null,
    @SerialName("ProductionYear")
    val productionYear: Int? = null,
    @SerialName("Path")
    val path: String? = null,
    @SerialName("Container")
    val container: String? = null,
    @SerialName("MediaSources")
    val mediaSources: List<JellyfinMediaSource> = emptyList(),
) {
    val displayTitle: String
        get() = when {
            type.equals("Episode", ignoreCase = true) && !seriesName.isNullOrBlank() ->
                "$seriesName - ${name.ifBlank { originalTitle.orEmpty() }}"
            name.isNotBlank() -> name
            !originalTitle.isNullOrBlank() -> originalTitle
            else -> id
        }

    val displayPath: String?
        get() = path?.takeIf { it.isNotBlank() }
            ?: mediaSources.firstOrNull { !it.path.isNullOrBlank() }?.path

    val existingFileName: String?
        get() {
            val fromPath = displayPath
                ?.trimEnd('/', '\\')
                ?.substringAfterLast('/')
                ?.substringAfterLast('\\')
                ?.takeIf { it.isNotBlank() }
            return fromPath ?: mediaSources.firstOrNull { !it.name.isNullOrBlank() }?.name?.trim()
        }

    val existingFileStem: String?
        get() = existingFileName
            ?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: existingFileName

    val existingOriginalName: String
        get() = existingFileName
            ?: originalTitle?.takeIf { it.isNotBlank() }
            ?: displayTitle

    val searchableTexts: List<String>
        get() = buildList {
            existingFileName?.let(::add)
            if (name.isNotBlank()) add(name)
            originalTitle?.takeIf { it.isNotBlank() }?.let(::add)
            displayPath?.let(::add)
            mediaSources.forEach { source ->
                source.name?.takeIf { it.isNotBlank() }?.let(::add)
                source.path?.takeIf { it.isNotBlank() }?.let(::add)
            }
        }

    val primaryVideoStream: JellyfinMediaStream?
        get() = mediaSources
            .firstOrNull { source ->
                source.mediaStreams.any { it.type.equals("Video", ignoreCase = true) }
            }
            ?.mediaStreams
            ?.firstOrNull { it.type.equals("Video", ignoreCase = true) }

    val resolvedContainer: String?
        get() = (mediaSources.firstOrNull()?.container ?: container)
            ?.takeIf { it.isNotBlank() }
            ?.uppercase()

    val resolutionLabel: String?
        get() {
            val stream = primaryVideoStream ?: return null
            val height = stream.height ?: 0
            val width = stream.width ?: 0
            return when {
                height >= 4000 || width >= 7000 -> "4320p (8K)"
                height >= 2000 || width >= 3800 -> "2160p (4K)"
                height >= 1400 || width >= 2500 -> "1440p"
                height >= 1000 || width >= 1800 -> "1080p"
                height >= 680 || width >= 1200 -> "720p"
                height > 0 -> "${height}p"
                else -> null
            }
        }

    val formatSummary: String?
        get() {
            val stream = primaryVideoStream
            val codec = stream?.codec?.takeIf { it.isNotBlank() }?.uppercase()
            val dynamicRange = stream?.videoRangeType
                ?.takeIf { it.isNotBlank() && !it.equals("SDR", ignoreCase = true) }
                ?: stream?.videoRange
                    ?.takeIf { it.isNotBlank() && !it.equals("SDR", ignoreCase = true) }

            val parts = listOfNotNull(resolutionLabel, codec, dynamicRange, resolvedContainer).distinct()
            return if (parts.isNotEmpty()) {
                parts.joinToString(" · ")
            } else {
                stream?.displayTitle?.takeIf { it.isNotBlank() }
            }
        }
}

@Serializable
data class JellyfinMediaSource(
    @SerialName("Id")
    val id: String? = null,
    @SerialName("Name")
    val name: String? = null,
    @SerialName("Path")
    val path: String? = null,
    @SerialName("Container")
    val container: String? = null,
    @SerialName("Size")
    val size: Long? = null,
    @SerialName("MediaStreams")
    val mediaStreams: List<JellyfinMediaStream> = emptyList(),
)

@Serializable
data class JellyfinMediaStream(
    @SerialName("Type")
    val type: String? = null,
    @SerialName("Codec")
    val codec: String? = null,
    @SerialName("DisplayTitle")
    val displayTitle: String? = null,
    @SerialName("Width")
    val width: Int? = null,
    @SerialName("Height")
    val height: Int? = null,
    @SerialName("VideoRange")
    val videoRange: String? = null,
    @SerialName("VideoRangeType")
    val videoRangeType: String? = null,
)

sealed interface JellyfinDuplicateCheckState {
    data object Disabled : JellyfinDuplicateCheckState

    data object Idle : JellyfinDuplicateCheckState

    data class Checking(val query: String) : JellyfinDuplicateCheckState

    data class NoDuplicates(val query: String) : JellyfinDuplicateCheckState

    data class DuplicatesFound(
        val query: String,
        val rawInputTitle: String,
        val isCodeMatch: Boolean,
        val items: List<JellyfinMediaItem>,
    ) : JellyfinDuplicateCheckState

    data class Unavailable(
        val query: String,
        val reason: String? = null,
    ) : JellyfinDuplicateCheckState
}

@Serializable
data class JellyfinSystemInfo(
    @SerialName("ServerName")
    val serverName: String? = null,
    @SerialName("Version")
    val version: String? = null,
)

@Serializable
data class JellyfinAuthRequest(
    @SerialName("Username")
    val username: String,
    @SerialName("Pw")
    val pw: String,
)

@Serializable
data class JellyfinUserInfo(
    @SerialName("Id")
    val id: String = "",
    @SerialName("Name")
    val name: String? = null,
)

@Serializable
data class JellyfinAuthResponse(
    @SerialName("AccessToken")
    val accessToken: String? = null,
    @SerialName("User")
    val user: JellyfinUserInfo? = null,
)

sealed interface JellyfinLoginState {
    data object Idle : JellyfinLoginState

    data object LoggingIn : JellyfinLoginState

    data class Success(
        val username: String,
        val serverName: String?,
        val version: String?,
    ) : JellyfinLoginState

    data class Failure(
        val error: JellyfinConnectionError,
    ) : JellyfinLoginState
}

sealed interface JellyfinConnectionTestState {
    data object Idle : JellyfinConnectionTestState

    data object Testing : JellyfinConnectionTestState

    data class Success(
        val serverName: String?,
        val version: String?,
        val username: String? = null,
    ) : JellyfinConnectionTestState

    data class Failure(
        val error: JellyfinConnectionError,
    ) : JellyfinConnectionTestState
}

sealed interface JellyfinConnectionError {
    data object EmptyServerUrl : JellyfinConnectionError

    data object EmptyApiKey : JellyfinConnectionError

    data object EmptyUsername : JellyfinConnectionError

    data object InvalidUrl : JellyfinConnectionError

    data object InvalidApiKey : JellyfinConnectionError

    data object InvalidCredentials : JellyfinConnectionError

    data object Forbidden : JellyfinConnectionError

    data object EndpointNotFound : JellyfinConnectionError

    data class HttpError(val code: Int) : JellyfinConnectionError

    data object CannotConnect : JellyfinConnectionError

    data object UnknownHost : JellyfinConnectionError

    data object Timeout : JellyfinConnectionError

    data object NoInternet : JellyfinConnectionError

    data class SslError(val detail: String?) : JellyfinConnectionError

    data class UnexpectedResponse(val detail: String?) : JellyfinConnectionError

    data class Unknown(val detail: String) : JellyfinConnectionError
}
