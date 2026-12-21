package com.winer.mikrotikmanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { ManagerScreen() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManagerScreen() {
    var host by remember { mutableStateOf("192.168.88.1") }
    var port by remember { mutableStateOf("8729") }
    var user by remember { mutableStateOf("admin") }
    var pass by remember { mutableStateOf("") }
    var tls by remember { mutableStateOf(true) }
    var connected by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Not connected") }
    var tab by remember { mutableStateOf(0) }
    var rows by remember { mutableStateOf(listOf<String>()) }
    var api by remember { mutableStateOf<RouterOsApi?>(null) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = { TopAppBar(title = { Text("WINER MikroTik Manager") }) }
    ) { padding ->
        LazyColumn(Modifier.padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text("Router connection", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(host, { host=it }, label={Text("Router IP / Domain")}, modifier=Modifier.fillMaxWidth())
                OutlinedTextField(port, { port=it }, label={Text("API Port")}, modifier=Modifier.fillMaxWidth())
                OutlinedTextField(user, { user=it }, label={Text("Username")}, modifier=Modifier.fillMaxWidth())
                OutlinedTextField(pass, { pass=it }, label={Text("Password")}, modifier=Modifier.fillMaxWidth())
                Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(tls, { tls=it }); Text("Use API-SSL (recommended)")
                }
                Button(onClick = {
                    scope.launch {
                        try {
                            val client=RouterOsApi(host, port.toInt(), user, pass, tls)
                            client.connect(); api=client; connected=true; status="Connected"
                        } catch (e: Exception) { connected=false; status=e.message ?: "Connection failed" }
                    }
                }, enabled=!connected) { Text("Connect") }
                Text(status, color=if(connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
            }
            item {
                Text("Management", style=MaterialTheme.typography.titleLarge)
                TabRow(selectedTabIndex=tab) {
                    listOf("Secrets","Active","Interfaces").forEachIndexed { i, label ->
                        Tab(selected=tab==i, onClick={tab=i}, text={Text(label)})
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button(onClick={
                        scope.launch {
                            try {
                                val path=when(tab){0->"/ppp/secret/print";1->"/ppp/active/print";else->"/interface/print"}
                                rows=api?.command(listOf(path)) ?: emptyList()
                                status="Loaded ${rows.size} fields"
                            } catch(e:Exception){status=e.message ?: "Request failed"}
                        }
                    }, enabled=connected) { Text("Refresh") }
                    OutlinedButton(onClick={
                        scope.launch { api?.close(); api=null; connected=false; status="Disconnected"; rows=emptyList() }
                    }, enabled=connected) { Text("Disconnect") }
                }
            }
            items(rows) { Text(it, style=MaterialTheme.typography.bodySmall) }
            item {
                Text("Prototype: initial connection and read-only commands. Write actions, live traffic polling, saved router profiles and refined light/dark navigation are planned next.", style=MaterialTheme.typography.bodySmall)
            }
        }
    }
}
