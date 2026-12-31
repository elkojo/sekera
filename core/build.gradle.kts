plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    explicitApi()
    jvmToolchain(21)
    jvm() // used by the Android app
    js { nodejs() } // used by the web app

    sourceSets {
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}
