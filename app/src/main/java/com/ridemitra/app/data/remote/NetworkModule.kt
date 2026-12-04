package com.ridemitra.app.data.remote

import android.content.Context
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.ridemitra.app.BuildConfig
import com.ridemitra.app.data.local.SessionManager
import com.ridemitra.app.data.remote.api.AdminApi
import com.ridemitra.app.data.remote.api.AuthApi
import com.ridemitra.app.data.remote.api.DriverApi
import com.ridemitra.app.data.remote.api.PassengerApi
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object NetworkModule {

    @Volatile
    private var initialized = false

    lateinit var sessionManager: SessionManager
        private set

    lateinit var authApi: AuthApi
        private set

    lateinit var passengerApi: PassengerApi
        private set

    lateinit var driverApi: DriverApi
        private set

    lateinit var adminApi: AdminApi
        private set

    fun init(context: Context, baseUrl: String = BuildConfig.API_BASE_URL) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            sessionManager = SessionManager(context.applicationContext)

            val gson: Gson = GsonBuilder().create()
            val logging = HttpLoggingInterceptor().apply {
                redactHeader("Authorization")
                redactHeader("Cookie")
                level = if (BuildConfig.DEBUG) {
                    HttpLoggingInterceptor.Level.BASIC
                } else {
                    HttpLoggingInterceptor.Level.NONE
                }
            }

            // Dedicated plain client for auth/refresh calls (avoids authenticator recursion)
            val authClient = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS)
                .writeTimeout(25, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()

            val authRetrofit = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(authClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()

            authApi = authRetrofit.create(AuthApi::class.java)

            val apiClient = OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(AuthInterceptor(sessionManager))
                .authenticator(TokenRefreshAuthenticator(sessionManager, authApi))
                .addInterceptor(logging)
                .build()

            val apiRetrofit = Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(apiClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()

            passengerApi = apiRetrofit.create(PassengerApi::class.java)
            driverApi = apiRetrofit.create(DriverApi::class.java)
            adminApi = apiRetrofit.create(AdminApi::class.java)

            initialized = true
        }
    }
}
