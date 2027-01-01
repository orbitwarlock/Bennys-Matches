package com.apexsports.app.data.remote

import kotlinx.serialization.json.JsonObject
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

interface EspnApiService {
    @GET("apis/site/v2/sports/{sportPath}/scoreboard")
    suspend fun getScoreboard(
        @Path("sportPath", encoded = true) sportPath: String,
        @Query("dates") dates: String? = null
    ): EspnScoreboardResponse

    @GET("apis/site/v2/sports/{sportPath}/summary")
    suspend fun getEventSummary(
        @Path("sportPath", encoded = true) sportPath: String,
        @Query("event") eventId: String
    ): JsonObject

    @GET("apis/v2/sports/{sportPath}/standings")
    suspend fun getStandings(
        @Path("sportPath", encoded = true) sportPath: String
    ): JsonObject

    @GET("apis/site/v2/sports/{sportPath}/teams")
    suspend fun getTeams(
        @Path("sportPath", encoded = true) sportPath: String,
        @Query("limit") limit: Int = 200
    ): JsonObject

    @GET("apis/site/v2/sports/{sportPath}/teams/{teamId}/schedule")
    suspend fun getTeamSchedule(
        @Path("sportPath", encoded = true) sportPath: String,
        @Path("teamId") teamId: String,
        @Query("fixture") fixture: Boolean? = null
    ): JsonObject
}
