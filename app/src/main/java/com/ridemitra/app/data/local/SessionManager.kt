package com.ridemitra.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ridemitra.app.data.remote.dto.AuthResponse
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "ridemitra_session")

data class UserSession(
    val accessToken: String,
    val refreshToken: String,
    val userId: Long,
    val fullName: String,
    val email: String,
    val phoneNumber: String,
    val role: String,
    val status: String,
    val expiresAtMs: Long
) {
    val isPassenger: Boolean get() = role.equals("PASSENGER", ignoreCase = true)
    val isDriver: Boolean get() = role.equals("DRIVER", ignoreCase = true)
    val isAdmin: Boolean get() = role.equals("ADMIN", ignoreCase = true)
}

class SessionManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _sessionFlow = MutableStateFlow<UserSession?>(null)
    val sessionFlow: StateFlow<UserSession?> = _sessionFlow.asStateFlow()

    private val _sessionExpiredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val sessionExpiredEvents: SharedFlow<Unit> = _sessionExpiredEvents.asSharedFlow()

    @Volatile
    private var cachedSession: UserSession? = null

    init {
        scope.launch {
            val prefs = context.sessionDataStore.data.first()
            val loaded = readSessionFromPrefs(prefs)
            cachedSession = loaded
            _sessionFlow.value = loaded
        }
    }

    fun currentAccessToken(): String? = cachedSession?.accessToken

    fun currentRefreshToken(): String? = cachedSession?.refreshToken

    fun currentSession(): UserSession? = cachedSession

    suspend fun awaitInitialSession(): UserSession? {
        val prefs = context.sessionDataStore.data.first()
        val loaded = readSessionFromPrefs(prefs)
        cachedSession = loaded
        _sessionFlow.value = loaded
        return loaded
    }

    suspend fun saveAuthSession(authResponse: AuthResponse) {
        val expiresAt = System.currentTimeMillis() + authResponse.expiresInMs
        val session = UserSession(
            accessToken = authResponse.accessToken,
            refreshToken = authResponse.refreshToken,
            userId = authResponse.user.id,
            fullName = authResponse.user.fullName,
            email = authResponse.user.email,
            phoneNumber = authResponse.user.phoneNumber,
            role = authResponse.user.role,
            status = authResponse.user.status,
            expiresAtMs = expiresAt
        )
        cachedSession = session
        _sessionFlow.value = session
        context.sessionDataStore.edit { prefs ->
            prefs[KEY_ACCESS_TOKEN] = session.accessToken
            prefs[KEY_REFRESH_TOKEN] = session.refreshToken
            prefs[KEY_USER_ID] = session.userId
            prefs[KEY_FULL_NAME] = session.fullName
            prefs[KEY_EMAIL] = session.email
            prefs[KEY_PHONE] = session.phoneNumber
            prefs[KEY_ROLE] = session.role
            prefs[KEY_STATUS] = session.status
            prefs[KEY_EXPIRES_AT] = session.expiresAtMs
        }
    }

    suspend fun clearSession(notifyExpired: Boolean = false) {
        cachedSession = null
        _sessionFlow.value = null
        context.sessionDataStore.edit { it.clear() }
        if (notifyExpired) {
            _sessionExpiredEvents.tryEmit(Unit)
        }
    }

    private fun readSessionFromPrefs(prefs: Preferences): UserSession? {
        val access = prefs[KEY_ACCESS_TOKEN] ?: return null
        val refresh = prefs[KEY_REFRESH_TOKEN] ?: return null
        val role = prefs[KEY_ROLE] ?: return null
        if (access.isBlank() || refresh.isBlank()) return null
        return UserSession(
            accessToken = access,
            refreshToken = refresh,
            userId = prefs[KEY_USER_ID] ?: 0L,
            fullName = prefs[KEY_FULL_NAME].orEmpty(),
            email = prefs[KEY_EMAIL].orEmpty(),
            phoneNumber = prefs[KEY_PHONE].orEmpty(),
            role = role,
            status = prefs[KEY_STATUS].orEmpty(),
            expiresAtMs = prefs[KEY_EXPIRES_AT] ?: 0L
        )
    }

    companion object {
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        private val KEY_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
        private val KEY_USER_ID = longPreferencesKey("user_id")
        private val KEY_FULL_NAME = stringPreferencesKey("full_name")
        private val KEY_EMAIL = stringPreferencesKey("email")
        private val KEY_PHONE = stringPreferencesKey("phone_number")
        private val KEY_ROLE = stringPreferencesKey("role")
        private val KEY_STATUS = stringPreferencesKey("status")
        private val KEY_EXPIRES_AT = longPreferencesKey("expires_at_ms")
    }
}
