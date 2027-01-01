plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    explicitApi()
    jvmToolchain(21)
    jvm() // used by the Android app
    js { // used by the web app
        useEsModules()
        nodejs { testTask { useMocha { timeout = "180s" } } }
    }

    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":core"))
            api(libs.coroutines)
            implementation(libs.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
        jsMain.dependencies {
            implementation(npm("nostr-tools", libs.versions.nostr.tools.get()))
            implementation(npm("@noble/curves", libs.versions.noble.get()))
            implementation(npm("@noble/hashes", libs.versions.noble.get()))
        }
        jvmMain.dependencies {
            implementation(libs.quartz)
            implementation(libs.okhttp)
        }
    }
}
