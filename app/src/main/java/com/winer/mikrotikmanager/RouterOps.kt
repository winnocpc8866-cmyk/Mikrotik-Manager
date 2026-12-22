package com.winer.mikrotikmanager

/** Router identity and health shown on the Overview screen. */
data class RouterInfo(
    val identity: String,
    val model: String,
    val version: String,
    val cpuLoad: String,
    val usedMemory: Long,
    val totalMemory: Long,
    val uptime: String
)

suspend fun RouterOsApi.routerInfo(): RouterInfo {
    val identity = command(listOf("/system/identity/print")).firstOrNull()?.get("name").orEmpty()
    val resource = command(listOf("/system/resource/print")).firstOrNull().orEmpty()
    // routerboard only exists on physical MikroTik boards; x86 and CHR fall back to board-name.
    val routerboardModel = runCatching {
        command(listOf("/system/routerboard/print")).firstOrNull()?.get("model")
    }.getOrNull()
    val total = resource["total-memory"]?.toLongOrNull() ?: 0L
    val free = resource["free-memory"]?.toLongOrNull() ?: 0L
    return RouterInfo(
        identity = identity,
        model = routerboardModel.orEmpty().ifBlank { resource["board-name"].orEmpty() },
        version = resource["version"].orEmpty(),
        cpuLoad = resource["cpu-load"].orEmpty(),
        usedMemory = (total - free).coerceAtLeast(0L),
        totalMemory = total,
        uptime = resource["uptime"].orEmpty()
    )
}

/**
 * Enables or disables a PPP secret. Disabling also removes the live session, so the
 * customer is disconnected immediately instead of staying online until the next reconnect.
 */
suspend fun RouterOsApi.setUserEnabled(user: PppUser, enabled: Boolean) {
    setSecretDisabled(user.id, disabled = !enabled)
    if (!enabled) {
        user.session?.get(".id")?.let { removeActive(it) }
    }
}

/** Sends four pings from the router and returns a one-line summary. */
suspend fun RouterOsApi.pingSummary(address: String): String {
    val rows = command(listOf("/ping", "=address=$address", "=count=4"))
    val replies = rows.count { it["status"].isNullOrEmpty() && it["time"] != null }
    val times = rows.mapNotNull { row ->
        Regex("[0-9]+(\\.[0-9]+)?").find(row["time"].orEmpty())?.value?.toDoubleOrNull()
    }
    return if (replies == 0) {
        "No reply from $address"
    } else {
        val avg = if (times.isEmpty()) "-" else "%.1f ms".format(times.average())
        "$address: $replies/${rows.size} replies, avg $avg"
    }
}

/** Name of the PPPoE server interface for a user, as RouterOS names it. */
fun pppoeInterfaceName(username: String): String = "<pppoe-$username>"
