package com.apexsports.app.data.remote

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class EspnScoreboardResponse(
    val leagues: List<EspnLeagueDto?> = emptyList(),
    val events: List<EspnEventDto?> = emptyList()
)

@Serializable
data class EspnLeagueDto(
    val id: String? = null,
    val name: String? = null,
    val abbreviation: String? = null
)

@Serializable
data class EspnEventDto(
    val id: String? = null,
    val date: String? = null,
    val name: String? = null,
    val shortName: String? = null,
    val status: EspnStatusDto? = null,
    val competitions: List<EspnCompetitionDto?> = emptyList(),
    val weather: EspnWeatherDto? = null
)

@Serializable
data class EspnWeatherDto(
    val displayValue: String? = null,
    val temperature: JsonElement? = null
)

@Serializable
data class EspnOddsDto(
    val details: String? = null,
    val overUnder: JsonElement? = null
)

@Serializable
data class EspnStatusDto(
    val displayClock: String? = null,
    val period: JsonElement? = null,
    val type: EspnStatusTypeDto? = null
)

@Serializable
data class EspnStatusTypeDto(
    val id: String? = null,
    val name: String? = null,
    val state: String? = null,
    val completed: Boolean? = null,
    val description: String? = null,
    val detail: String? = null,
    val shortDetail: String? = null
)

@Serializable
data class EspnCompetitionDto(
    val id: String? = null,
    val date: String? = null,
    val venue: EspnVenueDto? = null,
    val competitors: List<EspnCompetitorDto?> = emptyList(),
    val broadcasts: List<EspnBroadcastDto?> = emptyList(),
    val geoBroadcasts: List<EspnGeoBroadcastDto?> = emptyList(),
    val odds: List<EspnOddsDto?> = emptyList()
)

@Serializable
data class EspnVenueDto(
    val fullName: String? = null
)

@Serializable
data class EspnCompetitorDto(
    val id: String? = null,
    val homeAway: String? = null,
    val score: JsonElement? = null,
    val winner: Boolean? = null,
    val team: EspnTeamDto? = null,
    val athlete: EspnAthleteDto? = null,
    val records: List<EspnRecordDto?> = emptyList()
)

@Serializable
data class EspnAthleteDto(
    val id: String? = null,
    val displayName: String? = null,
    val shortName: String? = null,
    val flag: EspnLogoDto? = null
)

@Serializable
data class EspnTeamDto(
    val id: String? = null,
    val abbreviation: String? = null,
    val displayName: String? = null,
    val shortDisplayName: String? = null,
    val name: String? = null,
    val color: String? = null,
    val alternateColor: String? = null,
    val logo: String? = null,
    val logos: List<EspnLogoDto?> = emptyList()
)

@Serializable
data class EspnLogoDto(
    val href: String? = null
)

@Serializable
data class EspnRecordDto(
    val name: String? = null,
    val type: String? = null,
    val summary: String? = null
)

@Serializable
data class EspnBroadcastDto(
    val market: String? = null,
    val names: List<String?> = emptyList()
)

@Serializable
data class EspnGeoBroadcastDto(
    val media: EspnMediaDto? = null
)

@Serializable
data class EspnMediaDto(
    val shortName: String? = null
)

/**
 * Safely extracts a score string whether ESPN encodes it as "3", 3, or {"displayValue":"3"}.
 */
fun JsonElement?.asScoreString(): String {
    return when (this) {
        null -> "0"
        is JsonPrimitive -> contentOrNull?.takeIf { it.isNotBlank() && it != "null" } ?: "0"
        is JsonObject -> {
            (this["displayValue"] ?: this["value"])?.let { it as? JsonPrimitive }
                ?.contentOrNull?.takeIf { it.isNotBlank() && it != "null" } ?: "0"
        }
        else -> "0"
    }
}

fun JsonElement?.asNumberStringOrNull(): String? {
    val prim = this as? JsonPrimitive ?: return null
    return prim.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
}
