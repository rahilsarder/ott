package com.ott.tv.data.api

import com.ott.tv.data.model.ChannelGroup
import com.ott.tv.data.model.AuthResponse
import com.ott.tv.data.model.AuthUser
import com.ott.tv.data.model.BrowseResponse
import com.ott.tv.data.model.DevicePollRequest
import com.ott.tv.data.model.DevicePollResponse
import com.ott.tv.data.model.DeviceStartResponse
import com.ott.tv.data.model.HeartbeatRequest
import com.ott.tv.data.model.HomeResponse
import com.ott.tv.data.model.Paginated
import com.ott.tv.data.model.PlaybackSession
import com.ott.tv.data.model.Profile
import com.ott.tv.data.model.RefreshRequest
import com.ott.tv.data.model.SearchResponse
import com.ott.tv.data.model.TitleCard
import com.ott.tv.data.model.TitleDetail
import com.ott.tv.data.model.WatchlistRequest
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface ApiService {

    @POST("devices/start")
    suspend fun startDevicePairing(): DeviceStartResponse

    @POST("devices/poll")
    suspend fun pollDevicePairing(@Body body: DevicePollRequest): DevicePollResponse

    @POST("auth/refresh")
    suspend fun refresh(@Body body: RefreshRequest): AuthResponse

    @POST("auth/logout")
    suspend fun logout(@Body body: RefreshRequest)

    @GET("auth/me")
    suspend fun me(): AuthUser

    @GET("profiles")
    suspend fun profiles(): List<Profile>

    @POST("profiles/{id}/select")
    suspend fun selectProfile(@Path("id") id: String): AuthResponse

    @GET("channels")
    suspend fun channels(): List<ChannelGroup>

    @GET("home")
    suspend fun home(): HomeResponse

    @GET("catalog/titles/{slug}")
    suspend fun titleDetail(@Path("slug") slug: String): TitleDetail

    @GET("catalog/titles")
    suspend fun browseByGenre(
        @Query("genre") genre: String,
        @Query("perPage") perPage: Int = 12,
    ): Paginated<TitleCard>

    @POST("watchlist")
    suspend fun addToWatchlist(@Body body: WatchlistRequest)

    @DELETE("watchlist/{titleId}")
    suspend fun removeFromWatchlist(@Path("titleId") titleId: String)

    /** Flat, not Paginated<TitleCard> — the API returns the whole watchlist in one
     *  response, unlike catalog/browse's cursor-paginated shape. */
    @GET("watchlist")
    suspend fun watchlist(): List<TitleCard>

    @POST("playback/{kind}/{id}")
    suspend fun createPlaybackSession(@Path("kind") kind: String, @Path("id") id: String): PlaybackSession

    @POST("progress")
    suspend fun reportProgress(@Body body: HeartbeatRequest)

    @GET("catalog/browse")
    suspend fun browse(
        @Query("type") type: String,
        @Query("genre") genre: String? = null,
        @Query("language") language: String? = null,
        @Query("sort") sort: String = "recent",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int = 36,
    ): BrowseResponse

    /** Retrofit URL-encodes @Query values, so `q` is passed through raw — do not
     *  pre-encode it. The server ignores anything shorter than two characters, and
     *  SearchViewModel does not call this below that length either. */
    @GET("search")
    suspend fun search(@Query("q") q: String): SearchResponse
}
