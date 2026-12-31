package io.github.elkojo.sekera

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** An operation as it is stored: the exact text and its hash. */
data class StoredOperation(val id: String, val text: String)

/** [me] is the member that uses this phone, if chosen. */
data class StoredGroup(val id: String, val me: String?, val operations: List<StoredOperation>)

/** The database. It holds only operations. Everything else is calculated from them. */
class Store(context: Context, name: String? = "sekera.db") : SQLiteOpenHelper(context, name, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE phone (device TEXT NOT NULL)")
        db.execSQL("CREATE TABLE groups (id TEXT PRIMARY KEY, me TEXT)")
        db.execSQL(
            "CREATE TABLE operations (id TEXT PRIMARY KEY, group_id TEXT NOT NULL REFERENCES groups(id) ON DELETE CASCADE, text TEXT NOT NULL)",
        )
        db.execSQL("CREATE INDEX operations_by_group ON operations(group_id)")
        db.insertOrThrow("phone", null, ContentValues().apply { put("device", randomId()) })
    }

    override fun onConfigure(db: SQLiteDatabase) = db.setForeignKeyConstraintsEnabled(true)

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    val device: String by lazy {
        readableDatabase.rawQuery("SELECT device FROM phone", null).use { it.moveToFirst(); it.getString(0) }
    }

    fun load(): List<StoredGroup> {
        val operations = mutableMapOf<String, MutableList<StoredOperation>>()
        readableDatabase.rawQuery("SELECT group_id, id, text FROM operations", null).use {
            while (it.moveToNext()) {
                operations.getOrPut(it.getString(0)) { mutableListOf() } += StoredOperation(it.getString(1), it.getString(2))
            }
        }
        return readableDatabase.rawQuery("SELECT id, me FROM groups", null).use {
            buildList {
                while (it.moveToNext()) add(StoredGroup(it.getString(0), it.getString(1), operations[it.getString(0)].orEmpty()))
            }
        }
    }

    /** Adds what is new. Existing groups and operations stay as they are. */
    fun add(groups: List<StoredGroup>) = inTransaction { db ->
        for (group in groups) {
            val row = ContentValues().apply { put("id", group.id); put("me", group.me) }
            db.insertWithOnConflict("groups", null, row, SQLiteDatabase.CONFLICT_IGNORE)
            for (operation in group.operations) {
                val values = ContentValues().apply {
                    put("id", operation.id); put("group_id", group.id); put("text", operation.text)
                }
                db.insertWithOnConflict("operations", null, values, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
    }

    fun setMe(group: String, member: String?) = inTransaction { db ->
        db.update("groups", ContentValues().apply { put("me", member) }, "id = ?", arrayOf(group))
    }

    fun remove(group: String) = inTransaction { db -> db.delete("groups", "id = ?", arrayOf(group)) }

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
