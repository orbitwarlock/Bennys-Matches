package com.apexsports.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class XtreamAuthResponse(
    @SerialName("user_info")
    val userInfo: XtreamUserInfoDto? = null,
    @SerialName("server_info")
    val serverInfo: XtreamServerInfoDto? = null
)

@Serializable
data class XtreamUserInfoDto(
    val username: String? = null,
    val status: String? = null,
    val auth: JsonElement? = null,
    @SerialName("exp_date")
    val expDate: JsonElement? = null,
    @SerialName("active_cons")
    val activeCons: JsonElement? = null,
    @SerialName("max_connections")
    val maxConnections: JsonElement? = null,
    val message: String? = null
)

@Serializable
data class XtreamServerInfoDto(
    val url: String? = null,
    val port: JsonElement? = null,
    @SerialName("server_protocol")
    val serverProtocol: String? = null,
    val timezone: String? = null
)

@Serializable
data class XtreamCategoryDto(
    @SerialName("category_id")
    val categoryId: JsonElement? = null,
    @SerialName("category_name")
    val categoryName: String? = null,
    @SerialName("parent_id")
    val parentId: JsonElement? = null
)

@Serializable
data class XtreamLiveStreamDto(
    val num: JsonElement? = null,
    val name: String? = null,
    @SerialName("stream_type")
    val streamType: String? = null,
    @SerialName("stream_id")
    val streamId: JsonElement? = null,
    @SerialName("stream_icon")
    val streamIcon: String? = null,
    @SerialName("epg_channel_id")
    val epgChannelId: String? = null,
    @SerialName("category_id")
    val categoryId: JsonElement? = null,
    @SerialName("tv_archive")
    val tvArchive: JsonElement? = null,
    @SerialName("tv_archive_duration")
    val tvArchiveDuration: JsonElement? = null
)

fun JsonElement?.asStringOrNull(): String? {
    val primitive = this as? JsonPrimitive ?: return null
    return primitive.contentOrNull?.takeIf { it.isNotBlank() && it != "null" }
}
