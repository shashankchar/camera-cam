plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.almalence.opencam"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.almalence.opencam"
        minSdk = 16
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        debug {
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
        }
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("../debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("../AndroidManifest.xml")
            java.setSrcDirs(listOf("../src"))
            res.setSrcDirs(listOf("../res"))
            assets.setSrcDirs(listOf("../assets"))
            jniLibs.setSrcDirs(listOf("../libs"))
        }
    }
}

dependencies {
    implementation("com.android.support:support-v4:28.0.0")
    implementation("com.android.support:support-annotations:28.0.0")
    implementation(files("../libs/openiab-0.9.8.6.jar"))
    implementation(files("../libs/androidexiv2.jar"))
    implementation(files("../libs/xzing-2.1/core.jar"))
}
