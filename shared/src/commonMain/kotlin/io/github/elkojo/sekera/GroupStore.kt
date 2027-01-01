package io.github.elkojo.sekera

import sekera.sync.Progress
import sekera.sync.SignedOperation

data class StoredGroup(
    val id: String,
    /** The member that uses this phone, if chosen. */
    val me: String?,
    /** The secret that gives access to the shared group. */
    val key: String,
    val operations: List<SignedOperation>,
    /** From the invite. Used until the group's own data has arrived. */
    val name: String = "",
    val relays: List<String> = emptyList(),
    val muted: Boolean = false,
)

/** Where a device keeps its groups: operations, and what is needed to share them. Everything else is calculated. */
interface GroupStore {
    /** Signs everything that this device changes. */
    val deviceKey: String

    fun load(): List<StoredGroup>

    /** Adds what is new. Existing groups and operations stay as they are. */
    fun add(groups: List<StoredGroup>)

    fun setMe(group: String, member: String)

    fun setMuted(group: String, muted: Boolean)

    /** With a new key everything must be sent again. */
    fun setAccess(group: String, key: String, relays: List<String>)

    fun remove(group: String)

    /** On this relay, or on any. */
    fun delivered(group: String, relay: String? = null): Set<String>

    fun setDelivered(group: String, relay: String, ids: Set<String>, replace: Boolean)

    fun progress(group: String, relay: String): Progress

    fun setProgress(group: String, relay: String, progress: Progress)

    /** Returns when everything is stored for good. Nothing is sent before that. */
    suspend fun flush() {}
}
