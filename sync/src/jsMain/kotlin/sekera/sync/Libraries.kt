package sekera.sync.libraries

import org.khronos.webgl.Uint8Array

@JsModule("@noble/curves/secp256k1.js")
internal external object Curves { val schnorr: Schnorr }

internal external interface Schnorr {
    fun getPublicKey(secret: Uint8Array): Uint8Array
    fun sign(message: Uint8Array, secret: Uint8Array): Uint8Array
    fun verify(signature: Uint8Array, message: Uint8Array, publicKey: Uint8Array): Boolean
    fun keygen(): dynamic
}

@JsModule("@noble/hashes/sha2.js")
internal external object Hashes { fun sha256(data: Uint8Array): Uint8Array }
