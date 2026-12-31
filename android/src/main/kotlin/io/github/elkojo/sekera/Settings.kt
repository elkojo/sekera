package io.github.elkojo.sekera

import android.content.Context
import androidx.core.content.edit

class Settings(context: Context) {
    private val values = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Off until the user turns it on, because it contacts a service on the internet. */
    var automaticRates: Boolean
        get() = values.getBoolean("automatic_rates", false)
        set(value) = values.edit { putBoolean("automatic_rates", value) }
}
