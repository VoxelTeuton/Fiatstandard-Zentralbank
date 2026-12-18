plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val uiPerformanceTest = providers.gradleProperty("uiPerformanceTest").orNull == "true"

android {
    if (providers.gradleProperty("geraetetest").orNull == "true") {
        sourceSets.getByName("debug").res.srcDir("src/geraetetest/res")
    }
    sourceSets.getByName("test").kotlin.srcDir(rootProject.file("testdaten/kotlin"))
    sourceSets.getByName("androidTest").kotlin.srcDir(rootProject.file("testdaten/kotlin"))
    namespace = "de.teutonstudio.zentralbank"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "de.teutonstudio.zentralbank"
        minSdk = 33
        targetSdk = 33
        versionCode = 7
        versionName = "3.2.0-mk3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            // UI-Lasttests dürfen neben einer anders signierten Installation laufen.
            if (providers.gradleProperty("geraetetest").orNull == "true") {
                applicationIdSuffix = ".mk3test"
            } else if (providers.gradleProperty("uiLasttest").orNull == "true") {
                applicationIdSuffix = ".uitest"
            }
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        if (uiPerformanceTest) {
            create("lasttest") {
                initWith(getByName("release"))
                isDebuggable = false
                isJniDebuggable = false
                signingConfig = signingConfigs.getByName("debug")
                applicationIdSuffix = ".uitest"
                matchingFallbacks += "release"
            }
        }
    }
    if (uiPerformanceTest) testBuildType = "lasttest"
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:application"))
    implementation(project(":adapters:persistence-room"))
    implementation(project(":adapters:protocol-json"))
    implementation(project(":adapters:network-game"))
    implementation(libs.material)
    implementation(libs.sceneview)
    implementation(libs.filament.android)
    implementation(libs.filament.gltfio)
    implementation(libs.filament.utils)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.viewbinding)
    implementation(libs.androidx.foundation.layout)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.ui)
    implementation(libs.grid)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation.layout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.vico.compose)
    implementation(libs.vico.compose.m2)
    implementation(libs.vico.compose.m3)
    implementation(libs.vico.views)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
    if (uiPerformanceTest) add("lasttestImplementation", libs.androidx.compose.ui.test.manifest)
}

// Die Integritätsprüfungen lesen die ausgelieferten Dateien direkt.
// Deshalb müssen auch reine Änderungen am Regelwerk die Prüfung erneut auslösen.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    inputs.files("src/main/res/raw/handbuch.pdf", "src/main/res/raw/handbuch_abschnitte.json")
}

// Nur Laufzeitmodelle ausliefern; Blender, Vorschauen und Rohstoff-Icons bleiben im Quellarchiv.
abstract class SpielbrettAssetsTask : Sync() {
    @get:org.gradle.api.tasks.OutputDirectory
    abstract val ausgabe: DirectoryProperty
}
val spielbrettAssets = tasks.register<SpielbrettAssetsTask>("spielbrettAssets") {
    from(rootProject.file("assets/3d/spielbrett/glb")) {
        include("*.glb")
        into("spielbrett")
    }
    ausgabe.set(layout.buildDirectory.dir("generated/spielbrettAssets"))
    into(ausgabe)
}
androidComponents.onVariants { variant ->
    checkNotNull(variant.sources.assets) { "Android-Assets fehlen für ${variant.name}" }
        .addGeneratedSourceDirectory(spielbrettAssets) { it.ausgabe }
}

// Offline-Export für Blender. Der Test-Classpath enthält den Gleisbau des Spiels.
tasks.register<JavaExec>("kuestenlandSzene") {
    classpath = tasks.named<Test>("testDebugUnitTest").get().classpath
    mainClass.set("de.teutonstudio.zentralbank.spielbrett.KuestenlandKt")
    val szene = layout.buildDirectory.file("kuestenland.json").get().asFile
    outputs.file(szene)
    args(szene)
}
