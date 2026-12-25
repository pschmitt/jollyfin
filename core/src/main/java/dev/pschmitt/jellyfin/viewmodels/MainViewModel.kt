package dev.pschmitt.jellyfin.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.pschmitt.jellyfin.api.pvr.PvrService
import dev.pschmitt.jellyfin.database.ServerDatabaseDao
import dev.pschmitt.jellyfin.models.Server
import dev.pschmitt.jellyfin.models.User
import dev.pschmitt.jellyfin.pvr.PvrConfigResolver
import dev.pschmitt.jellyfin.settings.domain.AppPreferences
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel
@Inject
constructor(
    private val appPreferences: AppPreferences,
    private val database: ServerDatabaseDao,
    private val pvrConfigResolver: PvrConfigResolver,
) : ViewModel() {
    private val _state = MutableStateFlow(MainState())
    val state = _state.asStateFlow()

    private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
    val uiState = _uiState.asStateFlow()

    sealed class UiState {
        data class Normal(val server: Server?, val user: User?) : UiState()

        data object Loading : UiState()
    }

    init {
        check()
    }

    private fun check() {
        viewModelScope.launch {
            _state.emit(MainState(isLoading = true))
            val mainState =
                MainState(
                    isLoading = false,
                    isDynamicColors = checkIsDynamicColors(),
                    hasServers = checkHasServers(),
                    hasCurrentServer = checkHasCurrentServer(),
                    hasCurrentUser = checkHasCurrentUser(),
                    isOfflineMode = checkIsOfflineMode(),
                    lostCredentials = checkLostCredentials(),
                )
            _state.emit(mainState)
        }
    }

    fun onLostCredentialsSeen() {
        appPreferences.setValue(appPreferences.credentialsLost, false)
        _state.update { it.copy(lostCredentials = null) }
    }

    private fun checkLostCredentials(): LostCredentials? {
        if (!appPreferences.getValue(appPreferences.credentialsLost)) return null
        val services =
            PvrService.entries.filter { service ->
                database.getAllProfiles().any { profile ->
                    val config = pvrConfigResolver.resolveConfigForProfile(profile.id, service)
                    config != null &&
                        config.enabled &&
                        !config.baseUrl.isNullOrBlank() &&
                        config.apiKey.isNullOrBlank()
                }
            }
        val cliToken = appPreferences.getValue(appPreferences.localControlEnabled)
        if (services.isEmpty() && !cliToken) {
            appPreferences.setValue(appPreferences.credentialsLost, false)
            return null
        }
        return LostCredentials(services, cliToken)
    }

    fun loadServerAndUser() {
        viewModelScope.launch {
            val serverId = appPreferences.getValue(appPreferences.currentServer)
            serverId?.let { id ->
                database.getServerWithAddressAndUser(id)?.let { data ->
                    _uiState.emit(UiState.Normal(data.server, data.user))
                }
            }
        }
    }

    private fun checkHasServers(): Boolean {
        val nServers = database.getServersCount()
        return nServers > 0
    }

    private fun checkHasCurrentServer(): Boolean {
        return appPreferences.getValue(appPreferences.currentServer)?.let {
            database.get(it) != null
        } == true
    }

    private fun checkHasCurrentUser(): Boolean {
        return appPreferences.getValue(appPreferences.currentServer)?.let {
            database.getServerCurrentUser(it) != null
        } == true
    }

    private fun checkIsDynamicColors(): Boolean {
        return appPreferences.getValue(appPreferences.dynamicColors)
    }

    private fun checkIsOfflineMode(): Boolean {
        return appPreferences.getValue(appPreferences.offlineMode)
    }
}

data class MainState(
    val isLoading: Boolean = true,
    val isDynamicColors: Boolean = false,
    val hasServers: Boolean = false,
    val hasCurrentServer: Boolean = false,
    val hasCurrentUser: Boolean = false,
    val isOfflineMode: Boolean = false,
    val lostCredentials: LostCredentials? = null,
)

/** What the user has to set up again after saved credentials could not be read. */
data class LostCredentials(val services: List<PvrService>, val cliToken: Boolean)
