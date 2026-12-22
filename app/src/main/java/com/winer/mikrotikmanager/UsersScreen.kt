package com.winer.mikrotikmanager

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val PPP_SERVICES = listOf("pppoe", "pptp", "l2tp", "sstp", "ovpn", "any")

@Composable
fun UsersScreen(
    users: List<PppUser>,
    filter: StatusFilter,
    onFilter: (StatusFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    canWrite: Boolean,
    onOpen: (PppUser) -> Unit,
    onToggle: (PppUser, Boolean) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 4.dp)
    ) {
        items(StatusFilter.entries) { option ->
            FilterChip(
                selected = filter == option,
                onClick = { onFilter(option) },
                label = { Text(option.label) }
            )
        }
    }
    SearchField(
        query = query,
        placeholder = "Search name, IP, MAC, profile, comment",
        onChange = onQuery
    )
    ItemList(
        rows = users,
        key = { it.id },
        empty = "No users match this filter",
        icon = Icons.Filled.People
    ) { user, modifier ->
        UserCard(
            user = user,
            canWrite = canWrite,
            modifier = modifier,
            onOpen = { onOpen(user) },
            onToggle = { on -> onToggle(user, on) }
        )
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

// ---------- Details sheet (like the reference card) ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserDetailsSheet(
    user: PppUser,
    canWrite: Boolean,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onKick: () -> Unit,
    onPing: () -> Unit,
    onTraffic: () -> Unit
) {
    var revealPassword by remember { mutableStateOf(false) }
    var showComment by remember { mutableStateOf(false) }
    val online = user.session != null
    val disabled = user.status == UserStatus.DISABLED
    val statusLabel = when {
        disabled -> "disabled"
        online -> "online"
        else -> "offline"
    }
    val password = user.secret["password"].orEmpty()

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 24.dp)
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFF1E1B4B), IndigoAccent)))
                    .padding(vertical = 22.dp),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(2.dp, Color.White, RoundedCornerShape(20.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            user.name.take(2).uppercase().ifBlank { "?" },
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.size(10.dp))
                    Text(
                        user.name.ifBlank { "(no name)" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.size(6.dp))
                    StatusChip(user.status, onDark = true, labelOverride = statusLabel)
                }
            }

            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    SectionPill("USER DETAILS & NETWORK INFO")
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoTile(Modifier.weight(1f), "USERNAME", user.name, Icons.Filled.Person, BlueAccent, monospace = true)
                    PasswordTile(
                        modifier = Modifier.weight(1f),
                        value = password,
                        reveal = revealPassword,
                        onToggle = { revealPassword = !revealPassword }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoTile(Modifier.weight(1f), "PROFILE", user.profile, Icons.Filled.Shield, IndigoAccent)
                    InfoTile(Modifier.weight(1f), "IP ADDRESS", user.ip, Icons.Filled.Lan, SuccessGreen, monospace = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoTile(Modifier.weight(1f), "CALLER-ID", user.mac, Icons.Filled.Memory, SlateAccent, monospace = true)
                    InfoTile(Modifier.weight(1f), "SESSION UPTIME", user.uptime, Icons.Filled.Timer, CyanAccent, monospace = true)
                }

                // Session data: what this customer has moved since the current session began.
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoTile(Modifier.weight(1f), "DOWNLOAD", formatBytes(user.bytesOut), Icons.Filled.ArrowDownward, SuccessGreen)
                    InfoTile(Modifier.weight(1f), "UPLOAD", formatBytes(user.bytesIn), Icons.Filled.ArrowUpward, IndigoAccent)
                }

                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { showComment = !showComment }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (showComment) "Hide comment" else "Show comment",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        if (showComment) Icons.Filled.ExpandMore else Icons.Filled.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                if (showComment) {
                    InfoTile(Modifier.fillMaxWidth(), "COMMENT / ROOM", user.comment, Icons.Filled.Home, CyanAccent)
                }

                // Actions
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionTile(
                        icon = Icons.Filled.Timeline,
                        label = "Ping",
                        tint = BlueAccent,
                        enabled = user.ip.isNotBlank(),
                        modifier = Modifier.weight(1f),
                        onClick = onPing
                    )
                    ActionTile(
                        icon = Icons.Filled.BarChart,
                        label = "Traffic",
                        tint = CyanAccent,
                        enabled = true,
                        modifier = Modifier.weight(1f),
                        onClick = onTraffic
                    )
                    ActionTile(
                        icon = Icons.Filled.ExitToApp,
                        label = "Kick",
                        tint = WarnAmber,
                        enabled = canWrite && online,
                        modifier = Modifier.weight(1f),
                        onClick = onKick
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (disabled) {
                        ActionTile(
                            icon = Icons.Filled.CheckCircle,
                            label = "Enable",
                            tint = SuccessGreen,
                            enabled = canWrite,
                            modifier = Modifier.weight(1f),
                            onClick = { onToggle(true) }
                        )
                    } else {
                        ActionTile(
                            icon = Icons.Filled.Block,
                            label = "Disable",
                            tint = DangerRed,
                            enabled = canWrite,
                            modifier = Modifier.weight(1f),
                            onClick = { onToggle(false) }
                        )
                    }
                    ActionTile(
                        icon = Icons.Filled.Edit,
                        label = "Edit",
                        tint = IndigoAccent,
                        enabled = canWrite,
                        modifier = Modifier.weight(1f),
                        onClick = onEdit
                    )
                    ActionTile(
                        icon = Icons.Filled.Delete,
                        label = "Delete",
                        tint = DangerRed,
                        enabled = canWrite,
                        modifier = Modifier.weight(1f),
                        onClick = onDelete
                    )
                }
                if (!canWrite) {
                    Text(
                        "Read-only account: changes are disabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PasswordTile(
    modifier: Modifier,
    value: String,
    reveal: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconTile(icon = Icons.Filled.VpnKey, tint = WarnAmber, size = 36.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "PASSWORD",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                when {
                    value.isBlank() -> "hidden by router"
                    reveal -> value
                    else -> "•".repeat(value.length.coerceIn(4, 12))
                },
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (value.isNotBlank()) {
            IconButton(onClick = onToggle) {
                Icon(
                    if (reveal) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (reveal) "Hide password" else "Show password",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val color = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = color)
        Spacer(Modifier.size(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = color, maxLines = 1)
    }
}

// ---------- New / edit PPPoE secret ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecretSheet(
    row: Map<String, String>?,
    profiles: List<String>,
    canWrite: Boolean,
    onDismiss: () -> Unit,
    onSave: (String?, Map<String, String>) -> Unit
) {
    val isNew = row == null
    var name by remember { mutableStateOf(row?.get("name").orEmpty()) }
    var password by remember { mutableStateOf("") }
    var service by remember { mutableStateOf(row?.get("service").orEmpty().ifBlank { "pppoe" }) }
    var profile by remember { mutableStateOf(row?.get("profile").orEmpty().ifBlank { "default" }) }
    var comment by remember { mutableStateOf(row?.get("comment").orEmpty()) }
    var enabled by remember { mutableStateOf(row?.get("disabled") != "true") }
    var error by remember { mutableStateOf<String?>(null) }

    // The current value is always offered, even if the profile list has not loaded yet.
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

            error?.let { Text(it, color = DangerRed, style = MaterialTheme.typography.bodySmall) }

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
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    trailingIcon = {
                        if (option == value) Icon(Icons.Filled.Check, contentDescription = null)
                    },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
