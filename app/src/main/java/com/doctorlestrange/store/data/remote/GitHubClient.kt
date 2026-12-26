package com.doctorlestrange.store.data.remote

import com.doctorlestrange.store.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

data class RateLimitState(
    val limit: Int = 60,
    val remaining: Int = 60,
    val resetEpochSeconds: Long = 0L,
    val isAuthenticated: Boolean = false,
    val lastUpdatedAt: Long = 0L
) {
    val isExhausted: Boolean get() = remaining <= 0 && lastUpdatedAt > 0L
}

class GitHubClient {
    companion object {
        const val GITHUB_USERNAME = "DoctorLestrange"
        const val PORTFOLIO_URL = "https://doctorlestrange.github.io/"
        const val GITHUB_PROFILE_URL = "https://github.com/DoctorLestrange"
        const val USER_AGENT = "DoctorLestrange-Android/${BuildConfig.VERSION_NAME}"
        private const val BASE_URL = "https://api.github.com/"
    }

    @Volatile
    private var currentToken: String = ""

    private val _rateLimit = MutableStateFlow(RateLimitState())
    val rateLimit: StateFlow<RateLimitState> = _rateLimit.asStateFlow()

    val moshi: Moshi = Moshi.Builder().build()

    private val assetListType = Types.newParameterizedType(List::class.java, CachedReleaseAsset::class.java)
    val assetsAdapter = moshi.adapter<List<CachedReleaseAsset>>(assetListType)

    private val authAndRateInterceptor = Interceptor { chain ->
        val token = currentToken
        val hasOverrideAuth = chain.request().header("Authorization") != null
        val requestBuilder = chain.request().newBuilder()
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", USER_AGENT)
        if (token.isNotBlank() && !hasOverrideAuth) {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        val response = chain.proceed(requestBuilder.build())

        if (!hasOverrideAuth && currentToken == token) {
            val limit = response.header("X-RateLimit-Limit")?.toIntOrNull()
            val remaining = response.header("X-RateLimit-Remaining")?.toIntOrNull()
            val reset = response.header("X-RateLimit-Reset")?.toLongOrNull()
            if (limit != null && remaining != null && reset != null) {
                _rateLimit.value = RateLimitState(
                    limit = limit,
                    remaining = remaining,
                    resetEpochSeconds = reset,
                    isAuthenticated = token.isNotBlank(),
                    lastUpdatedAt = System.currentTimeMillis()
                )
            }
        }
        response
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authAndRateInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val downloadClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val api: GitHubApiService = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubApiService::class.java)

    fun setToken(token: String) {
        val cleaned = token.trim()
        val previous = currentToken
        if (cleaned == previous) return
        currentToken = cleaned
        val isAuth = cleaned.isNotBlank()
        // Reset cached quota immediately when credentials change so clearing a PAT
        // never leaves a stale 5000/hr budget active against the 60/hr public limit.
        _rateLimit.value = if (isAuth) {
            RateLimitState(
                limit = 5000,
                remaining = 5000,
                resetEpochSeconds = 0L,
                isAuthenticated = true,
                lastUpdatedAt = 0L
            )
        } else {
            RateLimitState(
                limit = 60,
                remaining = 60,
                resetEpochSeconds = 0L,
                isAuthenticated = false,
                lastUpdatedAt = 0L
            )
        }
    }
}
