package com.ridemitra.app.data.remote.dto

data class ApiErrorResponse(
    val timestamp: String? = null,
    val status: Int = 0,
    val error: String? = null,
    val message: String? = null,
    val path: String? = null,
    val fieldErrors: Map<String, String>? = null
)

data class PagedResponse<T>(
    val content: List<T> = emptyList(),
    val page: Int = 0,
    val size: Int = 20,
    val totalElements: Long = 0L,
    val totalPages: Int = 0,
    val first: Boolean = true,
    val last: Boolean = true
)

data class HealthResponse(
    val status: String,
    val application: String
)

data class MessageResponse(
    val message: String
)
