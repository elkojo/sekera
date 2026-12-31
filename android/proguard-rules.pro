# The source is public, so readable names in crash reports are worth more than hiding them.
-dontobfuscate

# Called from native code.
-keep class fr.acinq.secp256k1.** { *; }
