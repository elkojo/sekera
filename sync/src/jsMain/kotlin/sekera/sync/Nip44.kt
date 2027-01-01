@file:JsModule("nostr-tools/nip44")
package sekera.sync.nip44

import org.khronos.webgl.Uint8Array

internal external object v2 {
    fun encrypt(plaintext: String, conversationKey: Uint8Array): String
    fun decrypt(payload: String, conversationKey: Uint8Array): String
    object utils { fun getConversationKey(secret: Uint8Array, pubkey: String): Uint8Array }
}
