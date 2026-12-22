package com.winer.mikrotikmanager

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun HomeScreen(
    info: RouterInfo?,
    total: Int,
    active: Int,
    inactive: Int,
    disabled: Int,
    onStat: (StatusFilter) -> Unit,
    onOpen: (Route, StatusFilter) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        Text("Overview", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.size(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                label = "Total users",
                count = total,
                icon = Icons.Filled.People,
                tint = IndigoAccent,
                selected = false,
                onClick = { onStat(StatusFilter.ALL) },
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Active",
                count = active,
                icon = Icons.Filled.Wifi,
                tint = SuccessGreen,
                selected = false,
                onClick = { onStat(StatusFilter.ACTIVE) },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.size(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            StatCard(
                label = "Inactive",
                count = inactive,
                icon = Icons.Filled.History,
                tint = WarnAmber,
                selected = false,
                onClick = { onStat(StatusFilter.INACTIVE) },
                modifier = Modifier.weight(1f)
            )
            StatCard(
                label = "Disabled",
                count = disabled,
                icon = Icons.Filled.Block,
                tint = DangerRed,
                selected = false,
                onClick = { onStat(StatusFilter.DISABLED) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.size(20.dp))
        RouterCard(info)

        Spacer(Modifier.size(20.dp))
        Text("Menu", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.size(8.dp))
        MenuItem(Icons.Filled.Person, BlueAccent, "PPPoE users", "$total secrets on this router") {
            onOpen(Route.USERS, StatusFilter.ALL)
        }
        MenuItem(Icons.Filled.Wifi, SuccessGreen, "Active sessions", "$active customers online now") {
            onOpen(Route.ACTIVE, StatusFilter.ALL)
        }
        MenuItem(Icons.Filled.Block, DangerRed, "Disabled users", "$disabled disabled secrets") {
            onOpen(Route.USERS, StatusFilter.DISABLED)
        }
        MenuItem(Icons.Filled.History, WarnAmber, "Inactive users", "$inactive not connected right now") {
            onOpen(Route.USERS, StatusFilter.INACTIVE)
        }
        MenuItem(Icons.Filled.SettingsEthernet, CyanAccent, "Interfaces & live traffic", "Port status and realtime rates") {
            onOpen(Route.INTERFACES, StatusFilter.ALL)
        }
    }
}

@Composable
private fun RouterCard(info: RouterInfo?) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF0F172A), IndigoAccent)))
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = Icons.Filled.Dns, tint = Color.White, size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    info?.identity?.ifBlank { "Router" } ?: "Connecting…",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    listOf(info?.model.orEmpty(), info?.version?.let { "RouterOS $it" }.orEmpty())
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                        .ifBlank { " " },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.size(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            Metric("CPU", info?.cpuLoad?.takeIf { it.isNotBlank() }?.let { "$it%" } ?: "—")
            Metric(
                "Memory",
                if (info == null || info.totalMemory == 0L) "—"
                else "%.1f / %.1f GiB".format(info.usedMemory / 1073741824.0, info.totalMemory / 1073741824.0)
            )
            Metric("Uptime", info?.uptime?.ifBlank { "—" } ?: "—")
        }
    }
}

@Composable
private fun Metric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
    }
}

@Composable
private fun MenuItem(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon = icon, tint = tint, size = 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
