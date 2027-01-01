package io.github.elkojo.sekera.web

import io.github.elkojo.sekera.localDay
import kotlinx.browser.localStorage
import kotlinx.browser.window
import sekera.core.Currency
import sekera.core.formatAmount
import kotlin.js.Date

/** Texts that only the web app needs: English, Czech, Slovak. All others come from the Android app. */
private val webTexts = mapOf(
    "web_no_groups" to listOf(
        "No groups yet. Create one, open an invite link that a friend sent you, or paste it under \"Join\".",
        "Zatím žádné skupiny. Založte novou, otevřete odkaz s pozvánkou od kamaráda, nebo ho vložte přes „Přidat se“.",
        "Zatiaľ žiadne skupiny. Založte novú, otvorte odkaz s pozvánkou od kamaráta, alebo ho vložte cez „Pridať sa“.",
    ),
    "web_join_help" to listOf("Paste the invite link.", "Vložte odkaz s pozvánkou.", "Vložte odkaz s pozvánkou."),
    "web_storage" to listOf(
        "Your browser keeps the group on this device and may delete it, for example when you clear website data. Keep the invite link: it brings the group back.",
        "Prohlížeč má skupinu uloženou v tomto zařízení a může ji smazat, například když vymažete data webů. Odkaz s pozvánkou si nechte: skupinu vrátí zpět.",
        "Prehliadač má skupinu uloženú v tomto zariadení a môže ju zmazať, napríklad keď vymažete údaje webov. Odkaz s pozvánkou si nechajte: skupinu vráti späť.",
    ),
    "web_updates" to listOf(
        "Changes by others arrive while this page is open.", "Změny od ostatních přicházejí, když je tato stránka otevřená.", "Zmeny od ostatných prichádzajú, keď je táto stránka otvorená.",
    ),
    "web_ios" to listOf(
        "On an iPhone or iPad: first add Sekera to the Home Screen (Share, Add to Home Screen), open it from there, and paste the invite link. The Home Screen app does not see groups that you joined in Safari.",
        "Na iPhonu a iPadu: nejdřív si Sekeru přidejte na plochu (Sdílet, Přidat na plochu), otevřete ji odtud a vložte odkaz s pozvánkou. Aplikace na ploše nevidí skupiny, ke kterým jste se přidali v Safari.",
        "Na iPhone a iPade: najprv si Sekeru pridajte na plochu (Zdieľať, Pridať na plochu), otvorte ju odtiaľ a vložte odkaz s pozvánkou. Aplikácia na ploche nevidí skupiny, ku ktorým ste sa pridali v Safari.",
    ),
    "web_ios_new" to listOf(
        "On an iPhone or iPad: first add Sekera to the Home Screen (Share, Add to Home Screen) and create the group there. The Home Screen app does not see groups from Safari.",
        "Na iPhonu a iPadu: nejdřív si Sekeru přidejte na plochu (Sdílet, Přidat na plochu) a skupinu založte tam. Aplikace na ploše nevidí skupiny ze Safari.",
        "Na iPhone a iPade: najprv si Sekeru pridajte na plochu (Zdieľať, Pridať na plochu) a skupinu založte tam. Aplikácia na ploche nevidí skupiny zo Safari.",
    ),
    "web_only_here" to listOf(
        "This group is only in this browser. If the browser deletes its data, the group is lost. Share it or save a backup, then you can get it back.",
        "Tato skupina je jen v tomto prohlížeči. Když prohlížeč smaže svá data, skupina se ztratí. Začněte ji sdílet nebo uložte zálohu, pak ji půjde vrátit.",
        "Táto skupina je len v tomto prehliadači. Keď prehliadač zmaže svoje údaje, skupina sa stratí. Začnite ju zdieľať alebo uložte zálohu, potom sa bude dať vrátiť.",
    ),
    "web_remove_only_copy" to listOf(
        "Nobody else has this group. Remove it with all its entries? Only a backup can bring it back.",
        "Tuto skupinu nemá nikdo jiný. Smazat ji i se všemi položkami? Vrátit ji může jen záloha.",
        "Túto skupinu nemá nikto iný. Zmazať ju aj so všetkými položkami? Vrátiť ju môže len záloha.",
    ),
    "web_restore_help" to listOf(
        "Adds the groups from a backup, also from one made in the Android app. Nothing in this browser is deleted.",
        "Přidá skupiny ze zálohy, i z té z aplikace pro Android. Nic v tomto prohlížeči se nesmaže.",
        "Pridá skupiny zo zálohy, aj z tej z aplikácie pre Android. Nič v tomto prehliadači sa nezmaže.",
    ),
    "web_password" to listOf("Password", "Heslo", "Heslo"),
    "web_file_password" to listOf("This backup has a password.", "Tato záloha má heslo.", "Táto záloha má heslo."),
    "web_downloaded" to listOf("The file is in your downloads.", "Soubor najdete ve stažených souborech.", "Súbor nájdete v stiahnutých súboroch."),
    "web_downloaded_send" to listOf(
        "The file is in your downloads. Now send it to the others.", "Soubor najdete ve stažených souborech. Teď ho pošlete ostatním.", "Súbor nájdete v stiahnutých súboroch. Teraz ho pošlite ostatným.",
    ),
    "web_file_unknown" to listOf("This is neither a backup nor an update file of Sekera.", "Toto není záloha ani soubor se změnami ze Sekery.", "Toto nie je záloha ani súbor so zmenami zo Sekery."),
    "web_open_update" to listOf("Open update file", "Otevřít soubor se změnami", "Otvoriť súbor so zmenami"),
    "web_open_update_help" to listOf("Did somebody send you such a file? Save it and open it here.", "Poslal vám někdo takový soubor? Uložte ho a otevřete tady.", "Poslal vám niekto taký súbor? Uložte ho a otvorte tu."),
    "web_elsewhere" to listOf("Sekera is open in another tab or window.", "Sekera je otevřená v jiné kartě nebo okně.", "Sekera je otvorená na inej karte alebo v inom okne."),
    "web_use_here" to listOf("Use it here", "Použít tady", "Použiť tu"),
    "web_no_storage" to listOf(
        "This browser does not let Sekera store anything. Private windows often do this.",
        "Tento prohlížeč nedovolí Sekeře nic uložit. V anonymních oknech je to běžné.",
        "Tento prehliadač nedovolí Sekere nič uložiť. V anonymných oknách je to bežné.",
    ),
    "web_not_saved" to listOf("This could not be saved. Reload the page and try again.", "Nepodařilo se to uložit. Načtěte stránku znovu a zkuste to ještě jednou.", "Nepodarilo sa to uložiť. Načítajte stránku znova a skúste to ešte raz."),
    "web_link_copied" to listOf("Invite link copied.", "Odkaz s pozvánkou zkopírován.", "Odkaz s pozvánkou skopírovaný."),
    "web_copied" to listOf("Text copied. Paste it into a message.", "Text zkopírován. Vložte ho do zprávy.", "Text skopírovaný. Vložte ho do správy."),
    "web_devices" to listOf("Phones and browsers in this group", "Telefony a prohlížeče v této skupině", "Telefóny a prehliadače v tejto skupine"),
    "web_this_browser" to listOf("%1\$s (this browser)", "%1\$s (tento prohlížeč)", "%1\$s (tento prehliadač)"),
    "web_no_camera" to listOf(
        "The camera cannot be used. Allow it in the browser, or paste the invite link.",
        "Fotoaparát nejde použít. Povolte ho v prohlížeči, nebo vložte odkaz s pozvánkou.",
        "Fotoaparát sa nedá použiť. Povoľte ho v prehliadači, alebo vložte odkaz s pozvánkou.",
    ),
    "web_lost_access" to listOf(
        "This browser no longer has access. You keep what you see here, but nothing new arrives. Ask a member for a new invite.",
        "Tento prohlížeč už nemá přístup. Co tu vidíte, vám zůstane, ale nic nového nepřijde. Požádejte někoho ze skupiny o novou pozvánku.",
        "Tento prehliadač už nemá prístup. Čo tu vidíte, vám zostane, ale nič nové nepríde. Požiadajte niekoho zo skupiny o novú pozvánku.",
    ),
    "web_new_version" to listOf("There is a new version of Sekera.", "Je tu nová verze Sekery.", "Je tu nová verzia Sekery."),
    "web_reload" to listOf("Reload", "Načíst znovu", "Načítať znova"),
    "web_notify" to listOf("Notify me while Sekera is open", "Upozorňovat, když je Sekera otevřená", "Upozorňovať, keď je Sekera otvorená"),
    "web_notify_help" to listOf(
        "Sekera may be minimised or in another tab. When it is closed, no notifications arrive.",
        "Sekera může být minimalizovaná nebo v jiné kartě. Když je zavřená, žádná upozornění nepřijdou.",
        "Sekera môže byť minimalizovaná alebo na inej karte. Keď je zatvorená, žiadne upozornenia neprídu.",
    ),
    "web_notify_android" to listOf(
        "Android soon pauses web apps in the background. For reliable notifications, install the Sekera app for Android.",
        "Android webové aplikace na pozadí brzy pozastaví. Pro spolehlivá upozornění si nainstalujte aplikaci Sekera pro Android.",
        "Android webové aplikácie na pozadí čoskoro pozastaví. Pre spoľahlivé upozornenia si nainštalujte aplikáciu Sekera pre Android.",
    ),
    "web_notify_blocked" to listOf(
        "The browser blocks notifications from Sekera. Allow them in the settings of the browser.",
        "Prohlížeč upozornění ze Sekery blokuje. Povolte je v nastavení prohlížeče.",
        "Prehliadač upozornenia zo Sekery blokuje. Povoľte ich v nastaveniach prehliadača.",
    ),
    "web_about" to listOf("About Sekera, and how to install it", "O Sekeře a jak ji nainstalovat", "O Sekere a ako ju nainštalovať"),
    "web_remove" to listOf("Remove from this browser", "Odebrat z tohoto prohlížeče", "Odobrať z tohto prehliadača"),
    "web_remove_question" to listOf(
        "Remove the group from this browser? The others keep it. You need the invite link to come back.",
        "Odebrat skupinu z tohoto prohlížeče? Ostatním zůstane. K návratu budete potřebovat odkaz s pozvánkou.",
        "Odobrať skupinu z tohto prehliadača? Ostatným zostane. Na návrat budete potrebovať odkaz s pozvánkou.",
    ),
)

object Texts {
    private val languages = listOf("en", "cs", "sk")
    val names = listOf("en" to "English", "cs" to "Čeština", "sk" to "Slovenčina")

    /** Empty means the language of the browser. */
    var chosen: String
        get() = runCatching { localStorage.getItem("language") }.getOrNull().orEmpty()
        set(value) { runCatching { localStorage.setItem("language", value) } }

    val language: String get() = chosen.takeIf { it in languages } ?: window.navigator.language.take(2).takeIf { it in languages } ?: "en"

    /** With the region, so that dates and numbers look as usual. */
    val locale: String get() = window.navigator.language.takeIf { it.startsWith(language) } ?: language

    private fun find(name: String): String? = when (language) {
        "cs" -> csTexts[name]
        "sk" -> skTexts[name]
        else -> null
    } ?: enTexts[name]

    fun get(name: String): String = webTexts[name]?.get(languages.indexOf(language)) ?: find(name) ?: name

    fun plural(name: String, count: Int): String {
        val rules = js("Intl.PluralRules")
        val locale = language
        val rule = js("new rules(locale)").select(count) as String
        return fill(find("$name#$rule") ?: get("$name#other"), listOf(count))
    }

    fun fill(text: String, values: List<Any>): String {
        var next = 0
        return Regex("%(?:(\\d)\\$)?[sd]|%%").replace(text) { found ->
            if (found.value == "%%") "%" else values[found.groupValues[1].toIntOrNull()?.minus(1) ?: next++].toString()
        }
    }
}

fun t(name: String, vararg values: Any): String = Texts.fill(Texts.get(name), values.toList())

private fun options(vararg values: Pair<String, Any>): dynamic {
    val options = js("({})")
    for ((key, value) in values) options[key] = value
    return options
}

/** "1 234,50 CZK". The digits go to the browser as text, so that nothing is rounded. */
fun display(amount: Long, currency: Currency): String {
    val locale = Texts.locale
    val options = options("minimumFractionDigits" to currency.decimals, "maximumFractionDigits" to currency.decimals)
    val text = formatAmount(amount, currency)
    return (js("new Intl.NumberFormat(locale, options)").format(text) as String) + "\u00A0" + currency.code
}

fun signed(amount: Long, currency: Currency): String = (if (amount > 0) "+" else "") + display(amount, currency)

private fun format(time: Long, options: dynamic): String {
    val locale = Texts.locale
    val date = Date(time.toDouble())
    return js("new Intl.DateTimeFormat(locale, options)").format(date) as String
}

fun displayDateTime(time: Long): String = format(time, options("dateStyle" to "medium", "timeStyle" to "short"))

fun displayDate(time: Long): String = format(time, options("dateStyle" to "medium"))

fun displayTime(time: Long): String = format(time, options("timeStyle" to "short"))

fun displayMonth(time: Long): String = format(time, options("month" to "long", "year" to "numeric")).replaceFirstChar { it.uppercase() }

/** "2026-12", in the time zone of this device. */
fun monthOf(time: Long): String = localDay(time).take(7)

fun currencyName(code: String): String {
    if (code == Currency.SAT) return "Satoshi (Bitcoin)"
    val locale = Texts.locale
    return runCatching { js("new Intl.DisplayNames([locale], { type: 'currency' })").of(code) as String }.getOrDefault(code)
}
