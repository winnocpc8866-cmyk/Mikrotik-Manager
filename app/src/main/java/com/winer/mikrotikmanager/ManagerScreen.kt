package com.winer.mikrotikmanager

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Section(val title: String, val icon: ImageVector) {
    USERS("Users", Icons.Filled.People),
    ACTIVE("Active", Icons.Filled.Wifi),
    INTERFACES("Interfaces", Icons.Filled.SettingsEthernet)
}

private enum class StatusFilter(val status: UserStatus?) {
    ALL(null),
    ACTIVE(UserStatus.ACTIVE),
    INACTIVE(UserStatus.INACTIVE),
    DISABLED(UserStatus.DISABLED)
}

private val SuccessGreen = Color(0xFF16A34A)
private val WarnAmber = Color(0xFFD97706)
private val DangerRed = Color(0xFFDC2626)
private val IndigoAccent = Color(0xFF4F46E5)
private val CyanAccent = Color(0xFF0891B2)
private val BlueAccent = Color(0xFF2563EB)
private val SlateAccent = Color(0xFF64748B)

private val PPP_SERVICES = listOf("pppoe", "pptp", "l2tp", "sstp", "ovpn", "any")

private fun UserStatus.tint(): Color = when (this) {
    UserStatus.ACTIVE -> SuccessGreen
    UserStatus.INACTIVE -> WarnAmber
    UserStatus.DISABLED -> DangerRed
}

private sealed interface Sheet {
    /** Existing secret when [row] is set; a new PPPoE secret when null. */
    data class Secret(val row: Map<String, String>?) : Sheet
    data class Traffic(val name: String) : Sheet
}

private sealed interface Confirm {
    data class DeleteSecret(val id: String, val name: String) : Confirm
    data class Disconnect(val id: String, val name: String) : Confirm
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ManagerScreen(session: RouterSession, onDisconnect: () -> Unit) {
    val api = session.api
    val canWrite = session.canWrite
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var section by rememberSaveable { mutableStateOf(Section.USERS) }
    var filter by rememberSaveable { mutableStateOf(StatusFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var secrets by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var sessions by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var profiles by remember { mutableStateOf<List<String>>(emptyList()) }
    var interfaces by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }
    var detailsId by remember { mutableStateOf<String?>(null) }

    val users = remember(secrets, sessions) { mergeUsers(secrets, sessions) }

    suspend fun load(which: Section) {
        when (which) {
            Section.USERS -> {
                secrets = api.command(listOf("/ppp/secret/print"))
                sessions = api.command(listOf("/ppp/active/print"))
                profiles = api.command(listOf("/ppp/profile/print")).mapNotNull { it["name"] }.sorted()
            }
            Section.ACTIVE -> sessions = api.command(listOf("/ppp/active/print"))
            Section.INTERFACES -> interfaces = api.command(listOf("/interface/print"))
        }
    }

    // Live refresh of the visible section. Live tables every 2 s, users every 3 s.
    LaunchedEffect(section) {
        while (true) {
            try {
                load(section)
                linkError = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                linkError = e.message ?: "Connection lost"
            }
            delay(if (section == Section.USERS) 3_000L else 2_000L)
        }
    }

    // Runs a router change, reports the result, then refreshes the visible list.
    fun perform(success: String, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
                snackbar.showSnackbar(success)
                load(section)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbar.showSnackbar(e.message ?: "Action failed")
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Column {
                        Text(
                            session.profile.name,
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
                        scope.launch { runCatching { load(section) }.onFailure { linkError = it.message } }
                    }) { Icon(Icons.Filled.Refresh, contentDescription = "Refresh") }
                    IconButton(onClick = onDisconnect) { Icon(Icons.Filled.ExitToApp, contentDescription = "Disconnect") }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                Section.entries.forEach { s ->
                    NavigationBarItem(
                        selected = section == s,
                        onClick = { section = s },
                        icon = { Icon(s.icon, contentDescription = s.title) },
                        label = { Text(s.title) }
                    )
                }
            }
        },
        floatingActionButton = {
            if (canWrite && section == Section.USERS) {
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

            val needle = query.trim()
            when (section) {
                Section.USERS -> {
                    StatRow(
                        users = users,
                        selected = filter,
                        onSelect = { filter = it }
                    )
                    SearchField(
                        query = query,
                        placeholder = "Search by name, IP, MAC, profile, comment",
                        onChange = { query = it }
                    )
                    val visible = users.filter { u ->
                        (filter.status == null || u.status == filter.status) && u.matches(needle)
                    }
                    ItemList(
                        rows = visible,
                        key = { it.id },
                        empty = "No users match this filter",
                        icon = Icons.Filled.People
                    ) { user, modifier ->
                        UserCard(
                            user = user,
                            canWrite = canWrite,
                            modifier = modifier,
                            onOpen = { detailsId = user.id },
                            onToggle = { on ->
                                perform(if (on) "${user.name} enabled" else "${user.name} disabled") {
                                    api.setSecretDisabled(user.id, disabled = !on)
                                }
                            }
                        )
                    }
                }

                Section.ACTIVE -> {
                    SearchField(
                        query = query,
                        placeholder = "Search sessions by name, IP, MAC",
                        onChange = { query = it }
                    )
                    ItemList(
                        rows = sessions.filter { it.matchesRow(needle) },
                        key = { it[".id"] ?: it.toString() },
                        empty = "No active PPP sessions",
                        icon = Icons.Filled.Wifi
                    ) { row, modifier ->
                        ActiveCard(
                            row = row,
                            canWrite = canWrite,
                            modifier = modifier,
                            onDisconnect = {
                                confirm = Confirm.Disconnect(row[".id"].orEmpty(), row["name"].orEmpty())
                            }
                        )
                    }
                }

                Section.INTERFACES -> {
                    SearchField(
                        query = query,
                        placeholder = "Search interfaces",
                        onChange = { query = it }
                    )
                    ItemList(
                        rows = interfaces.filter { it.matchesRow(needle) },
                        key = { it[".id"] ?: it.toString() },
                        empty = "No interfaces found",
                        icon = Icons.Filled.SettingsEthernet
                    ) { row, modifier ->
                        InterfaceCard(
                            row = row,
                            canWrite = canWrite,
                            modifier = modifier,
                            onOpen = { sheet = Sheet.Traffic(row["name"].orEmpty()) },
                            onToggle = { on ->
                                val id = row[".id"].orEmpty()
                                perform(if (on) "Interface enabled" else "Interface disabled") {
                                    api.setInterfaceDisabled(id, disabled = !on)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    detailsId?.let { id ->
        users.firstOrNull { it.id == id }?.let { user ->
            UserDetailsDialog(
                user = user,
                canWrite = canWrite,
                onEdit = {
                    detailsId = null
                    sheet = Sheet.Secret(user.secret)
                },
                onClose = { detailsId = null }
            )
        }
    }

    when (val current = sheet) {
        is Sheet.Secret -> SecretSheet(
            row = current.row,
            profiles = profiles,
            canWrite = canWrite,
            onDismiss = { sheet = null },
            onSave = { id, fields ->
                sheet = null
                perform(if (id == null) "PPPoE secret created" else "Secret saved") {
                    api.saveSecret(id, fields)
                }
            },
            onDelete = { id, name ->
                sheet = null
                detailsId = null
                confirm = Confirm.DeleteSecret(id, name)
            }
        )
        is Sheet.Traffic -> TrafficSheet(api = api, name = current.name, onDismiss = { sheet = null })
        null -> Unit
    }

    when (val current = confirm) {
        is Confirm.DeleteSecret -> ConfirmDialog(
            title = "Delete ${current.name}?",
            text = "This removes the PPP secret from the router.",
            confirmText = "Delete",
            onConfirm = {
                confirm = null
                perform("Secret deleted") { api.removeSecret(current.id) }
            },
            onDismiss = { confirm = null }
        )
        is Confirm.Disconnect -> ConfirmDialog(
            title = "Disconnect ${current.name}?",
            text = "The client's PPP session will be dropped immediately.",
            confirmText = "Disconnect",
            onConfirm = {
                confirm = null
                perform("Session disconnected") { api.removeActive(current.id) }
            },
            onDismiss = { confirm = null }
        )
        null -> Unit
    }
}

// ---------- Dashboard ----------

@Composable
private fun StatRow(
    users: List<PppUser>,
    selected: StatusFilter,
    onSelect: (StatusFilter) -> Unit
) {
    val active = users.count { it.status == UserStatus.ACTIVE }
    val inactive = users.count { it.status == UserStatus.INACTIVE }
    val disabled = users.count { it.status == UserStatus.DISABLED }

    fun pick(f: StatusFilter) = onSelect(if (selected == f) StatusFilter.ALL else f)

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        item {
            StatCard(
                label = "Active",
                count = active,
                icon = Icons.Filled.Wifi,
                tint = UserStatus.ACTIVE.tint(),
                selected = selected == StatusFilter.ACTIVE,
                onClick = { pick(StatusFilter.ACTIVE) }
            )
        }
        item {
            StatCard(
                label = "Inactive",
                count = inactive,
                icon = Icons.Filled.History,
                tint = UserStatus.INACTIVE.tint(),
                selected = selected == StatusFilter.INACTIVE,
                onClick = { pick(StatusFilter.INACTIVE) }
            )
        }
        item {
            StatCard(
                label = "Disabled",
                count = disabled,
                icon = Icons.Filled.Block,
                tint = UserStatus.DISABLED.tint(),
                selected = selected == StatusFilter.DISABLED,
                onClick = { pick(StatusFilter.DISABLED) }
            )
        }
        item {
            StatCard(
                label = "Total",
                count = users.size,
                icon = Icons.Filled.People,
                tint = IndigoAccent,
                selected = selected == StatusFilter.ALL,
                onClick = { onSelect(StatusFilter.ALL) }
            )
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    count: Int,
    icon: ImageVector,
    tint: Color,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.width(150.dp),
        shape = RoundedCornerShape(20.dp),
        border = if (selected) BorderStroke(1.5.dp, tint) else null,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            IconTile(icon = icon, tint = tint, size = 42.dp)
            Spacer(Modifier.size(12.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                count.toString(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SearchField(query: String, placeholder: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    )
}

// ---------- Lists and cards ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> ItemList(
    rows: List<T>,
    key: (T) -> Any,
    empty: String,
    icon: ImageVector,
    content: @Composable (T, Modifier) -> Unit
) {
    if (rows.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconTile(icon = icon, tint = SlateAccent, size = 56.dp)
                Spacer(Modifier.size(12.dp))
                Text(empty, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 110.dp, top = 4.dp)
        ) {
            items(rows, key = key) { row ->
                content(row, Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun UserCard(
    user: PppUser,
    canWrite: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    Card(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            InitialAvatar(label = user.name, tint = user.status.tint())
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    user.name.ifBlank { "(no name)" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOf(user.ip, user.profile).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "No address" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.size(6.dp))
                StatusChip(user.status)
            }
            Switch(
                checked = user.status != UserStatus.DISABLED,
                onCheckedChange = onToggle,
                enabled = canWrite
            )
        }
    }
}

@Composable
private fun ActiveCard(
    row: Map<String, String>,
    canWrite: Boolean,
    modifier: Modifier,
    onDisconnect: () -> Unit
) {
    val name = row["name"].orEmpty()
    val details = listOf(row["address"], row["uptime"], row["service"])
        .filter { !it.isNullOrBlank() }
        .joinToString(" · ")
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = Icons.Filled.Wifi, tint = SuccessGreen)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name.ifBlank { "(no name)" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    details.ifBlank { "Session" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDisconnect, enabled = canWrite) {
                Icon(
                    Icons.Filled.PowerSettingsNew,
                    contentDescription = "Disconnect",
                    tint = if (canWrite) DangerRed else MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun InterfaceCard(
    row: Map<String, String>,
    canWrite: Boolean,
    modifier: Modifier,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val name = row["name"].orEmpty()
    val disabled = row["disabled"] == "true"
    val running = row["running"] == "true"
    val statusText = when {
        disabled -> "Disabled"
        running -> "Running"
        else -> "Link down"
    }
    val tint = when {
        disabled -> SlateAccent
        running -> SuccessGreen
        else -> DangerRed
    }
    Card(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = Icons.Filled.SettingsEthernet, tint = tint)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    name.ifBlank { "(unnamed)" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOf(row["type"], row["mac-address"]).filter { !it.isNullOrBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.size(6.dp))
                Text(statusText, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = FontWeight.SemiBold)
            }
            Switch(checked = !disabled, onCheckedChange = onToggle, enabled = canWrite)
        }
    }
}

@Composable
private fun StatusChip(status: UserStatus, onDark: Boolean = false) {
    val tint = if (onDark) Color.White else status.tint()
    val background = if (onDark) Color.White.copy(alpha = 0.18f) else status.tint().copy(alpha = 0.14f)
    Row(
        Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.width(6.dp))
        Text(status.label, style = MaterialTheme.typography.labelMedium, color = tint, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun InitialAvatar(label: String, tint: Color) {
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label.firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = tint
        )
    }
}

@Composable
private fun IconTile(icon: ImageVector, tint: Color, size: Dp = 46.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

// ---------- User details dialog ----------

@Composable
private fun UserDetailsDialog(
    user: PppUser,
    canWrite: Boolean,
    onEdit: () -> Unit,
    onClose: () -> Unit
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(0.92f)
        ) {
            Column {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Color(0xFF1E1B4B), IndigoAccent)))
                        .padding(vertical = 26.dp),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Filled.Person,
                                contentDescription = null,
                                tint = IndigoAccent,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Spacer(Modifier.size(10.dp))
                        Text(
                            user.name.ifBlank { "(no name)" },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.size(6.dp))
                        StatusChip(user.status, onDark = true)
                    }
                }

                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        SectionPill("USER DETAILS & NETWORK INFO")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoTile(Modifier.weight(1f), "NAME", user.name, Icons.Filled.Person, BlueAccent)
                        InfoTile(Modifier.weight(1f), "COMMENT", user.comment, Icons.Filled.Home, CyanAccent)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoTile(Modifier.weight(1f), "IP ADDRESS", user.ip, Icons.Filled.Lan, SuccessGreen)
                        InfoTile(Modifier.weight(1f), "PROFILE", user.profile, Icons.Filled.Badge, IndigoAccent)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoTile(Modifier.weight(1f), "MAC ADDRESS", user.mac, Icons.Filled.Memory, SlateAccent)
                        InfoTile(Modifier.weight(1f), "SERVICE", user.service, Icons.Filled.Shield, WarnAmber)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        InfoTile(Modifier.weight(1f), "UPTIME", user.uptime, Icons.Filled.Timer, CyanAccent)
                        InfoTile(Modifier.weight(1f), "STATUS", user.status.label, Icons.Filled.Wifi, user.status.tint())
                    }

                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        IconTile(icon = Icons.Filled.DataUsage, tint = CyanAccent, size = 40.dp)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "TOTAL USE (DATA)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            formatBytes(user.totalBytes),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onClose, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Close")
                        }
                        if (canWrite) {
                            Button(onClick = onEdit, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Edit, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Edit")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoTile(modifier: Modifier, label: String, value: String, icon: ImageVector, tint: Color) {
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon = icon, tint = tint, size = 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                value.ifBlank { "—" },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SectionPill(text: String) {
    Row(
        Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Badge,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

// ---------- Banners and dialogs ----------

@Composable
private fun ReadOnlyBanner() {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Text(
            "Read-only account. You can view everything, but changes are disabled.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(12.dp)
    ) {
        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ---------- Sheets ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SecretSheet(
    row: Map<String, String>?,
    profiles: List<String>,
    canWrite: Boolean,
    onDismiss: () -> Unit,
    onSave: (String?, Map<String, String>) -> Unit,
    onDelete: (String, String) -> Unit
) {
    val isNew = row == null
    var name by remember { mutableStateOf(row?.get("name").orEmpty()) }
    var password by remember { mutableStateOf("") }
    var service by remember { mutableStateOf(row?.get("service").orEmpty().ifBlank { "pppoe" }) }
    var profile by remember { mutableStateOf(row?.get("profile").orEmpty().ifBlank { "default" }) }
    var comment by remember { mutableStateOf(row?.get("comment").orEmpty()) }
    var enabled by remember { mutableStateOf(row?.get("disabled") != "true") }
    var error by remember { mutableStateOf<String?>(null) }

    // Current value is always offered, even if the profile list has not loaded yet.
    val profileOptions = (profiles + profile).distinct().ifEmpty { listOf("default") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                when {
                    isNew -> "New PPPoE secret"
                    canWrite -> "Edit secret"
                    else -> "Secret details"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (!canWrite) ReadOnlyBanner()

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Username") },
                singleLine = true,
                readOnly = !canWrite,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(if (isNew) "Password" else "New password (blank keeps current)") },
                singleLine = true,
                readOnly = !canWrite,
                visualTransformation = PasswordVisualTransformation(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            DropdownField(
                label = "Service",
                value = service,
                options = PPP_SERVICES,
                enabled = canWrite,
                onSelect = { service = it }
            )
            DropdownField(
                label = "Profile",
                value = profile,
                options = profileOptions,
                enabled = canWrite,
                onSelect = { profile = it }
            )
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text("Room / comment") },
                singleLine = true,
                readOnly = !canWrite,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Enabled", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = canWrite)
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            if (canWrite) {
                Button(
                    onClick = {
                        if (name.isBlank()) {
                            error = "Username is required"
                        } else {
                            val fields = buildMap {
                                put("name", name.trim())
                                put("service", service)
                                put("profile", profile)
                                put("comment", comment.trim())
                                put("disabled", if (enabled) "no" else "yes")
                                if (password.isNotBlank()) put("password", password)
                            }
                            onSave(row?.get(".id"), fields)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isNew) "Create PPPoE secret" else "Save changes") }

                if (!isNew) {
                    OutlinedButton(
                        onClick = { row?.get(".id")?.let { onDelete(it, name.ifBlank { "this secret" }) } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = DangerRed)
                        Spacer(Modifier.width(8.dp))
                        Text("Delete secret", color = DangerRed)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropdownField(
    label: String,
    value: String,
    options: List<String>,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { if (enabled) expanded = it }
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled)
                .fillMaxWidth()
        )
        androidx.compose.material3.ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrafficSheet(api: RouterOsApi, name: String, onDismiss: () -> Unit) {
    var rx by remember { mutableLongStateOf(0L) }
    var tx by remember { mutableLongStateOf(0L) }
    var peak by remember { mutableLongStateOf(1L) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(name) {
        while (true) {
            try {
                val (down, up) = api.trafficOnce(name)
                rx = down
                tx = up
                peak = maxOf(peak, down, up, 1L)
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Could not read traffic"
            }
            delay(1_000L)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column {
                Text(name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Live traffic · updates every second",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TrafficRow("Download", rx, peak, Icons.Filled.ArrowDownward, SuccessGreen)
            TrafficRow("Upload", tx, peak, Icons.Filled.ArrowUpward, IndigoAccent)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun TrafficRow(label: String, bps: Long, peak: Long, icon: ImageVector, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = icon, tint = color, size = 36.dp)
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(formatRate(bps), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { (bps.toFloat() / peak.toFloat()).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = color,
            trackColor = MaterialTheme.colorScheme.surfaceVariant
        )
    }
}

private fun formatRate(bps: Long): String = when {
    bps >= 1_000_000_000L -> "%.2f Gbps".format(bps / 1e9)
    bps >= 1_000_000L -> "%.2f Mbps".format(bps / 1e6)
    bps >= 1_000L -> "%.1f Kbps".format(bps / 1e3)
    else -> "$bps bps"
}
