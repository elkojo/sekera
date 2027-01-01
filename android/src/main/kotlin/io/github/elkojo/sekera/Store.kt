package io.github.elkojo.sekera

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import sekera.sync.Nostr
import sekera.sync.Progress
import sekera.sync.SignedOperation

/** The database. It holds operations and what is needed to share them. Everything else is calculated. */
class Store(context: Context, name: String? = "sekera.db") : SQLiteOpenHelper(context, name, null, 2), GroupStore {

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

    override val deviceKey: String by lazy { readableDatabase.deviceKey() }

    private fun SQLiteDatabase.deviceKey() = rawQuery("SELECT device_key FROM phone", null).use { it.moveToFirst(); it.getString(0) }

    override fun load(): List<StoredGroup> {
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
    override fun add(groups: List<StoredGroup>) = inTransaction { db -> groups.forEach { db.add(it) } }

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

    override fun setMe(group: String, member: String) = update(group) { put("me", member) }

    override fun setMuted(group: String, muted: Boolean) = update(group) { put("muted", if (muted) 1 else 0) }

    /** With a new key everything must be sent again. */
    override fun setAccess(group: String, key: String, relays: List<String>) = inTransaction { db ->
        db.update("groups", ContentValues().apply { put("group_key", key); put("relays", relays.joinToString(" ")) }, "id = ?", arrayOf(group))
        db.delete("delivered", "group_id = ?", arrayOf(group))
        db.delete("progress", "group_id = ?", arrayOf(group))
    }

    private fun update(group: String, values: ContentValues.() -> Unit) = inTransaction { db ->
        db.update("groups", ContentValues().apply(values), "id = ?", arrayOf(group))
    }

    override fun remove(group: String) = inTransaction { db -> db.delete("groups", "id = ?", arrayOf(group)) }

    override fun delivered(group: String, relay: String?): Set<String> {
        val (where, values) = if (relay == null) "" to arrayOf(group) else " AND relay = ?" to arrayOf(group, relay)
        return readableDatabase.rawQuery("SELECT operation FROM delivered WHERE group_id = ?$where", values).use { it.map { getString(0) } }.toSet()
    }

    override fun setDelivered(group: String, relay: String, ids: Set<String>, replace: Boolean) = inTransaction { db ->
        if (replace) db.delete("delivered", "group_id = ? AND relay = ?", arrayOf(group, relay))
        for (id in ids) {
            val values = ContentValues().apply { put("group_id", group); put("relay", relay); put("operation", id) }
            db.insertWithOnConflict("delivered", null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    override fun progress(group: String, relay: String): Progress =
        readableDatabase.rawQuery("SELECT read_until, full_check FROM progress WHERE group_id = ? AND relay = ?", arrayOf(group, relay))
            .use { it.map { Progress(getLong(0), getLong(1)) } }.firstOrNull() ?: Progress()

    override fun setProgress(group: String, relay: String, progress: Progress) = inTransaction { db ->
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
