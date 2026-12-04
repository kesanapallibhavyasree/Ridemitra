package com.ridemitra.app.data.remote.api

import com.ridemitra.app.data.remote.dto.AuthResponse
import com.ridemitra.app.data.remote.dto.DriverRegistrationRequest
import com.ridemitra.app.data.remote.dto.HealthResponse
import com.ridemitra.app.data.remote.dto.LoginRequest
import com.ridemitra.app.data.remote.dto.MessageResponse
import com.ridemitra.app.data.remote.dto.PassengerRegistrationRequest
import com.ridemitra.app.data.remote.dto.RefreshTokenRequest
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface AuthApi {

    @GET("api/health")
    suspend fun health(): HealthResponse

    @POST("api/auth/register/passenger")
    suspend fun registerPassenger(@Body request: PassengerRegistrationRequest): AuthResponse

    @POST("api/auth/register/driver")
    suspend fun registerDriver(@Body request: DriverRegistrationRequest): AuthResponse

    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("api/auth/refresh")
    fun refreshCall(@Body request: RefreshTokenRequest): Call<AuthResponse>

    @POST("api/auth/logout")
    suspend fun logout(@Body request: RefreshTokenRequest? = null): MessageResponse
}
