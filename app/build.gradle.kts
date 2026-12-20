plugins {
    id("com.android.application")
}

android {
    namespace = "app.tvbrowser"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "app.tvbrowser"
        minSdk = 23
        targetSdk = 34
        versionCode = 3
        versionName = "0.2.0"
    }

    signingConfigs {
        // Public debug key checked in on purpose: every CI build is signed with the same key
        // so a newer APK can be installed over an older one without uninstalling first.
        create("tvDebug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("tvDebug")
        }
        release {
            isMinifyEnabled = false
            isDebuggable = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
}
