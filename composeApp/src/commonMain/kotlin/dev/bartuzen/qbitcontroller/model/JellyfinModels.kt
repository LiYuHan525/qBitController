package dev.bartuzen.qbitcontroller.model

import dev.bartuzen.qbitcontroller.utils.MediaTitleParser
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
    @SerialName("PremiereDate")
    val premiereDate: String? = null,
    @SerialName("Path")
    val path: String? = null,
    @SerialName("Container")
    val container: String? = null,
    @SerialName("MediaSources")
    val mediaSources: List<JellyfinMediaSource> = emptyList(),
    @SerialName("People")
    val people: List<JellyfinPerson> = emptyList(),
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

    val extractedCode: String?
        get() = listOfNotNull(
            existingFileName,
            originalTitle,
            name,
            displayPath,
        ).firstNotNullOfOrNull { MediaTitleParser.extractCodeAndTags(it)?.first }

    val extractedCodeTags: List<String>
        get() {
            val sources = buildList {
                existingFileName?.let(::add)
                mediaSources.forEach { source ->
                    source.name?.takeIf { it.isNotBlank() }?.let(::add)
                }
                originalTitle?.takeIf { it.isNotBlank() }?.let(::add)
                if (name.isNotBlank()) add(name)
            }
            return sources
                .flatMap { MediaTitleParser.extractCodeTags(it) }
                .distinct()
        }

    val actors: List<String>
        get() = people
            .filter {
                it.type.isNullOrBlank() ||
                    it.type.equals("Actor", ignoreCase = true) ||
                    it.type.equals("GuestStar", ignoreCase = true)
            }
            .mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) }
            .distinct()

    val releaseDateText: String?
        get() = premiereDate
            ?.trim()
            ?.takeIf { it.length >= 10 && it[4] == '-' && it[7] == '-' }
            ?.take(10)
            ?: productionYear?.toString()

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

@Serializable
data class JellyfinPerson(
    @SerialName("Name")
    val name: String? = null,
    @SerialName("Type")
    val type: String? = null,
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
        val incomingCodeTags: List<String> = emptyList(),
        val items: List<JellyfinMediaItem>,
    ) : JellyfinDuplicateCheckState

    data class Unavailable(
        val query: String,
        val reason: String? = null,
    ) : JellyfinDuplicateCheckState
}

enum class JellyfinSearchMode {
    CODE_OR_TITLE,
    ACTOR,
}

sealed interface JellyfinLibrarySearchState {
    data object Idle : JellyfinLibrarySearchState

    data object NotConfigured : JellyfinLibrarySearchState

    data class Searching(
        val query: String,
        val mode: JellyfinSearchMode,
        val minPremiereDate: String? = null,
    ) : JellyfinLibrarySearchState

    data class Results(
        val query: String,
        val mode: JellyfinSearchMode,
        val normalizedCode: String?,
        val minPremiereDate: String? = null,
        val items: List<JellyfinMediaItem>,
    ) : JellyfinLibrarySearchState

    data class Error(
        val query: String,
        val mode: JellyfinSearchMode,
        val minPremiereDate: String? = null,
        val reason: String?,
    ) : JellyfinLibrarySearchState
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
