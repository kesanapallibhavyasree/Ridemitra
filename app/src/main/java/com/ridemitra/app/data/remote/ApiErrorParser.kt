package com.ridemitra.app.data.remote

import com.google.gson.Gson
import com.ridemitra.app.data.remote.dto.ApiErrorResponse
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(
        val message: String,
        val statusCode: Int? = null,
        val fieldErrors: Map<String, String> = emptyMap()
    ) : ApiResult<Nothing>()
}

object ApiErrorParser {
    private val gson = Gson()

    fun parseException(throwable: Throwable): ApiResult.Error {
        return when (throwable) {
            is HttpException -> parseHttpException(throwable)
            is SocketTimeoutException -> ApiResult.Error(
                message = "Request timed out. Please check that the RideMitra server is running."
            )
            is IOException -> ApiResult.Error(
                message = "Unable to connect to RideMitra server. Check your network connection."
            )
            else -> ApiResult.Error(
                message = throwable.message ?: "An unexpected error occurred."
            )
        }
    }

    fun parseHttpException(exception: HttpException): ApiResult.Error {
        val code = exception.code()
        val rawBody = try {
            exception.response()?.errorBody()?.string()
        } catch (_: Exception) {
            null
        }
        val parsed = if (!rawBody.isNullOrBlank()) {
            try {
                gson.fromJson(rawBody, ApiErrorResponse::class.java)
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

        val fieldErrors = parsed?.fieldErrors.orEmpty()
        val baseMessage = parsed?.message?.takeIf { it.isNotBlank() }
            ?: when (code) {
                400 -> "Invalid request. Please check your input."
                401 -> "Your session has expired. Please sign in again."
                403 -> "You do not have permission to perform this action."
                404 -> "Requested resource was not found."
                409 -> "Conflict: this record was modified concurrently. Please retry."
                in 500..599 -> "Server error ($code). Please try again."
                else -> "Request failed (HTTP $code)."
            }

        val fullMessage = if (fieldErrors.isNotEmpty()) {
            val details = fieldErrors.entries.joinToString("; ") { "${it.key}: ${it.value}" }
            "$baseMessage ($details)"
        } else {
            baseMessage
        }
        return ApiResult.Error(message = fullMessage, statusCode = code, fieldErrors = fieldErrors)
    }
}

suspend fun <T> safeApiCall(block: suspend () -> T): ApiResult<T> {
    return try {
        ApiResult.Success(block())
    } catch (t: Throwable) {
        ApiErrorParser.parseException(t)
    }
}
