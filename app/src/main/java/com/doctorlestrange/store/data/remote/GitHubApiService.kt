package com.doctorlestrange.store.data.remote

import retrofit2.Response
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

interface GitHubApiService {
    @GET("users/{username}")
    suspend fun getUser(
        @Path("username") username: String,
        @Header("If-None-Match") eTag: String? = null,
        @Header("Cache-Control") cacheControl: String? = null
    ): Response<GitHubUserDto>

    @GET("user")
    suspend fun getAuthenticatedUser(
        @Header("Authorization") authHeader: String? = null
    ): Response<GitHubUserDto>

    @GET("users/{username}/repos")
    suspend fun getUserRepos(
        @Path("username") username: String,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1,
        @Query("sort") sort: String = "updated",
        @Query("type") type: String = "owner",
        @Header("If-None-Match") eTag: String? = null,
        @Header("Cache-Control") cacheControl: String? = null
    ): Response<List<GitHubRepoDto>>

    @GET("repos/{owner}/{repo}/releases")
    suspend fun getReleases(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Query("per_page") perPage: Int = 10,
        @Header("Cache-Control") cacheControl: String? = null
    ): Response<List<GitHubReleaseDto>>

    @GET("repos/{owner}/{repo}/readme")
    suspend fun getReadme(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Header("If-None-Match") eTag: String? = null
    ): Response<GitHubReadmeDto>
}
