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
