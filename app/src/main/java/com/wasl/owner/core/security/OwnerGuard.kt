package com.wasl.owner.core.security

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/** Server-authoritative guard. A local UID/role flag is never accepted as proof of ownership. */
class OwnerGuard(
    private val supabaseUrl: String,
    private val publishableKey: String,
    private val http: OkHttpClient = OkHttpClient()
) {
    sealed interface Result {
        data object Allowed : Result
        data object Unauthenticated : Result
        data object Forbidden : Result
        data class Unavailable(val message: String) : Result
    }

    suspend fun verify(accessToken: String?): Result = withContext(Dispatchers.IO) {
        if (accessToken.isNullOrBlank()) return@withContext Result.Unauthenticated
        val request = Request.Builder()
            .url("$supabaseUrl/functions/v1/wasl-owner-dashboard")
            .header("apikey", publishableKey)
            .header("Authorization", "Bearer $accessToken")
            .post("{}".toRequestBody("application/json".toMediaType()))
            .build()
        try {
            http.newCall(request).execute().use { response ->
                when {
                    response.code == 401 -> Result.Unauthenticated
                    response.code == 403 -> Result.Forbidden
                    response.isSuccessful -> {
                        val payload = JSONObject(response.body?.string().orEmpty())
                        if (payload.optJSONObject("user")?.optString("id").isNullOrBlank()) Result.Forbidden
                        else Result.Allowed
                    }
                    else -> Result.Unavailable("Owner verification failed: " + response.code)
                }
            }
        } catch (error: Exception) {
            Result.Unavailable(error.message ?: "Network error")
        }
    }
}
