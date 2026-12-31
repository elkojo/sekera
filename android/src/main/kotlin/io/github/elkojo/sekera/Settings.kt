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

    companion object {
        val INTERVALS = listOf(0, 15, 30, 60, 180, 360, 720, 1440)
    }
}
