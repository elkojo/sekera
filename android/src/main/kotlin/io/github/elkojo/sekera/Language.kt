package io.github.elkojo.sekera

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/** The language of the interface. Android 13 and newer does most of it, and shows the same choice in its own settings. */
object Language {
    /** Each with its own name, so that everybody finds theirs. Empty means the language of the phone. */
    val ALL = listOf("en" to "English", "cs" to "Čeština", "sk" to "Slovenčina")

    private val byAndroid get() = Build.VERSION.SDK_INT >= 33

    fun chosen(context: Context): String {
        val tag = if (byAndroid) context.getSystemService(LocaleManager::class.java).applicationLocales.takeIf { !it.isEmpty }?.get(0)?.language.orEmpty() else settings(context).language
        return tag.takeIf { it in ALL.map { (known, _) -> known } }.orEmpty()
    }

    /** True if the screen has to be built again to show it. */
    fun choose(context: Context, tag: String): Boolean {
        if (byAndroid) {
            context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
            return false
        }
        settings(context).language = tag
        // The names of the notification channels are visible in the Android settings.
        Notifications.createChannels(context)
        return true
    }

    /** What a context has to change on older versions of Android. Null if nothing. */
    fun locale(context: Context): Locale? {
        if (byAndroid) return null
        val tag = settings(context).language
        val locale = if (tag.isEmpty()) Resources.getSystem().configuration.locales[0] else Locale.forLanguageTag(tag)
        // Amounts and dates are written with this one.
        if (Locale.getDefault() != locale) Locale.setDefault(locale)
        return locale.takeIf { tag.isNotEmpty() }
    }

    /** For texts outside of a screen, such as notifications. */
    fun wrap(context: Context): Context {
        val locale = locale(context) ?: return context
        return context.createConfigurationContext(Configuration().apply { fontScale = context.resources.configuration.fontScale; setLocale(locale) })
    }

    private fun settings(context: Context) = (context.applicationContext as SekeraApp).settings
}
