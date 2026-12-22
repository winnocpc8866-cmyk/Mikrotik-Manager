package com.winer.mikrotikmanager

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.material.icons.filled.PowerSettingsNew

@Composable
fun ActiveScreen(
    sessions: List<Map<String, String>>,
    query: String,
    onQuery: (String) -> Unit,
    canWrite: Boolean,
    onTraffic: (Map<String, String>) -> Unit,
    onKick: (Map<String, String>) -> Unit
) {
    val needle = query.trim()
    SearchField(query = query, placeholder = "Search sessions by name, IP, MAC", onChange = onQuery)
    ItemList(
        rows = sessions.filter { it.matchesRow(needle) },
        key = { it[".id"] ?: it.toString() },
        empty = "No active PPP sessions right now",
        icon = Icons.Filled.Wifi
    ) { row, modifier ->
        Card(
            onClick = { onTraffic(row) },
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
                        row["name"].orEmpty().ifBlank { "(no name)" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        listOf(row["address"], row["uptime"], row["caller-id"])
                            .filter { !it.isNullOrBlank() }
                            .joinToString(" · ")
                            .ifBlank { "Session" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "↓ ${formatBytes(row["bytes-out"]?.toLongOrNull() ?: 0L)}   ↑ ${formatBytes(row["bytes-in"]?.toLongOrNull() ?: 0L)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { onTraffic(row) }) {
                    Icon(Icons.Filled.BarChart, contentDescription = "Live traffic", tint = CyanAccent)
                }
                IconButton(onClick = { onKick(row) }, enabled = canWrite) {
                    Icon(
                        Icons.Filled.PowerSettingsNew,
                        contentDescription = "Disconnect",
                        tint = if (canWrite) DangerRed else MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

@Composable
fun InterfacesScreen(
    interfaces: List<Map<String, String>>,
    query: String,
    onQuery: (String) -> Unit,
    canWrite: Boolean,
    onTraffic: (String) -> Unit,
    onToggle: (String, Boolean) -> Unit
) {
    val needle = query.trim()
    SearchField(query = query, placeholder = "Search interfaces", onChange = onQuery)
    ItemList(
        rows = interfaces.filter { it.matchesRow(needle) },
        key = { it[".id"] ?: it.toString() },
        empty = "No interfaces found",
        icon = Icons.Filled.SettingsEthernet
    ) { row, modifier ->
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
            onClick = { onTraffic(name) },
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
                Switch(
                    checked = !disabled,
                    onCheckedChange = { onToggle(row[".id"].orEmpty(), it) },
                    enabled = canWrite
                )
            }
        }
    }
}

/**
 * Live rate for one interface, sampled once a second. Works for physical interfaces and
 * for PPPoE sessions (their interface is named <pppoe-username>).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrafficSheet(
    api: RouterOsApi,
    interfaceName: String,
    title: String,
    onDismiss: () -> Unit
) {
    var rx by remember { mutableLongStateOf(0L) }
    var tx by remember { mutableLongStateOf(0L) }
    var peak by remember { mutableLongStateOf(1L) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(interfaceName) {
        while (true) {
            try {
                val (down, up) = api.trafficOnce(interfaceName)
                rx = down
                tx = up
                peak = maxOf(peak, down, up, 1L)
                error = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Could not read traffic: ${e.message ?: "unknown error"}"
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
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    interfaceName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RateRow("Download", rx, peak, Icons.Filled.ArrowDownward, SuccessGreen)
            RateRow("Upload", tx, peak, Icons.Filled.ArrowUpward, IndigoAccent)
            Text(
                "Live rate, updated every second.",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            error?.let { Text(it, color = DangerRed, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun RateRow(label: String, bps: Long, peak: Long, icon: ImageVector, color: Color) {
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
