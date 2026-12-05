import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.example.bskymd3e"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.example.bskymd3e"
        minSdk = 30
        targetSdk = 37
        val runNum = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = runNum
        versionName = "1.0.$runNum"
    }

    signingConfigs {
        create("release") {
            storeFile = file(System.getProperty("user.home") + "/.android/release.keystore")
            storePassword = "android"
            keyAlias = "bskykey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

val generateManifest = tasks.register("generateManifest") {
    doLast {
        val f = file("src/main/AndroidManifest.xml")
        f.parentFile.mkdirs()
        f.writeText(
            listOf(
                """<?xml version="1.0" encoding="utf-8"?>""",
                listOf("<manifest xmlns:android=\"http://schemas.android.", "com/apk/res/android\">").joinToString(""),

                """    <uses-permission android:name="android.permission.INTERNET" />""",
                """    <application""",
                """        android:allowBackup="true"""",
                """        android:label="Bsky MD3E"""",
                """        android:supportsRtl="true"""",
                """        android:enableOnBackInvokedCallback="true"""",
                """        android:theme="@android:style/Theme.Material.NoActionBar">""",
                """        <activity""",
                """            android:name=".MainActivity"""",
                """            android:exported="true"""",
                """            android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|density|uiMode|fontScale|keyboard|keyboardHidden"""",
                """            android:windowSoftInputMode="adjustResize">""",
                """            <intent-filter>""",
                """                <action android:name="android.intent.action.MAIN" />""",
                """                <category android:name="android.intent.category.LAUNCHER" />""",
                """            </intent-filter>""",
                """        </activity>""",
                """    </application>""",
                """</manifest>"""
            ).joinToString("\n")
        )
    }
}


tasks.matching { it.name == "preBuild" }.configureEach {
    dependsOn(generateManifest)
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.0")
    implementation("androidx.compose.ui:ui:1.13.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("io.ktor:ktor-client-android:3.6.1")
    implementation("io.ktor:ktor-client-content-negotiation:3.6.1")
    implementation("io.ktor:ktor-serialization-kotlinx-json:3.6.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("io.coil-kt.coil3:coil-compose:3.4.0")
    implementation("io.coil-kt.coil3:coil-network-ktor3:3.4.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
}
