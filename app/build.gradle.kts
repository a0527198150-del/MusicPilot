plugins { id("com.android.application") }

// מפתח החתימה מגיע רק ממשתני סביבה (ב-GitHub: Secrets). בלעדיו נבנית גרסת בדיקה חתומה במפתח זמני.
val keyFile: String? = System.getenv("MP_KEYSTORE")

android {
    namespace = "com.musicpilot.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.musicpilot.app"
        minSdk = 21
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (keyFile != null) create("release") {
            storeFile = file(keyFile)
            storePassword = System.getenv("MP_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("MP_KEY_ALIAS") ?: "musicpilot"
            keyPassword = System.getenv("MP_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (keyFile != null) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging { resources.excludes += setOf("META-INF/*.version", "META-INF/com/android/build/**") }

    lint {
        // הממשק נבנה בקוד, ולכן אזהרות על פריסות XML אינן רלוונטיות
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("file.encoding", "UTF-8")
            it.maxHeapSize = "2g"
            it.testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
            System.getenv("MP_SHOTS")?.let { d -> it.systemProperty("shots", d) }
        }
    }
}

// לאפליקציה עצמה אין אף ספרייה חיצונית
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
}
