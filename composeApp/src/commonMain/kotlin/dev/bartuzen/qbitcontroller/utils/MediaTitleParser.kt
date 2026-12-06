package dev.bartuzen.qbitcontroller.utils

import io.ktor.http.decodeURLQueryComponent

data class ParsedMediaTitle(
    val rawTitle: String,
    val query: String,
    val year: Int? = null,
    val isCodeMatch: Boolean = false,
)

object MediaTitleParser {
    private val extensionRegex = Regex(
        "\\.(?:torrent|mkv|mp4|avi|mov|wmv|flv|webm|m2ts|ts|iso|rmvb|mpg|mpeg)$",
        RegexOption.IGNORE_CASE,
    )

    // Rule A: Match standardized media codes including suffixes (e.g., ABCD-123, abcd-123, ABCD-123-CU, ABCD-123C)
    private val fc2CodeRegex = Regex(
        pattern = "(?:^|[^A-Za-z0-9])FC2[-_\\s]?PPV[-_\\s]?([0-9]{5,7})(?=$|[^0-9])",
        option = RegexOption.IGNORE_CASE,
    )

    private val codeRegex = Regex(
        pattern = "(?:^|[^A-Za-z0-9]|[0-9]{3})([A-Za-z]{2,5})([-_]?)([0-9]{3,5})" +
            "(?=$|[^A-Za-z0-9]|(?:c|u|cu|uc|ch|sub|chs|cht|4k|hd|fhd)(?=$|[^A-Za-z0-9]))",
        option = RegexOption.IGNORE_CASE,
    )

    // Technical tokens that resemble [A-Z]{2,5}[0-9]{3,5} and should not be misclassified as Rule A codes
    private val excludedCodeTokens = setOf(
        "BT2020",
        "BT709",
        "REC709",
        "REC2020",
        "HD1080",
        "HD720",
        "FHD1080",
        "UHD2160",
        "BD1080",
        "BD720",
        "WEB1080",
        "WEB2160",
        "HEVC265",
        "AVC264",
        "MPEG2",
        "MPEG4",
    )

    private val regularReleaseIndicators = listOf(
        "2160p",
        "1080p",
        "720p",
        "480p",
        "4k",
        "uhd",
        "bluray",
        "blu-ray",
        "bdrip",
        "remux",
        "web-dl",
        "webdl",
        "webrip",
        "hdtv",
        "x264",
        "x265",
        "hevc",
        "h\\.?264",
        "h\\.?265",
    )

    private val regularReleaseIndicatorRegex = Regex(
        pattern = "(?:^|[^A-Za-z0-9])(${regularReleaseIndicators.joinToString("|")})(?=$|[^A-Za-z0-9])",
        option = RegexOption.IGNORE_CASE,
    )

    // Rule B helpers
    private val leadingBracketTagsRegex = Regex("^(?:\\s*(?:\\[[^\\]]*]|【[^】]*】)\\s*)+")
    private val trailingBracketTagsRegex = Regex("(?:\\s*(?:\\[[^\\]]*]|【[^】]*】)\\s*)+$")
    private val anyBracketTagRegex = Regex("\\[[^\\]]*]|【[^】]*】")
    private val yearRegex = Regex("(?:^|[^0-9])(19\\d{2}|20\\d{2})(?=$|[^0-9])")

    private val cutoffTokens = listOf(
        "s\\d{1,2}(?:e\\d{1,3})?",
        "ep?\\d{1,3}",
        "season\\s*\\d{1,2}",
        "2160p",
        "1080p",
        "1080i",
        "720p",
        "576p",
        "480p",
        "4k",
        "8k",
        "uhd",
        "remux",
        "bluray",
        "blu-ray",
        "bdrip",
        "brrip",
        "web-dl",
        "webdl",
        "webrip",
        "hdtv",
        "dvdrip",
        "x264",
        "x265",
        "h264",
        "h265",
        "hevc",
        "avc",
        "av1",
    )

    private val seasonEpisodeOrTechCutoffRegex = Regex(
        pattern = "(?:^|\\s)(?:${cutoffTokens.joinToString("|")})(?:\\s|$)",
        option = RegexOption.IGNORE_CASE,
    )

    private val noiseTokens = listOf(
        "2160p",
        "1080p",
        "1080i",
        "720p",
        "576p",
        "480p",
        "4k",
        "8k",
        "uhd",
        "fhd",
        "hd",
        "sd",
        "remux",
        "bluray",
        "blu-ray",
        "bdrip",
        "brrip",
        "bdremux",
        "web-dl",
        "webdl",
        "webrip",
        "web",
        "hdtv",
        "dvdrip",
        "dvd",
        "x264",
        "x265",
        "h264",
        "h265",
        "h\\s+264",
        "h\\s+265",
        "hevc",
        "avc",
        "av1",
        "vp9",
        "xvid",
        "divx",
        "10bit",
        "8bit",
        "12bit",
        "hdr10\\+",
        "hdr10",
        "hdr",
        "sdr",
        "dovi",
        "dv",
        "atmos",
        "truehd",
        "dts-hd",
        "dtshd",
        "dts",
        "ddp\\d(?:\\s+\\d)?",
        "dd\\d(?:\\s+\\d)?",
        "ddp",
        "ac3",
        "eac3",
        "aac",
        "flac",
        "opus",
        "mp3",
        "lpcm",
        "proper",
        "repack",
        "rerip",
        "internal",
        "extended",
        "unrated",
        "imax",
        "complete",
        "multi",
        "dual",
        "chs",
        "cht",
        "sub",
        "subs",
        "dub",
        "raw",
    )

    private val noiseTokenRegex = Regex(
        pattern = "(?:^|\\s)(?:${noiseTokens.joinToString("|")})(?=\\s|$)",
        option = RegexOption.IGNORE_CASE,
    )
    private val magnetDnRegex = Regex("(?:^|[?&])dn=([^&]+)", RegexOption.IGNORE_CASE)
    private val multiSpaceRegex = Regex("\\s+")

    fun parse(rawTitle: String): ParsedMediaTitle? {
        val trimmed = rawTitle.trim()
        if (trimmed.isEmpty()) {
            return null
        }

        val withoutExtension = stripKnownExtension(trimmed)
        if (withoutExtension.isEmpty()) {
            return null
        }

        // Rule A: Standardized code extraction takes highest priority
        matchCode(withoutExtension)?.let { code ->
            return ParsedMediaTitle(
                rawTitle = trimmed,
                query = code,
                year = null,
                isCodeMatch = true,
            )
        }

        // Rule B: Regular movie / TV series title cleaning
        return parseRegularTitle(trimmed, withoutExtension)
    }

    fun parseFromLink(link: String): ParsedMediaTitle? {
        val extracted = extractTitleFromLink(link) ?: return null
        return parse(extracted)
    }

    fun parseFromFileName(fileName: String): ParsedMediaTitle? = parse(fileName)

    /**
     * Generates search query variants for a normalized code so Jellyfin hits both
     * hyphenated (`ABCD-123`, `ABCD-123-CU`, `abcd-123`) and compact (`ABCD123`) naming styles.
     */
    fun codeSearchVariants(normalizedCode: String): List<String> {
        val upper = normalizedCode.trim().uppercase()
        if (upper.isEmpty()) {
            return emptyList()
        }
        val compact = upper.replace("-", "")
        return if (compact != upper) {
            listOf(upper, compact)
        } else {
            listOf(upper)
        }
    }

    /**
     * Checks whether [candidateText] contains the same normalized media code (case-insensitive,
     * ignoring `-`/`_`/spaces, tolerating suffixes like `-C`, `-U`, `-CU`, `-UC`, `C`, `4K`),
     * while rejecting longer-number false positives (e.g. `ABCD-1234` will NOT match `ABCD-123`).
     */
    fun matchesCode(normalizedCode: String, candidateText: String?): Boolean {
        if (candidateText.isNullOrBlank()) {
            return false
        }
        val upper = normalizedCode.trim().uppercase()
        if (upper.startsWith("FC2-PPV-")) {
            val digits = upper.removePrefix("FC2-PPV-").trimStart('0').ifEmpty { "0" }
            val pattern = Regex(
                pattern = "(?:^|[^A-Za-z])FC2[-_\\s]?(?:PPV[-_\\s]?)?0*${Regex.escape(digits)}(?=$|[^0-9])",
                option = RegexOption.IGNORE_CASE,
            )
            return pattern.containsMatchIn(candidateText)
        }

        val separatorIndex = upper.indexOf('-')
        if (separatorIndex <= 0 || separatorIndex >= upper.lastIndex) {
            return candidateText.contains(upper, ignoreCase = true)
        }
        val letters = upper.substring(0, separatorIndex)
        val digits = upper.substring(separatorIndex + 1).trimStart('0').ifEmpty { "0" }
        val pattern = Regex(
            pattern = "(?:^|[^A-Za-z])${Regex.escape(letters)}[-_\\s]?0*${Regex.escape(digits)}(?=$|[^0-9])",
            option = RegexOption.IGNORE_CASE,
        )
        return pattern.containsMatchIn(candidateText)
    }

    fun isLongerCodeCollision(normalizedCode: String, candidateText: String?): Boolean {
        if (candidateText.isNullOrBlank()) {
            return false
        }
        val upper = normalizedCode.trim().uppercase()
        val separatorIndex = upper.indexOf('-')
        if (separatorIndex <= 0 || separatorIndex >= upper.lastIndex) {
            return false
        }
        val letters = upper.substring(0, separatorIndex)
        val digits = upper.substring(separatorIndex + 1)
        val collisionPattern = Regex(
            pattern = "(?:^|[^A-Za-z])${Regex.escape(letters)}[-_\\s]?${Regex.escape(digits)}[0-9]",
            option = RegexOption.IGNORE_CASE,
        )
        return collisionPattern.containsMatchIn(candidateText)
    }

    fun extractTitleFromLink(link: String): String? {
        val trimmed = link.trim()
        if (trimmed.isEmpty()) {
            return null
        }

        if (trimmed.startsWith("magnet:", ignoreCase = true)) {
            val dnRaw = magnetDnRegex.find(trimmed)?.groupValues?.getOrNull(1) ?: return null
            return decodeUrlSafe(dnRaw).trim().takeIf { it.isNotEmpty() }
        }

        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            val withoutQuery = trimmed.substringBefore('?').substringBefore('#')
            val segment = withoutQuery.substringAfterLast('/')
            if (segment.isBlank()) {
                return null
            }
            val decoded = decodeUrlSafe(segment).trim()
            return decoded.takeIf { it.isNotEmpty() }
        }

        return trimmed
    }

    /**
     * Lightweight, zero-dependency Bencode parser that safely extracts `info.name.utf-8` or `info.name`
     * from a local `.torrent` file. Returns null if the bytes are invalid or truncated.
     */
    fun extractTitleFromTorrentBytes(bytes: ByteArray): String? {
        if (bytes.isEmpty() || bytes[0].toInt().toChar() != 'd') {
            return null
        }

        return runCatching {
            val reader = BencodeReader(bytes)
            reader.extractInfoName()?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun stripKnownExtension(input: String): String {
        var current = input.trim()
        // Handle double extensions like Movie.2024.mkv.torrent
        repeat(2) {
            val stripped = extensionRegex.replace(current, "").trim()
            if (stripped == current) {
                return current
            }
            current = stripped
        }
        return current
    }

    private fun matchCode(text: String): String? {
        fc2CodeRegex.find(text)?.let { fc2Match ->
            return "FC2-PPV-${fc2Match.groupValues[1]}"
        }

        val hasRegularTags = regularReleaseIndicatorRegex.containsMatchIn(text)
        for (match in codeRegex.findAll(text)) {
            val letters = match.groupValues[1]
            val separator = match.groupValues[2]
            val digits = match.groupValues[3]
            val upperLetters = letters.uppercase()
            val compactToken = "$upperLetters$digits"

            if (compactToken in excludedCodeTokens) {
                continue
            }

            // Avoid misclassifying regular movie titles like "Dune_2024.1080p.BluRay" as code "DUNE-2024"
            val numericYear = if (digits.length == 4) digits.toIntOrNull() else null
            if (numericYear != null && numericYear in 1900..2099) {
                val isLikelyRegularMovieYear = separator == "_" ||
                    (letters != upperLetters && hasRegularTags) ||
                    (separator.isEmpty() && hasRegularTags)
                if (isLikelyRegularMovieYear) {
                    continue
                }
            }

            return "$upperLetters-$digits"
        }
        return null
    }

    private fun parseRegularTitle(rawTitle: String, withoutExtension: String): ParsedMediaTitle? {
        // 1. Strip leading/trailing bracket release-group tags [Group] / 【发布组】
        var cleaned = withoutExtension
            .replace(leadingBracketTagsRegex, "")
            .replace(trailingBracketTagsRegex, "")
            .trim()

        if (cleaned.isEmpty()) {
            cleaned = withoutExtension.replace(anyBracketTagRegex, " ").trim()
        } else {
            val withoutInnerBrackets = cleaned.replace(anyBracketTagRegex, " ").trim()
            if (withoutInnerBrackets.isNotEmpty()) {
                cleaned = withoutInnerBrackets
            }
        }

        // 2. Match 4-digit release year (19xx / 20xx) and keep text preceding the year
        var detectedYear: Int? = null
        for (match in yearRegex.findAll(cleaned)) {
            val yearGroup = match.groups[1] ?: continue
            val beforeYear = cleaned.substring(0, yearGroup.range.first)
                .trim { !it.isLetterOrDigit() }
            if (beforeYear.isNotEmpty()) {
                detectedYear = yearGroup.value.toIntOrNull()
                cleaned = cleaned.substring(0, yearGroup.range.first)
                break
            }
        }

        // 3. Replace '.' and '_' with spaces
        cleaned = cleaned
            .replace('.', ' ')
            .replace('_', ' ')
            .replace('(', ' ')
            .replace(')', ' ')
            .replace(multiSpaceRegex, " ")
            .trim()

        // If no year was found, cut off trailing season/episode or technical tag section when preceded by a title
        if (detectedYear == null) {
            val cutoffMatch = seasonEpisodeOrTechCutoffRegex.find(cleaned)
            if (cutoffMatch != null) {
                val prefix = cleaned.substring(0, cutoffMatch.range.first).trim()
                if (prefix.isNotEmpty()) {
                    cleaned = prefix
                }
            }
        }

        // Filter remaining technical noise tokens
        var previous: String
        do {
            previous = cleaned
            cleaned = noiseTokenRegex.replace(cleaned, " ")
                .replace(multiSpaceRegex, " ")
                .trim()
        } while (cleaned != previous)

        // Trim dangling punctuation left behind after stripping tags/years
        cleaned = cleaned
            .trim { it.isWhitespace() || it in charArrayOf('-', '–', '—', ':', '|', '/', '\\', ',', '+') }
            .replace(multiSpaceRegex, " ")
            .trim()

        if (cleaned.isEmpty()) {
            return null
        }

        // Avoid querying meaningless 1-character ASCII strings while allowing 1-character CJK titles
        if (cleaned.length < 2 && cleaned.all { it.code <= 127 }) {
            return null
        }

        return ParsedMediaTitle(
            rawTitle = rawTitle,
            query = cleaned,
            year = detectedYear,
            isCodeMatch = false,
        )
    }

    private fun decodeUrlSafe(value: String): String =
        runCatching { value.decodeURLQueryComponent(plusIsSpace = true) }.getOrDefault(value)

    private class BencodeReader(private val data: ByteArray) {
        private var pos = 0

        fun extractInfoName(): String? {
            if (pos >= data.size || data[pos].toInt().toChar() != 'd') {
                return null
            }
            pos++ // consume 'd'
            while (pos < data.size && data[pos].toInt().toChar() != 'e') {
                val key = readByteString()?.decodeToString() ?: return null
                if (key == "info") {
                    return readInfoDictName()
                } else if (!skipValue()) {
                    return null
                }
            }
            return null
        }

        private fun readInfoDictName(): String? {
            if (pos >= data.size || data[pos].toInt().toChar() != 'd') {
                return null
            }
            pos++ // consume 'd'
            var fallbackName: String? = null
            while (pos < data.size && data[pos].toInt().toChar() != 'e') {
                val key = readByteString()?.decodeToString() ?: return fallbackName
                when (key) {
                    "name.utf-8" -> {
                        val value = readByteString()?.decodeToString()
                        if (!value.isNullOrBlank()) {
                            return value
                        }
                    }
                    "name" -> {
                        fallbackName = readByteString()?.decodeToString()
                    }
                    else -> {
                        if (!skipValue()) {
                            return fallbackName
                        }
                    }
                }
            }
            return fallbackName
        }

        private fun readByteString(): ByteArray? {
            var length = 0
            var hasDigits = false
            while (pos < data.size) {
                val ch = data[pos].toInt().toChar()
                if (ch in '0'..'9') {
                    hasDigits = true
                    length = length * 10 + (ch - '0')
                    if (length > 10_000_000) {
                        return null
                    }
                    pos++
                } else if (ch == ':' && hasDigits) {
                    pos++ // consume ':'
                    break
                } else {
                    return null
                }
            }
            if (!hasDigits || pos + length > data.size) {
                return null
            }
            val result = data.copyOfRange(pos, pos + length)
            pos += length
            return result
        }

        private fun skipValue(): Boolean {
            if (pos >= data.size) {
                return false
            }
            return when (data[pos].toInt().toChar()) {
                'i' -> {
                    pos++
                    while (pos < data.size && data[pos].toInt().toChar() != 'e') {
                        pos++
                    }
                    if (pos >= data.size) {
                        false
                    } else {
                        pos++ // consume 'e'
                        true
                    }
                }
                'l' -> {
                    pos++
                    while (pos < data.size && data[pos].toInt().toChar() != 'e') {
                        if (!skipValue()) {
                            return false
                        }
                    }
                    if (pos >= data.size) {
                        false
                    } else {
                        pos++
                        true
                    }
                }
                'd' -> {
                    pos++
                    while (pos < data.size && data[pos].toInt().toChar() != 'e') {
                        if (readByteString() == null || !skipValue()) {
                            return false
                        }
                    }
                    if (pos >= data.size) {
                        false
                    } else {
                        pos++
                        true
                    }
                }
                in '0'..'9' -> {
                    var length = 0
                    while (pos < data.size && data[pos].toInt().toChar() in '0'..'9') {
                        length = length * 10 + (data[pos].toInt().toChar() - '0')
                        pos++
                    }
                    if (pos >= data.size || data[pos].toInt().toChar() != ':') {
                        return false
                    }
                    pos++ // consume ':'
                    if (pos + length > data.size) {
                        return false
                    }
                    pos += length
                    true
                }
                else -> false
            }
        }
    }
}
