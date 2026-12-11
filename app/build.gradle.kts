import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

fun loadProps(path: String) = Properties().apply {
    val f = rootProject.file(path)
    if (f.exists()) f.inputStream().use { load(it) }
}

// Angaben der privaten Ausgabe (App-Kennung, Name). Nicht Teil des öffentlichen Quellcodes;
// fehlt die Datei, werden neutrale Werte verwendet.
val privateFlavor = loadProps("private-flavor.properties")

// Signaturschlüssel liegen außerhalb des Quellcodes im Ordner "Signaturschluessel" (siehe README).
val signingProps = loadProps("Signaturschluessel/signing.properties")

android {
    namespace = "app.treeviewer"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "2.0.0"
        // Nur die 11 Sprachen der App mitliefern (auch für Texte der Bibliotheken)
        resourceConfigurations += listOf("de", "en", "zh-rCN", "hi", "es", "fr", "ar", "bn", "pt", "ru", "ur")
    }

    signingConfigs {
        listOf("privat", "github").forEach { name ->
            val store = signingProps.getProperty("$name.storeFile")
            if (store != null) {
                create(name) {
                    storeFile = rootProject.file("Signaturschluessel/$store")
                    storePassword = signingProps.getProperty("$name.storePassword")
                    keyAlias = signingProps.getProperty("$name.keyAlias")
                    keyPassword = signingProps.getProperty("$name.keyPassword")
                }
            }
        }
    }

    flavorDimensions += "edition"
    productFlavors {
        create("privat") {
            dimension = "edition"
            applicationId = privateFlavor.getProperty("applicationId", "app.treeviewer.de")
            resValue("string", "app_name", privateFlavor.getProperty("appName", "TreeViewer"))
            buildConfigField("String", "DEFAULT_LANGUAGE", "\"de\"")
            buildConfigField("boolean", "LANGUAGE_PICKER_ON_FIRST_START", "false")
            signingConfig = signingConfigs.findByName("privat") ?: signingConfigs.getByName("debug")
        }
        create("github") {
            dimension = "edition"
            applicationId = "app.treeviewer"
            resValue("string", "app_name", "TreeViewer")
            buildConfigField("String", "DEFAULT_LANGUAGE", "\"en\"")
            buildConfigField("boolean", "LANGUAGE_PICKER_ON_FIRST_START", "true")
            signingConfig = signingConfigs.findByName("github") ?: signingConfigs.getByName("debug")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { viewBinding = false; buildConfig = true; resValues = true }
    testOptions { unitTests.isIncludeAndroidResources = true }
    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}

// Robolectric ohne Netz: die Android-Laufzeit-Jars werden einmalig über Gradle geladen.
val robolectricJars by configurations.creating
dependencies {
    robolectricJars("org.robolectric:android-all-instrumented:14-robolectric-10818077-i7")
    robolectricJars("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
}
val copyRobolectricJars by tasks.registering(Copy::class) {
    from(robolectricJars)
    into(layout.buildDirectory.dir("robolectric-jars"))
}
tasks.withType<Test>().configureEach {
    dependsOn(copyRobolectricJars)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric-jars").get().asFile.absolutePath)
}
