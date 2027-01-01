package io.github.elkojo.sekera

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

enum class Theme { SYSTEM, LIGHT, DARK }

class Settings(context: Context) {
    private val values = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Off until the user turns it on, because it contacts a service on the internet. */
    var automaticRates: Boolean
        get() = values.getBoolean("automatic_rates", false)
        set(value) = values.edit { putBoolean("automatic_rates", value) }

    /** Minutes between checks for changes. 0 means never. */
    var checkInterval: Int
        get() = values.getInt("check_interval", 15)
        set(value) = values.edit { putInt("check_interval", value) }

    /** When the last check in the background reached a relay. 0 if never. */
    var lastCheck: Long
        get() = values.getLong("last_check", 0)
        set(value) = values.edit { putLong("last_check", value) }

    /** Only used before Android 13. See [Language]. */
    var language: String
        get() = values.getString("language", null).orEmpty()
        set(value) = values.edit { putString("language", value) }

    /** The folder for automatic backups, or null if they are off. */
    var backupFolder: String?
        get() = values.getString("backup_folder", null)
        set(value) = values.edit { putString("backup_folder", value) }

    /** Kept only while automatic backups are on. The groups are on this phone without a password as well. */
    var backupPassword: String
        get() = values.getString("backup_password", null).orEmpty()
        set(value) = values.edit { if (value.isEmpty()) remove("backup_password") else putString("backup_password", value) }

    /** Part of the file names of this phone. Says nothing about the phone. */
    val backupId: String
        get() = values.getString("backup_id", null) ?: randomId().take(6).also { values.edit { putString("backup_id", it) } }

    var lastBackup: Long
        get() = values.getLong("last_backup", 0)
        set(value) = values.edit { putLong("last_backup", value) }

    private var currentBackupFailed by mutableStateOf(values.getBoolean("backup_failed", false))

    /** The last automatic backup did not work. */
    var backupFailed: Boolean
        get() = currentBackupFailed
        set(value) {
            currentBackupFailed = value
            values.edit { putBoolean("backup_failed", value) }
        }

    private var currentArchived by mutableStateOf(values.getStringSet("archived", null).orEmpty().toSet())

    /** Groups that the user of this phone no longer needs every day. */
    var archived: Set<String>
        get() = currentArchived
        set(value) {
            currentArchived = value
            values.edit { putStringSet("archived", value) }
        }

    var instant: Boolean
        get() = values.getBoolean("instant", false)
        set(value) = values.edit { putBoolean("instant", value) }

    private var currentTheme by mutableStateOf(Theme.entries.find { it.name == values.getString("theme", null) } ?: Theme.SYSTEM)

    /** The interface follows a change at once. */
    var theme: Theme
        get() = currentTheme
        set(value) {
            currentTheme = value
            values.edit { putString("theme", value.name) }
        }

    /** In percent of the text size chosen in Android. */
    var textSize: Int
        get() = values.getInt("text_size", 100)
        set(value) = values.edit { putInt("text_size", value) }

    /** Days between checks for a new version of the app. 0 means never: off until the user turns it on, because it contacts GitHub. */
    var updateInterval: Int
        get() = values.getInt("update_interval", 0)
        set(value) = values.edit { putInt("update_interval", value) }

    private var currentNewest by mutableStateOf(values.getString("newest_version", null))

    /** The newest version at the last check, which may be the installed one. */
    var newestVersion: String?
        get() = currentNewest
        set(value) {
            currentNewest = value
            values.edit { putString("newest_version", value) }
        }

    /** The version that the user was last notified about. */
    var announcedVersion: String?
        get() = values.getString("announced_version", null)
        set(value) = values.edit { putString("announced_version", value) }

    companion object {
        val INTERVALS = listOf(0, 15, 30, 60, 180, 360, 720, 1440)
        val TEXT_SIZES = listOf(85, 100, 115, 130, 150)
        val UPDATE_INTERVALS = listOf(0, 1, 7, 30)
    }
}
