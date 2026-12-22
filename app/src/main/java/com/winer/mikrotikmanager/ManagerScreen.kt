package com.winer.mikrotikmanager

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class Section(val title: String, val icon: ImageVector) {
    SECRETS("Secrets", Icons.Filled.People),
    ACTIVE("Active", Icons.Filled.Wifi),
    INTERFACES("Interfaces", Icons.Filled.SettingsEthernet)
}

private sealed interface Sheet {
    /** Existing secret when [row] is set; a new secret when null. */
    data class Secret(val row: Map<String, String>?) : Sheet
    data class Traffic(val name: String) : Sheet
}

private sealed interface Confirm {
    data class DeleteSecret(val id: String, val name: String) : Confirm
    data class Disconnect(val id: String, val name: String) : Confirm
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagerScreen(session: RouterSession, onDisconnect: () -> Unit) {
    val api = session.api
    val canWrite = session.canWrite
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var section by rememberSaveable { mutableStateOf(Section.SECRETS) }
    var query by rememberSaveable { mutableStateOf("") }
    var secrets by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var active by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var interfaces by remember { mutableStateOf<List<Map<String, String>>>(emptyList()) }
    var linkError by remember { mutableStateOf<String?>(null) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    var confirm by remember { mutableStateOf<Confirm?>(null) }

    suspend fun load(which: Section) {
        when (which) {
            Section.SECRETS -> secrets = api.command(listOf("/ppp/secret/print"))
            Section.ACTIVE -> active = api.command(listOf("/ppp/active/print"))
            Section.INTERFACES -> interfaces = api.command(listOf("/interface/print"))
        }
    }

    // Live refresh of the visible section: secrets every 10 s, active sessions and interfaces every 2 s.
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
            delay(if (section == Section.SECRETS) 10_000L else 2_000L)
        }
    }

    // Runs a router change, reports the result, then refreshes the list.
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
            if (canWrite && section == Section.SECRETS) {
                ExtendedFloatingActionButton(
                    onClick = { sheet = Sheet.Secret(null) },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("New secret") },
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

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search ${section.title.lowercase()}") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
            )

            val needle = query.trim()
            when (section) {
                Section.SECRETS -> ItemList(
                    rows = secrets.filter { it.matches(needle) },
                    empty = "No PPP secrets on this router"
                ) { row ->
                    SecretCard(
                        row = row,
                        canWrite = canWrite,
                        onOpen = { sheet = Sheet.Secret(row) },
                        onToggle = { on ->
                            val id = row[".id"].orEmpty()
                            perform(if (on) "Secret enabled" else "Secret disabled") {
                                api.setSecretDisabled(id, disabled = !on)
                            }
                        }
                    )
                }

                Section.ACTIVE -> ItemList(
                    rows = active.filter { it.matches(needle) },
                    empty = "No active PPP sessions"
                ) { row ->
                    ActiveCard(
                        row = row,
                        canWrite = canWrite,
                        onDisconnect = {
                            confirm = Confirm.Disconnect(row[".id"].orEmpty(), row["name"].orEmpty())
                        }
                    )
                }

                Section.INTERFACES -> ItemList(
                    rows = interfaces.filter { it.matches(needle) },
                    empty = "No interfaces found"
                ) { row ->
                    InterfaceCard(
                        row = row,
                        canWrite = canWrite,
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

    when (val current = sheet) {
        is Sheet.Secret -> SecretSheet(
            row = current.row,
            canWrite = canWrite,
            onDismiss = { sheet = null },
            onSave = { id, fields ->
                sheet = null
                perform(if (id == null) "Secret added" else "Secret saved") { api.saveSecret(id, fields) }
            },
            onDelete = { id, name ->
                sheet = null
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

// ---------- Lists and cards ----------

private fun Map<String, String>.matches(needle: String): Boolean =
    needle.isEmpty() || filterKeys { it != ".id" }.values.any { it.contains(needle, ignoreCase = true) }

@Composable
private fun ItemList(
    rows: List<Map<String, String>>,
    empty: String,
    item: @Composable (Map<String, String>) -> Unit
) {
    if (rows.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(empty, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            items(rows, key = { it[".id"] ?: it.toString() }) { row -> item(row) }
        }
    }
}

@Composable
private fun SecretCard(
    row: Map<String, String>,
    canWrite: Boolean,
    onOpen: () -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val name = row["name"].orEmpty()
    val enabled = row["disabled"] != "true"
    val details = listOf(row["service"], row["profile"]).filter { !it.isNullOrBlank() }.joinToString(" · ")
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(label = name)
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
                    details.ifBlank { "No service or profile" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val comment = row["comment"].orEmpty()
                if (comment.isNotBlank()) {
                    Text(
                        comment,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Switch(checked = enabled, onCheckedChange = onToggle, enabled = canWrite)
        }
    }
}

@Composable
private fun ActiveCard(
    row: Map<String, String>,
    canWrite: Boolean,
    onDisconnect: () -> Unit
) {
    val name = row["name"].orEmpty()
    val details = listOf(row["address"], row["uptime"], row["service"])
        .filter { !it.isNullOrBlank() }
        .joinToString(" · ")
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(icon = Icons.Filled.Wifi)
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
                    tint = if (canWrite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline
                )
            }
        }
    }
}

@Composable
private fun InterfaceCard(
    row: Map<String, String>,
    canWrite: Boolean,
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
    val statusColor = when {
        disabled -> MaterialTheme.colorScheme.onSurfaceVariant
        running -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.error
    }
    Card(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(icon = Icons.Filled.SettingsEthernet)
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
                Text(statusText, style = MaterialTheme.typography.labelMedium, color = statusColor)
            }
            Switch(checked = !disabled, onCheckedChange = onToggle, enabled = canWrite)
        }
    }
}

@Composable
private fun Avatar(label: String = "", icon: ImageVector? = null) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
        } else {
            Text(
                label.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

// ---------- Banners and dialogs ----------

@Composable
private fun ReadOnlyBanner() {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(MaterialTheme.shapes.medium)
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
            .clip(MaterialTheme.shapes.medium)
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
    canWrite: Boolean,
    onDismiss: () -> Unit,
    onSave: (String?, Map<String, String>) -> Unit,
    onDelete: (String, String) -> Unit
) {
    val isNew = row == null
    var name by remember { mutableStateOf(row?.get("name").orEmpty()) }
    var password by remember { mutableStateOf("") }
    var service by remember { mutableStateOf(row?.get("service").orEmpty().ifBlank { "any" }) }
    var profile by remember { mutableStateOf(row?.get("profile").orEmpty().ifBlank { "default" }) }
    var comment by remember { mutableStateOf(row?.get("comment").orEmpty()) }
    var enabled by remember { mutableStateOf(row?.get("disabled") != "true") }
    var error by remember { mutableStateOf<String?>(null) }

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
                    isNew -> "New PPP secret"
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
                label = { Text("Name") },
                singleLine = true,
                readOnly = !canWrite,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(if (isNew) "Password" else "New password (blank keeps current)") },
                singleLine = true,
                readOnly = !canWrite,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = service,
                onValueChange = { service = it },
                label = { Text("Service (pppoe, pptp, l2tp, any)") },
                singleLine = true,
                readOnly = !canWrite,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = profile,
                onValueChange = { profile = it },
                label = { Text("Profile") },
                singleLine = true,
                readOnly = !canWrite,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text("Comment") },
                singleLine = true,
                readOnly = !canWrite,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Enabled", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = { enabled = it }, enabled = canWrite)
            }

            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }

            if (canWrite) {
                Button(
                    onClick = {
                        if (name.isBlank()) {
                            error = "Name is required"
                        } else {
                            val fields = buildMap {
                                put("name", name.trim())
                                put("service", service.trim())
                                put("profile", profile.trim())
                                put("comment", comment.trim())
                                put("disabled", if (enabled) "no" else "yes")
                                if (password.isNotBlank()) put("password", password)
                            }
                            onSave(row?.get(".id"), fields)
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (isNew) "Create secret" else "Save changes") }

                if (!isNew) {
                    OutlinedButton(
                        onClick = {
                            row?.get(".id")?.let { onDelete(it, name.ifBlank { "this secret" }) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(8.dp))
                        Text("Delete secret", color = MaterialTheme.colorScheme.error)
                    }
                }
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
            TrafficRow("Download", rx, peak, Icons.Filled.ArrowDownward, MaterialTheme.colorScheme.tertiary)
            TrafficRow("Upload", tx, peak, Icons.Filled.ArrowUpward, MaterialTheme.colorScheme.primary)
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun TrafficRow(label: String, bps: Long, peak: Long, icon: ImageVector, color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = color)
            Spacer(Modifier.width(8.dp))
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
