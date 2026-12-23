package com.example.data.api

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit service for Renime API (https://renime-api-7z3a.onrender.com).
 * Supports multi-provider switching via ?provider=animesalt or ?provider=watchanimeworld.
 */
interface AniVaultApiService {

    @GET("api/health")
    suspend fun getHealth(): HealthResponse

    @GET("api/home")
    suspend fun getHome(
        @Query("provider") provider: String = StreamSource.ANIMESALT.key
    ): RenimeHomeResponse

    @GET("api/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("provider") provider: String = StreamSource.ANIMESALT.key
    ): RenimeSearchResponse

    @GET("api/search")
    suspend fun searchSuggestions(
        @Query("suggestion") query: String,
        @Query("provider") provider: String = StreamSource.ANIMESALT.key
    ): RenimeSearchResponse

    @GET("api/info/{id}")
    suspend fun getInfo(
        @Path(value = "id", encoded = true) id: String,
        @Query("provider") provider: String = StreamSource.ANIMESALT.key
    ): RenimeInfoResponse

    @GET("api/episodes/{id}/{season}")
    suspend fun getEpisodes(
        @Path(value = "id", encoded = true) id: String,
        @Path("season") season: Int,
        @Query("provider") provider: String = StreamSource.ANIMESALT.key
    ): RenimeEpisodesResponse

    @GET("api/embed/{episodeSlug}")
    suspend fun getEmbed(
        @Path(value = "episodeSlug", encoded = true) episodeSlug: String,
        @Query("provider") provider: String = StreamSource.ANIMESALT.key
    ): RenimeEmbedResponse

    @GET("api/category/{category}")
    suspend fun getCategory(
        @Path(value = "category", encoded = true) category: String,
        @Query("page") page: Int = 1,
        @Query("provider") provider: String = StreamSource.ANIMESALT.key
    ): RenimeSearchResponse
}
