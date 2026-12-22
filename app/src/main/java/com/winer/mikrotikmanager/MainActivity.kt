package com.winer.mikrotikmanager

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MikroTikTheme { App() } }
    }
}

@Composable
private fun App(vm: RouterViewModel = viewModel()) {
    val session by vm.session.collectAsState()
    val current = session
    if (current == null) {
        LoginScreen(vm)
    } else {
        ManagerScreen(current) { vm.disconnect() }
    }
}

/**
 * An open router session. [canWrite] is true when the logged-in RouterOS account's group
 * policy includes "write"; read-only accounts see everything but cannot change anything.
 */
data class RouterSession(
    val api: RouterOsApi,
    val profile: RouterProfile,
    val canWrite: Boolean
)

class RouterViewModel(application: Application) : AndroidViewModel(application) {
    private val store = RouterStore(application)

    private val _profiles = MutableStateFlow(store.load())
    val profiles: StateFlow<List<RouterProfile>> = _profiles.asStateFlow()

    private val _session = MutableStateFlow<RouterSession?>(null)
    val session: StateFlow<RouterSession?> = _session.asStateFlow()

    /**
     * Logs in and opens a session. On success the router is saved as a profile when
     * [remember] is set; the password is kept only when [keepPassword] is set too.
     */
    suspend fun connect(
        host: String,
        port: Int,
        username: String,
        password: String,
        useTls: Boolean,
        remember: Boolean,
        keepPassword: Boolean
    ): Result<Unit> {
        val address = host.trim()
        val existing = _profiles.value.find { it.matches(address, port, username) }
        val api = RouterOsApi(address, port, username, password, useTls, existing?.pinnedSha256)

        return runCatching {
            try {
                api.login()
            } catch (e: Exception) {
                api.close()
                throw e
            }
            // If the policy cannot be read, fail safe: treat the account as read-only.
            val policies = runCatching { api.policies() }.getOrDefault(emptySet())
            val profile = RouterProfile(
                id = existing?.id ?: UUID.randomUUID().toString(),
                name = existing?.name ?: address,
                host = address,
                port = port,
                username = username,
                useTls = useTls,
                password = password.takeIf { keepPassword },
                pinnedSha256 = api.serverSha256 ?: existing?.pinnedSha256
            )
            if (remember) saveProfile(profile)
            _session.value?.api?.close()
            _session.value = RouterSession(api, profile, canWrite = "write" in policies)
        }
    }

    fun deleteProfile(id: String) {
        val updated = _profiles.value.filterNot { it.id == id }
        _profiles.value = updated
        store.save(updated)
    }

    fun disconnect() {
        _session.value?.api?.close()
        _session.value = null
    }

    override fun onCleared() {
        super.onCleared()
        disconnect()
    }

    private fun saveProfile(profile: RouterProfile) {
        val list = _profiles.value.toMutableList()
        val index = list.indexOfFirst { it.matches(profile.host, profile.port, profile.username) }
        if (index >= 0) list[index] = profile else list.add(profile)
        _profiles.value = list
        store.save(list)
    }

    private fun RouterProfile.matches(host: String, port: Int, username: String) =
        this.host == host && this.port == port && this.username == username
}
