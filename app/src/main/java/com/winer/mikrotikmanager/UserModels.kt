package com.winer.mikrotikmanager

enum class UserStatus(val label: String) {
    ACTIVE("Active"),
    INACTIVE("Inactive"),
    DISABLED("Disabled")
}

/**
 * A PPP secret (the account) joined with its live session, when one exists.
 * Status: disabled secrets are DISABLED, enabled secrets with a session are ACTIVE,
 * and the rest are INACTIVE.
 */
class PppUser(
    val secret: Map<String, String>,
    val session: Map<String, String>?
) {
    val id: String get() = secret[".id"].orEmpty()
    val name: String get() = secret["name"].orEmpty()
    val profile: String get() = secret["profile"].orEmpty()
    val service: String get() = secret["service"].orEmpty()
    val comment: String get() = secret["comment"].orEmpty()

    val status: UserStatus
        get() = when {
            secret["disabled"] == "true" -> UserStatus.DISABLED
            session != null -> UserStatus.ACTIVE
            else -> UserStatus.INACTIVE
        }

    /** Live address when connected, otherwise the address configured on the secret. */
    val ip: String
        get() = session?.get("address")?.takeIf { it.isNotBlank() }
            ?: secret["remote-address"].orEmpty()

    val mac: String get() = session?.get("caller-id").orEmpty()
    val uptime: String get() = session?.get("uptime").orEmpty()

    /** Bytes the customer uploaded in the current session (router receive). Zero when offline. */
    val bytesIn: Long get() = session?.get("bytes-in")?.toLongOrNull() ?: 0L

    /** Bytes the customer downloaded in the current session (router transmit). Zero when offline. */
    val bytesOut: Long get() = session?.get("bytes-out")?.toLongOrNull() ?: 0L

    val totalBytes: Long
        get() = (session?.get("bytes-in")?.toLongOrNull() ?: 0L) +
            (session?.get("bytes-out")?.toLongOrNull() ?: 0L)

    fun matches(needle: String): Boolean =
        needle.isEmpty() || listOf(name, profile, service, comment, ip, mac)
            .any { it.contains(needle, ignoreCase = true) }
}

fun mergeUsers(
    secrets: List<Map<String, String>>,
    sessions: List<Map<String, String>>
): List<PppUser> {
    val sessionByName = sessions.associateBy { it["name"].orEmpty() }
    return secrets.map { PppUser(it, sessionByName[it["name"].orEmpty()]) }
}

/** Searches every visible field of a raw API row, except its internal .id. */
fun Map<String, String>.matchesRow(needle: String): Boolean =
    needle.isEmpty() || filterKeys { it != ".id" }.values.any { it.contains(needle, ignoreCase = true) }

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.2f GB".format(bytes / 1073741824.0)
    bytes >= 1L shl 20 -> "%.1f MB".format(bytes / 1048576.0)
    bytes >= 1L shl 10 -> "%.1f KB".format(bytes / 1024.0)
    else -> "$bytes B"
}
