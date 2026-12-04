package com.ridemitra.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ridemitra.app.data.local.SessionManager
import com.ridemitra.app.data.local.UserSession
import com.ridemitra.app.data.remote.ApiResult
import com.ridemitra.app.data.remote.NetworkModule
import com.ridemitra.app.data.remote.api.AuthApi
import com.ridemitra.app.data.remote.dto.DriverRegistrationRequest
import com.ridemitra.app.data.remote.dto.LoginRequest
import com.ridemitra.app.data.remote.dto.PassengerRegistrationRequest
import com.ridemitra.app.data.remote.dto.RefreshTokenRequest
import com.ridemitra.app.data.remote.safeApiCall
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AuthUiState(
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

class AuthViewModel(
    private val authApi: AuthApi = NetworkModule.authApi,
    private val sessionManager: SessionManager = NetworkModule.sessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    val sessionFlow: StateFlow<UserSession?> = sessionManager.sessionFlow

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun login(
        email: String,
        password: String,
        expectedRole: String,
        onSuccess: (UserSession) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true, errorMessage = null)
            when (val result = safeApiCall { authApi.login(LoginRequest(email.trim(), password)) }) {
                is ApiResult.Success -> {
                    val userRole = result.data.user.role
                    if (!userRole.equals(expectedRole, ignoreCase = true)) {
                        _uiState.value = AuthUiState(
                            isLoading = false,
                            errorMessage = "This account has role $userRole. Please sign in through the $userRole portal."
                        )
                        return@launch
                    }
                    sessionManager.saveAuthSession(result.data)
                    val session = sessionManager.currentSession()
                    _uiState.value = AuthUiState(isLoading = false)
                    if (session != null) {
                        onSuccess(session)
                    }
                }
                is ApiResult.Error -> {
                    _uiState.value = AuthUiState(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun registerPassenger(
        fullName: String,
        email: String,
        phoneNumber: String,
        password: String,
        onSuccess: (UserSession) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true, errorMessage = null)
            val req = PassengerRegistrationRequest(
                fullName = fullName.trim(),
                email = email.trim(),
                phoneNumber = phoneNumber.trim(),
                password = password
            )
            when (val result = safeApiCall { authApi.registerPassenger(req) }) {
                is ApiResult.Success -> {
                    sessionManager.saveAuthSession(result.data)
                    val session = sessionManager.currentSession()
                    _uiState.value = AuthUiState(isLoading = false)
                    if (session != null) onSuccess(session)
                }
                is ApiResult.Error -> {
                    _uiState.value = AuthUiState(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun registerDriver(
        fullName: String,
        email: String,
        phoneNumber: String,
        password: String,
        licenseNumber: String,
        licenseExpiryDate: String,
        onSuccess: (UserSession) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.value = AuthUiState(isLoading = true, errorMessage = null)
            val req = DriverRegistrationRequest(
                fullName = fullName.trim(),
                email = email.trim(),
                phoneNumber = phoneNumber.trim(),
                password = password,
                licenseNumber = licenseNumber.trim().uppercase(),
                licenseExpiryDate = licenseExpiryDate.trim()
            )
            when (val result = safeApiCall { authApi.registerDriver(req) }) {
                is ApiResult.Success -> {
                    sessionManager.saveAuthSession(result.data)
                    val session = sessionManager.currentSession()
                    _uiState.value = AuthUiState(isLoading = false)
                    if (session != null) onSuccess(session)
                }
                is ApiResult.Error -> {
                    _uiState.value = AuthUiState(isLoading = false, errorMessage = result.message)
                }
            }
        }
    }

    fun logout(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val refreshToken = sessionManager.currentRefreshToken()
            if (!refreshToken.isNullOrBlank()) {
                safeApiCall { authApi.logout(RefreshTokenRequest(refreshToken)) }
            }
            sessionManager.clearSession(notifyExpired = false)
            onComplete()
        }
    }
}
