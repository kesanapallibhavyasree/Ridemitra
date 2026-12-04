package com.ridemitra.app.data.remote

import com.ridemitra.app.data.local.SessionManager
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(private val sessionManager: SessionManager) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val path = original.url.encodedPath

        // Public endpoints do not require Authorization header
        if (path.startsWith("/api/auth/") || path == "/api/health") {
            return chain.proceed(original)
        }

        val token = sessionManager.currentAccessToken()
        if (token.isNullOrBlank()) {
            return chain.proceed(original)
        }

        val authenticated = original.newBuilder()
            .header("Authorization", "Bearer $token")
            .build()
        return chain.proceed(authenticated)
    }
}
