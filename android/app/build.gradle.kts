import java.util.Properties

plugins {
    id("com.android.application")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

// Nur für Google Play gesetzt. Zeigt auf eine Datei außerhalb des Projekts mit Pfad und Passwort des Upload-Schlüssels.
val playKey = System.getenv("PLAY_KEY_FILE")?.let { path -> Properties().apply { file(path).inputStream().use(::load) } }

android {
    namespace = "de.igeloo.sound"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        // Nie ändern, sonst gehen bei Updates alle Daten verloren.
        applicationId = "de.igeloo.sound"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = maxOf(26, flutter.minSdkVersion)
        targetSdk = flutter.targetSdkVersion
        // Uses the version code from pubspec.yaml. When using split APKs, 1000 * ABI_VERSION
        // is added automatically by Flutter. (https://developer.android.com/studio/build/configure-apk-splits#configure-APK-versions)
        // You can force using the value of versionCode by specifying the `-P force-version-code-ignoring-abi=true`
        // flag during build.
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    playKey?.let { key ->
        signingConfigs.create("play") {
            storeFile = file(key.getProperty("storeFile"))
            storePassword = key.getProperty("storePassword")
            keyAlias = key.getProperty("keyAlias")
            keyPassword = key.getProperty("storePassword")
        }
    }

    buildTypes {
        release {
            // Ohne eigenen Schlüssel unterschreibt der Debug-Schlüssel des PCs.
            signingConfig = signingConfigs.getByName(if (playKey != null) "play" else "debug")
            // Kein R8: Die Bluetooth-Verbindung hängt an Reflection und Feld-Layouts.
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}

android.testOptions.unitTests.isIncludeAndroidResources = true
// Die Tests mit Android 16 brauchen Java 21.
System.getenv("TEST_JAVA")?.let { java -> tasks.withType<Test>().configureEach { executable = java } }

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("org.robolectric:robolectric:4.16")
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

flutter {
    source = "../.."
}
