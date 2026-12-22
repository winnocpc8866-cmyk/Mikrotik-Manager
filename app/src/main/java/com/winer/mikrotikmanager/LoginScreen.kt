package com.winer.mikrotikmanager

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val TAB_LOGIN = 0
private const val TAB_SAVED = 1
private const val TAB_DISCOVERED = 2

private fun defaultPort(useTls: Boolean) = if (useTls) 8729 else 8728

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(vm: RouterViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profiles by vm.profiles.collectAsState()
    val discovered = remember { mutableStateMapOf<String, DiscoveredRouter>() }

    var tab by rememberSaveable { mutableStateOf(TAB_LOGIN) }
    var address by rememberSaveable { mutableStateOf("192.168.88.1") }
    var port by rememberSaveable { mutableStateOf(defaultPort(false).toString()) }
    var user by rememberSaveable { mutableStateOf("admin") }
    var password by rememberSaveable { mutableStateOf("") }
    var useTls by rememberSaveable { mutableStateOf(false) }
    var remember by rememberSaveable { mutableStateOf(true) }
    var keepPassword by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun connect(
        host: String,
        portNumber: Int,
        login: String,
        pass: String,
        tls: Boolean,
        save: Boolean,
        keep: Boolean
    ) {
        scope.launch {
            busy = true
            error = null
            vm.connect(host, portNumber, login, pass, tls, save, keep)
                .onFailure { error = it.message ?: "Connection failed" }
            busy = false
        }
    }

    fun fillFrom(profile: RouterProfile) {
        address = profile.host
        port = profile.port.toString()
        user = profile.username
        useTls = profile.useTls
        password = profile.password ?: ""
        keepPassword = profile.password != null
        tab = TAB_LOGIN
    }

    // Discovery runs only while the Discovered tab is visible; leaving the tab cancels it.
    LaunchedEffect(tab) {
        if (tab == TAB_DISCOVERED) {
            try {
                MndpDiscovery.discover(context).collect { discovered[it.address] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = "Discovery failed: ${e.message}"
            }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text("MikroTik Manager") }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            TabRow(selectedTabIndex = tab) {
                listOf("Login", "Saved", "Discovered").forEachIndexed { i, label ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(label) })
                }
            }

            when (tab) {
                TAB_LOGIN -> LazyColumn(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text("Connect to a router", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text(
                            "Uses the RouterOS API service from IP > Services (port 8728). Turn on Secure for API-SSL (8729).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Address") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = port,
                            onValueChange = { port = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = user,
                            onValueChange = { user = it },
                            label = { Text("Login") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = useTls, onCheckedChange = { checked ->
                                useTls = checked
                                if (port == "8728" || port == "8729") port = defaultPort(checked).toString()
                            })
                            Text("Secure (API-SSL)")
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = remember, onCheckedChange = {
                                remember = it
                                if (!it) keepPassword = false
                            })
                            Text("Save to Saved list")
                        }
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = keepPassword,
                                enabled = remember,
                                onCheckedChange = { keepPassword = it }
                            )
                            Text("Save password (encrypted on this device)")
                        }
                    }
                    item {
                        Text(
                            if (useTls) {
                                "First connection stores the router's certificate. Later connections refuse a different certificate."
                            } else {
                                "Plain API sends the password unencrypted. Use only on a trusted network."
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(
                                enabled = !busy && address.isNotBlank() && port.toIntOrNull() != null,
                                onClick = {
                                    connect(
                                        address, port.toInt(), user, password,
                                        useTls, remember, keepPassword
                                    )
                                }
                            ) { Text("Connect") }
                            if (busy) CircularProgressIndicator(Modifier.width(24.dp))
                        }
                    }
                    item { ErrorText(error) }
                }

                TAB_SAVED -> LazyColumn(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (profiles.isEmpty()) {
                        item { Text("No saved routers yet. Connect with \"Save to Saved list\" checked.") }
                    }
                    items(profiles, key = { it.id }) { profile ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f).clickable {
                                    if (profile.password != null) {
                                        connect(
                                            profile.host, profile.port, profile.username, profile.password,
                                            profile.useTls, true, true
                                        )
                                    } else {
                                        fillFrom(profile)
                                    }
                                }) {
                                    Text(profile.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${profile.username}@${profile.host}:${profile.port}" +
                                            if (profile.useTls) " · SSL" else "",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                IconButton(onClick = { vm.deleteProfile(profile.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                    item { ErrorText(error) }
                }

                TAB_DISCOVERED -> LazyColumn(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (discovered.isEmpty()) {
                        item {
                            Text("Listening for MikroTik neighbor broadcasts on UDP 5678. Routers usually appear within a minute.")
                        }
                    }
                    items(discovered.values.toList(), key = { it.address }) { router ->
                        Card(Modifier.fillMaxWidth().clickable {
                            address = router.address
                            port = defaultPort(useTls).toString()
                            tab = TAB_LOGIN
                        }) {
                            Column(Modifier.padding(12.dp)) {
                                Text(
                                    router.identity.ifBlank { router.address },
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    listOf(router.address, router.board, router.version)
                                        .filter { it.isNotBlank() }
                                        .joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                if (router.mac.isNotBlank()) {
                                    Text(router.mac, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                    item { ErrorText(error) }
                }
            }
        }
    }
}

@Composable
private fun ErrorText(message: String?) {
    if (message != null) {
        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
}
