package io.github.elkojo.sekera

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import sekera.core.Change
import sekera.core.operationText
import sekera.core.readOperation
import sekera.sync.Nostr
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

/** The database. It holds operations and what is needed to share them. Everything else is calculated. */
class Store(context: Context, name: String? = "sekera.db") : SQLiteOpenHelper(context, name, null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE phone (device_key TEXT NOT NULL)")
        db.execSQL(
            "CREATE TABLE groups (id TEXT PRIMARY KEY, me TEXT, group_key TEXT NOT NULL, name TEXT NOT NULL, relays TEXT NOT NULL, muted INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE TABLE operations (id TEXT PRIMARY KEY, group_id TEXT NOT NULL REFERENCES groups(id) ON DELETE CASCADE, " +
                "text TEXT NOT NULL, signature TEXT NOT NULL)",
        )
        db.execSQL("CREATE INDEX operations_by_group ON operations(group_id)")
        db.execSQL(
            "CREATE TABLE delivered (group_id TEXT NOT NULL REFERENCES groups(id) ON DELETE CASCADE, relay TEXT NOT NULL, " +
                "operation TEXT NOT NULL, PRIMARY KEY (group_id, relay, operation)) WITHOUT ROWID",
        )
        db.execSQL(
            "CREATE TABLE progress (group_id TEXT NOT NULL REFERENCES groups(id) ON DELETE CASCADE, relay TEXT NOT NULL, " +
                "read_until INTEGER NOT NULL, full_check INTEGER NOT NULL, PRIMARY KEY (group_id, relay))",
        )
        db.insertOrThrow("phone", null, ContentValues().apply { put("device_key", Nostr.newSecretKey()) })
    }

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    /** Version 1 had no signatures. Its groups were never shared, so this phone can sign everything again. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        val groups = db.rawQuery("SELECT id, me FROM groups", null).use { it.map { getString(0) to getString(1) } }
        val texts = db.rawQuery("SELECT group_id, id, text FROM operations", null)
            .use { it.map { getString(0) to (getString(1) to getString(2)) } }.groupBy({ it.first }, { it.second })
        for (table in listOf("operations", "groups", "phone")) db.execSQL("DROP TABLE $table")
        onCreate(db)
        val key = db.deviceKey()
        for ((id, me) in groups) db.add(StoredGroup(id, me, Nostr.newSecretKey(), signAgain(id, texts[id].orEmpty().toMap(), key)))
    }

    val deviceKey: String by lazy { readableDatabase.deviceKey() }

    private fun SQLiteDatabase.deviceKey() = rawQuery("SELECT device_key FROM phone", null).use { it.moveToFirst(); it.getString(0) }

    fun load(): List<StoredGroup> {
        val operations = readableDatabase.rawQuery("SELECT group_id, text, signature FROM operations", null)
            .use { it.map { getString(0) to SignedOperation(getString(1), getString(2)) } }.groupBy({ it.first }, { it.second })
        return readableDatabase.rawQuery("SELECT id, me, group_key, name, relays, muted FROM groups", null).use {
            it.map {
                val relays = getString(4).split(' ').filter(String::isNotEmpty)
                StoredGroup(getString(0), getString(1), getString(2), operations[getString(0)].orEmpty(), getString(3), relays, getInt(5) != 0)
            }
        }
    }

    /** Adds what is new. Existing groups and operations stay as they are. */
    fun add(groups: List<StoredGroup>) = inTransaction { db -> groups.forEach { db.add(it) } }

    private fun SQLiteDatabase.add(group: StoredGroup) {
        val row = ContentValues().apply {
            put("id", group.id); put("me", group.me); put("group_key", group.key); put("name", group.name)
            put("relays", group.relays.joinToString(" ")); put("muted", if (group.muted) 1 else 0)
        }
        insertWithOnConflict("groups", null, row, SQLiteDatabase.CONFLICT_IGNORE)
        for (operation in group.operations) {
            val values = ContentValues().apply {
                put("id", operation.id); put("group_id", group.id); put("text", operation.text); put("signature", operation.signature)
            }
            insertWithOnConflict("operations", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    fun setMe(group: String, member: String?) = update(group) { put("me", member) }

    fun setMuted(group: String, muted: Boolean) = update(group) { put("muted", if (muted) 1 else 0) }

    /** With a new key everything must be sent again. */
    fun setAccess(group: String, key: String, relays: List<String>) = inTransaction { db ->
        db.update("groups", ContentValues().apply { put("group_key", key); put("relays", relays.joinToString(" ")) }, "id = ?", arrayOf(group))
        db.delete("delivered", "group_id = ?", arrayOf(group))
        db.delete("progress", "group_id = ?", arrayOf(group))
    }

    private fun update(group: String, values: ContentValues.() -> Unit) = inTransaction { db ->
        db.update("groups", ContentValues().apply(values), "id = ?", arrayOf(group))
    }

    fun remove(group: String) = inTransaction { db -> db.delete("groups", "id = ?", arrayOf(group)) }

    fun delivered(group: String, relay: String? = null): Set<String> {
        val (where, values) = if (relay == null) "" to arrayOf(group) else " AND relay = ?" to arrayOf(group, relay)
        return readableDatabase.rawQuery("SELECT operation FROM delivered WHERE group_id = ?$where", values).use { it.map { getString(0) } }.toSet()
    }

    fun setDelivered(group: String, relay: String, ids: Set<String>, replace: Boolean) = inTransaction { db ->
        if (replace) db.delete("delivered", "group_id = ? AND relay = ?", arrayOf(group, relay))
        for (id in ids) {
            val values = ContentValues().apply { put("group_id", group); put("relay", relay); put("operation", id) }
            db.insertWithOnConflict("delivered", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    fun progress(group: String, relay: String): Progress =
        readableDatabase.rawQuery("SELECT read_until, full_check FROM progress WHERE group_id = ? AND relay = ?", arrayOf(group, relay))
            .use { it.map { Progress(getLong(0), getLong(1)) } }.firstOrNull() ?: Progress()

    fun setProgress(group: String, relay: String, progress: Progress) = inTransaction { db ->
        val values = ContentValues().apply {
            put("group_id", group); put("relay", relay); put("read_until", progress.readUntil); put("full_check", progress.lastFullCheck)
        }
        db.insertWithOnConflict("progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun <T> Cursor.map(read: Cursor.() -> T): List<T> = buildList { while (moveToNext()) add(read()) }

    private fun inTransaction(work: (SQLiteDatabase) -> Unit) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            work(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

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
