package io.github.elkojo.sekera

import sekera.core.Change
import sekera.core.operationText
import sekera.core.readOperation
import sekera.sync.Nostr
import sekera.sync.SignedOperation

/**
 * Turns the unsigned operations of the first app version (ID to text) into signed ones of this phone.
 * Their order, times and meaning stay the same.
 */
fun signAgain(group: String, texts: Map<String, String>, deviceKey: String): List<SignedOperation> {
    val device = Nostr.publicKey(deviceKey)
    val newIds = mutableMapOf<String, String>()
    val sorted = texts.mapNotNull { (id, text) -> readOperation(id, text, group) }.sortedWith(compareBy({ it.clock }, { it.id }))
    return sorted.mapIndexed { index, old ->
        val change = when (val change = old.change) {
            is Change.SetEntry -> change.copy(basedOn = change.basedOn?.let { newIds[it] ?: it })
            is Change.DeleteEntry -> change.copy(basedOn = newIds[change.basedOn] ?: change.basedOn)
            else -> change
        }
        val text = operationText(group, device, index + 1L, index + 1L, old.time, change)
        SignedOperation(text, Nostr.sign(Nostr.hash(text), deviceKey)).also { newIds[old.id] = it.id }
    }
}
