package com.ridemitra.app.data.remote

import com.ridemitra.app.data.local.SessionManager
import com.ridemitra.app.data.remote.api.AuthApi
import com.ridemitra.app.data.remote.dto.RefreshTokenRequest
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

class TokenRefreshAuthenticator(
    private val sessionManager: SessionManager,
    private val authApi: AuthApi
) : Authenticator {

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val path = response.request.url.encodedPath
        if (path.startsWith("/api/auth/")) {
            return null
        }

        // Prevent infinite retry loops
        if (responseCount(response) >= 2) {
            runBlocking { sessionManager.clearSession(notifyExpired = true) }
            return null
        }

        synchronized(lock) {
            val requestToken = response.request.header("Authorization")?.removePrefix("Bearer ")?.trim()
            val latestToken = sessionManager.currentAccessToken()

            // Another thread already refreshed the token
            if (!latestToken.isNullOrBlank() && latestToken != requestToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $latestToken")
                    .build()
            }

            val refreshToken = sessionManager.currentRefreshToken()
            if (refreshToken.isNullOrBlank()) {
                runBlocking { sessionManager.clearSession(notifyExpired = true) }
                return null
            }

            return try {
                val refreshResponse = authApi.refreshCall(RefreshTokenRequest(refreshToken)).execute()
                val body = refreshResponse.body()
                if (refreshResponse.isSuccessful && body != null) {
                    runBlocking { sessionManager.saveAuthSession(body) }
                    response.request.newBuilder()
                        .header("Authorization", "Bearer ${body.accessToken}")
                        .build()
                } else {
                    runBlocking { sessionManager.clearSession(notifyExpired = true) }
                    null
                }
            } catch (_: Exception) {
                runBlocking { sessionManager.clearSession(notifyExpired = true) }
                null
            }
        }
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
