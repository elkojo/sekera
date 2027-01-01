package io.github.elkojo.sekera

/** A group read from a backup. */
sealed interface BackupGroup {
    data class Signed(val group: StoredGroup) : BackupGroup

    /** From the first app version, which did not sign operations. [texts] are operation texts by ID. */
    data class Unsigned(val id: String, val me: String?, val texts: Map<String, String>) : BackupGroup
}
