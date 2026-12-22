package com.winer.mikrotikmanager

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Route { HOME, USERS, ACTIVE, INTERFACES }

enum class StatusFilter(val status: UserStatus?, val label: String) {
    ALL(null, "All"),
    ACTIVE(UserStatus.ACTIVE, "Active"),
    INACTIVE(UserStatus.INACTIVE, "Inactive"),
    DISABLED(UserStatus.DISABLED, "Disabled")
}

private sealed interface Sheet {
    data class Details(val id: String) : Sheet
    data class Secret(val row: Map<String, String>?) : Sheet
    data class Traffic(val interfaceName: String, val title: String) : Sheet
}

private sealed interface Confirm {
    data class DeleteUser(val id: String, val name: String, val sessionId: String?) : Confirm
    data class Kick(val sessionId: String, val name: String) : Confirm
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagerScreen(session: RouterSession, onDisconnect: () -> Unit) {
    val api = session.api
    val canWrite = session.canWrite
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var route by rememberSaveable { mutableStateOf(Route.HOME) }
    var filter by rememberSaveable { mutableStateOf(StatusFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var secrets by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var sessions by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var profiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var interfaces by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var info by remember { mutableStateOf<RouterInfo?>(null) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    val users = remember(secrets, sessions) { mergeUsers(secrets, sessions) }
    val total = users.size
    val activeCount = users.count { it.status == UserStatus.ACTIVE }
    val inactiveCount = users.count { it.status == UserStatus.INACTIVE }
    val disabledCount = users.count { it.status == UserStatus.DISABLED }
    val visibleUsers = users.filter { u ->
        (filter.status == null || u.status == filter.status) && u.matches(query.trim())
    }

    suspend fun refreshAll() {
        secrets = api.command(listOf("/ppp/secret/print"))
        sessions = api.command(listOf("/ppp/active/print"))
        profiles = api.command(listOf("/ppp/profile/print")).mapNotNull { it["name"] }.sorted()
        info = api.routerInfo()
        if (route == Route.INTERFACES) interfaces = api.command(listOf("/interface/print"))
    }

    // One polling loop for the whole app. Every 2.5 s it refreshes status, sessions and router info.
    LaunchedEffect(api) {
        while (true) {
            try {
                refreshAll()
                linkError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                linkError = e.message ?: "Connection lost"
            }
            delay(2_500L)
        }
    }

    fun navigate(target: Route, status: StatusFilter = StatusFilter.ALL) {
        route = target
        filter = status
        query = ""
    }

    BackHandler(enabled = route != Route.HOME) { navigate(Route.HOME) }

    // Runs a router change, refreshes the data, then shows the result.
    fun launchAction(block: suspend () -> String) {
        scope.launch {
            try {
                val message = block()
                runCatching { refreshAll() }
                snackbar.showSnackbar(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbar.showSnackbar(e.message ?: "Action failed")
            }
        }
    }

    fun toggleUser(user: PppUser, enabled: Boolean) = launchAction {
        api.setUserEnabled(user, enabled)
        if (enabled) "${user.name} enabled" else "${user.name} disabled, session removed"
    }

    fun kick(sessionId: String, name: String) = launchAction {
        api.removeActive(sessionId)
        "Session for $name removed"
    }

    fun deleteUser(id: String, name: String, sessionId: String?) = launchAction {
        api.removeSecret(id)
        sessionId?.takeIf { it.isNotBlank() }?.let { api.removeActive(it) }
        "$name deleted"
    }

    fun ping(user: PppUser) = launchAction {
        if (user.ip.isBlank()) "No IP address for ${user.name}" else api.pingSummary(user.ip)
    }

    fun saveSecret(id: String?, fields: Map<String, String>) = launchAction {
        api.saveSecret(id, fields)
        if (id == null) "PPPoE secret created" else "Secret saved"
    }

    fun toggleInterface(id: String, enabled: Boolean) = launchAction {
        api.setInterfaceDisabled(id, disabled = !enabled)
        if (enabled) "Interface enabled" else "Interface disabled"
    }

    val title = when (route) {
        Route.HOME -> info?.identity?.ifBlank { null } ?: session.profile.name
        Route.USERS -> "PPPoE users"
        Route.ACTIVE -> "Active sessions"
        Route.INTERFACES -> "Interfaces"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    if (route != Route.HOME) {
                        IconButton(onClick = { navigate(Route.HOME) }) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${session.profile.username}@${session.profile.host}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch { runCatching { refreshAll() }.onFailure { linkError = it.message } }
                    }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh") }
                    IconButton(onClick = onDisconnect) {
                        Icon(Icons.Filled.ExitToApp, contentDescription = "Disconnect")
                    }
                }
            )
        },
        floatingActionButton = {
            if (canWrite && route == Route.USERS) {
                ExtendedFloatingActionButton(
                    onClick = { sheet = Sheet.Secret(null) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("New PPPoE") },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            if (!canWrite) ReadOnlyBanner()
            linkError?.let { ErrorBanner(it) }

            when (route) {
                Route.HOME -> HomeScreen(
                    info = info,
                    total = total,
                    active = activeCount,
                    inactive = inactiveCount,
                    disabled = disabledCount,
                    onStat = { navigate(Route.USERS, it) },
                    onOpen = { r, f -> navigate(r, f) }
                )

                Route.USERS -> UsersScreen(
                    users = visibleUsers,
                    filter = filter,
                    onFilter = { filter = it },
                    query = query,
                    onQuery = { query = it },
                    canWrite = canWrite,
                    onOpen = { sheet = Sheet.Details(it.id) },
                    onToggle = { user, on -> toggleUser(user, on) }
                )

                Route.ACTIVE -> ActiveScreen(
                    sessions = sessions,
                    query = query,
                    onQuery = { query = it },
                    canWrite = canWrite,
                    onTraffic = { row ->
                        val name = row["name"].orEmpty()
                        sheet = Sheet.Traffic(pppoeInterfaceName(name), name)
                    },
                    onKick = { row ->
                        confirm = Confirm.Kick(row[".id"].orEmpty(), row["name"].orEmpty())
                    }
                )

                Route.INTERFACES -> InterfacesScreen(
                    interfaces = interfaces,
                    query = query,
                    onQuery = { query = it },
                    canWrite = canWrite,
                    onTraffic = { name -> sheet = Sheet.Traffic(name, name) },
                    onToggle = { id, on -> toggleInterface(id, on) }
                )
            }
        }
    }

    when (val current = sheet) {
        is Sheet.Details -> users.firstOrNull { it.id == current.id }?.let { user ->
            UserDetailsSheet(
                user = user,
                canWrite = canWrite,
                onDismiss = { sheet = null },
                onEdit = { sheet = Sheet.Secret(user.secret) },
                onDelete = {
                    sheet = null
                    confirm = Confirm.DeleteUser(user.id, user.name, user.session?.get(".id"))
                },
                onToggle = { on -> toggleUser(user, on) },
                onKick = {
                    confirm = Confirm.Kick(user.session?.get(".id").orEmpty(), user.name)
                },
                onPing = { ping(user) },
                onTraffic = { sheet = Sheet.Traffic(pppoeInterfaceName(user.name), user.name) }
            )
        }
        is Sheet.Secret -> SecretSheet(
            row = current.row,
            profiles = profiles,
            canWrite = canWrite,
            onDismiss = { sheet = null },
            onSave = { id, fields ->
                sheet = null
                saveSecret(id, fields)
            }
        )
        is Sheet.Traffic -> TrafficSheet(
            api = api,
            interfaceName = current.interfaceName,
            title = current.title,
            onDismiss = { sheet = null }
        )
        null -> Unit
    }

    when (val current = confirm) {
        is Confirm.DeleteUser -> ConfirmDialog(
            title = "Delete ${current.name}?",
            text = "Removes the PPP secret. If the customer is online, the session is dropped too.",
            confirmText = "Delete",
            onConfirm = {
                confirm = null
                deleteUser(current.id, current.name, current.sessionId)
            },
            onDismiss = { confirm = null }
        )
        is Confirm.Kick -> ConfirmDialog(
            title = "Disconnect ${current.name}?",
            text = "The PPP session is removed now. The customer can reconnect unless the secret is disabled.",
            confirmText = "Disconnect",
            onConfirm = {
                confirm = null
                kick(current.sessionId, current.name)
            },
            onDismiss = { confirm = null }
        )
        null -> Unit
    }
}
