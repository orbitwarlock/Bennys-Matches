package com.apexsports.app.domain.model

import kotlinx.serialization.Serializable

enum class StreamFormat(val extension: String, val label: String) {
    AUTO("auto", "Auto"),
    TS("ts", "MPEG-TS (.ts)"),
    HLS("m3u8", "HLS (.m3u8)");

    fun opposite(): StreamFormat = if (this == TS) HLS else TS

    companion object {
        fun fromExtension(ext: String?): StreamFormat =
            entries.firstOrNull { it.extension.equals(ext, ignoreCase = true) } ?: AUTO
    }
}

@Serializable
enum class IptvSourceType {
    NONE,
    XTREAM,
    M3U_URL,
    M3U_FILE
}

@Serializable
data class PlaylistProfile(
    val id: String,
    val name: String,
    val sourceType: IptvSourceType,
    val displayTitle: String,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val m3uUrl: String = "",
    val epgUrl: String = "",
    val localFileName: String? = null,
    val isEnabled: Boolean = true,
    val isPreferred: Boolean = false,
    val sourceNumber: Int = 1,
    val status: String? = "Active",
    val expiresAt: String? = null,
    val maxConnections: String? = null,
    val activeConnections: String? = null,
    val channelCount: Int = 0,
    val categoryCount: Int = 0,
    val epgProgramCount: Int = 0,
    val epgCoveragePercent: Int = 0,
    val lastSyncedEpochMillis: Long? = null,
    val lastEpgSyncedEpochMillis: Long? = null,
    val m3uEtag: String? = null,
    val m3uLastModified: String? = null,
    val epgEtag: String? = null,
    val epgLastModified: String? = null,
    val lastFailedEpochMillis: Long? = null
)

data class IptvCategory(
    val id: String,
    val name: String,
    val channelCount: Int = 0,
    val isPpv: Boolean = false
)

@Serializable
data class IptvChannel(
    val id: String,
    val name: String,
    val streamUrl: String,
    val fallbackStreamUrl: String? = null,
    val logoUrl: String? = null,
    val groupTitle: String = "Uncategorized",
    val categoryId: String? = null,
    val tvgId: String? = null,
    val tvgName: String? = null,
    val epgChannelId: String? = null,
    val playlistId: String = "default",
    val playlistName: String = "",
    val language: String = "unknown", // en, es, other, unknown
    val catchupType: String? = null,
    val catchupDays: Int = 0,
    val catchupSource: String? = null,
    val isPpv: Boolean = false
) {
    val matchName: String
        get() = name.ifBlank { tvgName.orEmpty() }

    val supportsCatchup: Boolean
        get() = catchupDays > 0 || !catchupType.isNullOrBlank()
}

data class EpgProgram(
    val id: Long = 0,
    val channelTvgId: String,
    val title: String,
    val description: String? = null,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val sourcePlaylistId: String = "default",
    val isLiveFlag: Boolean = false
)

data class ChannelMatch(
    val channel: IptvChannel,
    val matchedBroadcast: String,
    val score: Int,
    val qualityTag: String? = null,
    val matchReason: String? = null,
    val isPinned: Boolean = false,
    val currentProgramTitle: String? = null
)

@Serializable
data class ReplayCandidate(
    val channel: IptvChannel,
    val programTitle: String,
    val replayUrl: String,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val isConfirmed: Boolean,
    val reason: String
)

@Serializable
data class ReplayEventGroup(
    val game: Game,
    val airedLabel: String, // "Aired today" / "Aired yesterday"
    val candidates: List<ReplayCandidate>
)

@Serializable
data class ContinueWatchingItem(
    val channelId: String,
    val channelName: String,
    val eventTitle: String? = null,
    val playlistName: String = "",
    val timestampMillis: Long
)

enum class CategorySortMode(val label: String) {
    PLAYLIST_DEFAULT("Playlist Default"),
    ALPHABETICAL("A–Z");

    companion object {
        fun fromName(raw: String?): CategorySortMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PLAYLIST_DEFAULT
    }
}

enum class RefreshInterval(val seconds: Int, val label: String) {
    MANUAL(0, "Manual"),
    SECONDS_15(15, "15s"),
    SECONDS_30(30, "30s"),
    SECONDS_60(60, "60s");

    companion object {
        fun fromSeconds(seconds: Int): RefreshInterval =
            entries.firstOrNull { it.seconds == seconds } ?: SECONDS_30
    }
}

enum class PlaylistRefreshSchedule(val hours: Int, val label: String) {
    MANUAL(0, "Manual"),
    EVERY_6H(6, "Every 6h"),
    DAILY(24, "Daily (24h)");

    companion object {
        fun fromHours(hours: Int): PlaylistRefreshSchedule =
            entries.firstOrNull { it.hours == hours } ?: DAILY
    }
}

enum class StallTimeoutOption(val seconds: Int, val label: String) {
    DISABLED(0, "Off"),
    SEC_6(6, "6s"),
    SEC_12(12, "12s"),
    SEC_20(20, "20s"),
    SEC_30(30, "30s");

    companion object {
        fun fromSeconds(seconds: Int): StallTimeoutOption =
            entries.firstOrNull { it.seconds == seconds } ?: SEC_12
    }
}

enum class BufferProfile(val minMs: Int, val maxMs: Int, val playbackMs: Int, val label: String) {
    LIGHT(4_000, 9_000, 1_200, "Light (~9s)"),
    BALANCED(6_000, 18_000, 1_800, "Balanced (~18s)"),
    DEEP(10_000, 30_000, 2_500, "Deep (~30s)");

    companion object {
        fun fromName(raw: String?): BufferProfile =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

enum class AdaptiveQualityCap(val maxHeight: Int, val label: String) {
    P720(720, "Up to 720p"),
    P1080(1080, "Up to 1080p"),
    FULL(Int.MAX_VALUE, "Full (4K)");

    companion object {
        fun fromHeight(h: Int): AdaptiveQualityCap =
            entries.firstOrNull { it.maxHeight == h } ?: FULL
    }
}

enum class VideoResizePreference(val label: String) {
    FIT("Fit"),
    STRETCH("Stretch"),
    ZOOM("Zoom");

    companion object {
        fun fromName(raw: String?): VideoResizePreference =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FIT
    }
}

enum class UserAgentPreset(val label: String, val value: String) {
    MATCHDAY("Matchday", "SanchezMatchday/2.0 (Android)"),
    VLC("VLC", "VLC/3.0.20 LibVLC/3.0.20");

    companion object {
        fun fromName(raw: String?): UserAgentPreset =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: VLC
    }
}

enum class PreferredRegion(val code: String, val label: String) {
    US("us", "US"),
    UK("uk", "UK"),
    CA("ca", "CA"),
    AU("au", "AU"),
    ALL("all", "All");

    companion object {
        fun fromCode(code: String?): PreferredRegion =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: US
    }
}

enum class SportsTextureStyle {
    NONE,
    SOCCER_PITCH,
    BASKETBALL_COURT,
    FOOTBALL_GRIDIRON,
    BASEBALL_DIAMOND,
    HOCKEY_RINK,
    STADIUM_RAYS
}

enum class EventCardStyle(val id: String, val label: String, val subtitle: String) {
    DIAGONAL("diagonal", "Diagonal Slash", "Angled split of both solid team colors"),
    SPLIT_50_50("split50", "50/50 Color Split", "Crisp vertical away & home split"),
    ROW_BANDS("row_bands", "Row Tint Bands", "Each team row wears its own color strip"),
    SIDE_BARS("side_bars", "Side Color Bars", "Matte dark card with bold color pills"),
    GLOW_FRAME("glow_frame", "Dual-Color Frame", "Minimal dark card with gradient border"),
    JERSEY_WEDGES("wedges", "Corner Wedges", "Angled team bumper stripes on edges"),
    GRADIENT("gradient", "Soft Gradient", "Classic smooth blend across card");

    companion object {
        fun fromId(id: String?): EventCardStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DIAGONAL
    }
}

enum class AppThemeOption(val id: String, val label: String, val subtitle: String) {
    MIDNIGHT("midnight", "Midnight", "Apple Sports true black"),
    PITCH_EMERALD("emerald", "Pitch Emerald", "Stadium turf + pitch lines"),
    LIGHT("light", "Daylight", "Crisp bright light mode"),
    HARDWOOD_COURT("hardwood", "Hardwood", "Warm court amber + key arc"),
    GRIDIRON_TURF("gridiron", "Gridiron", "Bright turf + yard hashes"),
    DIAMOND_CLAY("diamond", "Ballpark", "Sky navy + diamond chalk"),
    RINK_ICE("rink_ice", "Rink Ice", "Frosty blue + ice crease"),
    ARENA_SKY("arena_sky", "Arena Sky", "Bright electric blue + rays"),
    MIAMI_HEAT("miami_heat", "Sunset Court", "Vibrant coral-magenta glow");

    companion object {
        fun fromId(id: String?): AppThemeOption = when (id?.lowercase()) {
            "midnight", "slate", "arctic", "gold_rush", "gold", "mint_carbon", "mint" -> MIDNIGHT
            "emerald", "christmas", "pitch", "obsidian", "matchday_obsidian" -> PITCH_EMERALD
            "light", "daylight" -> LIGHT
            "hardwood", "hardwood_court", "court" -> HARDWOOD_COURT
            "gridiron", "gridiron_turf" -> GRIDIRON_TURF
            "diamond", "diamond_clay", "ballpark" -> DIAMOND_CLAY
            "rink_ice", "ice", "arctic_night", "teal" -> RINK_ICE
            "arena_sky", "cobalt", "snowfall" -> ARENA_SKY
            "miami_heat", "coral", "sunset", "crimson", "crimson_arena", "fight_night", "violet", "royal" -> MIAMI_HEAT
            else -> entries.firstOrNull { it.id == id } ?: PITCH_EMERALD
        }
    }
}

enum class MultiviewLayout(val label: String) {
    AUTO("Auto"),
    SIDE_BY_SIDE("Side by Side"),
    STACKED("Stacked"),
    GRID_BORDERED("Grid (Borders)"),
    GRID_BORDERLESS("Grid (Borderless)"),
    FOCUS("Focus + Small"),
    PIP("PiP")
}

@Serializable
data class SpoilerSettings(
    val hideCompletedScores: Boolean = false,
    val hideAllLiveScores: Boolean = false,
    val hideFavoriteLiveScores: Boolean = false,
    val hideReplayScores: Boolean = true
)

@Serializable
data class NotificationSettings(
    val followedGameStarting: Boolean = true,
    val closeGames: Boolean = false,
    val overtime: Boolean = false,
    val finalResults: Boolean = false,
    val playlistRefreshFailure: Boolean = true,
    val guideRefreshFailure: Boolean = true,
    val subscriptionExpiration: Boolean = true
)

@Serializable
data class UpdateManifest(
    val versionCode: Int = 0,
    val versionName: String = "",
    val apkUrl: String = "",
    val sha256: String = "",
    val releaseNotes: String = "",
    val minAndroidSdk: Int = 26
)

data class UpdateCheckResult(
    val installedVersionName: String,
    val installedVersionCode: Int,
    val manifest: UpdateManifest?,
    val updateAvailable: Boolean,
    val error: String? = null
)
