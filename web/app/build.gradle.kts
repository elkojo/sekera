import java.security.MessageDigest
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

/** The web app uses the same translations as the Android app. */
abstract class GenerateTexts : DefaultTask() {
    @get:InputFiles
    abstract val files: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val folder: DirectoryProperty

    private fun Element.all(tag: String) = getElementsByTagName(tag).let { list -> List(list.length) { list.item(it) as Element } }

    private fun plain(text: String) = Regex("""\\(.)""").replace(text) { if (it.groupValues[1] == "n") "\n" else it.groupValues[1] }

    private fun quoted(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\n", "\\n") + "\""

    @TaskAction
    fun generate() {
        val out = StringBuilder("package io.github.elkojo.sekera.web\n\n")
        for (file in files.files.sortedBy { it.path }) {
            val language = file.parentFile.name.removePrefix("values").removePrefix("-").ifEmpty { "en" }
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
            val texts = root.all("string").map { it.getAttribute("name") to it.textContent } +
                root.all("plurals").flatMap { p -> p.all("item").map { "${p.getAttribute("name")}#${it.getAttribute("quantity")}" to it.textContent } }
            out.append("internal val ${language}Texts: Map<String, String> = mapOf(\n")
            for ((name, text) in texts) out.append("    ${quoted(name)} to ${quoted(plain(text))},\n")
            out.append(")\n\n")
        }
        folder.get().file("AndroidTexts.kt").asFile.writeText(out.toString())
    }
}

val texts = tasks.register<GenerateTexts>("generateTexts") {
    files.from(listOf("values", "values-cs", "values-sk").map { rootProject.file("android/src/main/res/$it/strings.xml") })
    folder = layout.buildDirectory.dir("generated/texts")
}

kotlin {
    js {
        useEsModules()
        browser { commonWebpackConfig { outputFileName = "app.js" } }
        binaries.executable()
    }

    sourceSets {
        jsMain {
            kotlin.srcDir(texts)
            dependencies {
                implementation(project(":shared"))
                implementation(libs.serialization.json)
                implementation(npm("qr", libs.versions.qr.get()))
            }
        }
    }
}

/** Everything that goes online: the invite page, and the web app in the folder "app". */
tasks.register<Sync>("site") {
    val app = tasks.named("jsBrowserDistribution")
    dependsOn(app)
    from(rootProject.file("web/invite"))
    from(layout.buildDirectory.dir("dist/js/productionExecutable")) {
        into("app")
        exclude("*.map", "*.LICENSE.txt")
    }
    into(layout.buildDirectory.dir("site"))
    val modules = rootProject.layout.buildDirectory.dir("js/node_modules")
    doLast {
        // A new version of any file gives the offline copy a new name, so that browsers fetch all of them again.
        val folder = destinationDir.resolve("app")
        // The libraries inside app.js ask for their licence to be included.
        val libraries = listOf("nostr-tools/LICENSE", "@noble/curves/LICENSE", "@noble/hashes/LICENSE", "@noble/ciphers/LICENSE", "@scure/base/LICENSE", "qr/LICENSE-MIT")
        folder.resolve("licenses.txt").writeText(
            "Sekera: GPL-3.0, https://github.com/elkojo/sekera\n\n" +
                "Kotlin, kotlinx.coroutines, kotlinx.serialization, Material icons: Apache License 2.0, https://www.apache.org/licenses/LICENSE-2.0\n\n" +
                libraries.joinToString("\n") { "== ${it.substringBeforeLast('/')}\n\n" + modules.get().file(it).asFile.readText() },
        )
        fun MessageDigest.short() = digest().take(8).joinToString("") { "%02x".format(it) }
        // Browsers keep files for a while. With its version in the address, a new page never gets an old style or script.
        val home = destinationDir.resolve("index.html")
        for (name in listOf("home.css", "home.js")) {
            val version = MessageDigest.getInstance("SHA-256").apply { update(destinationDir.resolve(name).readBytes()) }.short()
            home.writeText(home.readText().replace("\"$name\"", "\"$name?$version\""))
        }
        val digest = MessageDigest.getInstance("SHA-256")
        folder.walk().filter { it.isFile }.sortedBy { it.path }.forEach { digest.update(it.readBytes()) }
        val worker = folder.resolve("sw.js")
        worker.writeText(worker.readText().replace("VERSION", digest.short()))
    }
}
