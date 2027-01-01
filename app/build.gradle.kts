import java.time.Duration
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "app.dailylife"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.dailylife"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "0.12.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Release signing comes from environment variables, so no key ever lives in the repo.
    // Without all four set, the release build is simply left unsigned.
    val signingEnv = listOf("KEYSTORE_PATH", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
        .associateWith { System.getenv(it) }
    val canSign = signingEnv.values.all { !it.isNullOrBlank() }

    signingConfigs {
        // Only for "Daily Life Test". This key is public on purpose; the real app is never signed with it.
        create("trial") {
            storeFile = file("test-app.keystore")
            storePassword = "dailylifetest"
            keyAlias = "test"
            keyPassword = "dailylifetest"
        }
        if (canSign) {
            create("release") {
                storeFile = file(signingEnv.getValue("KEYSTORE_PATH")!!)
                storePassword = signingEnv.getValue("KEYSTORE_PASSWORD")
                keyAlias = signingEnv.getValue("KEY_ALIAS")
                keyPassword = signingEnv.getValue("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (canSign) signingConfig = signingConfigs.getByName("release")
        }
        // "Daily Life Test": the same code as the release, installed next to the real app with data of its own.
        create("trial") {
            initWith(getByName("release"))
            applicationIdSuffix = ".test"
            versionNameSuffix = "-all15"
            signingConfig = signingConfigs.getByName("trial")
            matchingFallbacks += "release"
        }
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    // Exported Room schemas feed the migration test (debug builds only, never release).
    sourceSets {
        getByName("debug").assets.srcDir("$projectDir/schemas")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.navigation.compose)
    implementation(libs.appcompat)
    implementation(libs.core)
    implementation(libs.glance.appwidget)
    implementation(libs.metrics.performance)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)

    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    // The names of EGL, which Robolectric leaves out: the view with the 3D body needs them to exist.
    testImplementation(libs.khronos.opengl)
    testImplementation(libs.room.testing)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

// A test that hangs fails the build instead of holding it for hours, and a failure shows its whole cause in the log.
tasks.withType<Test>().configureEach {
    timeout.set(Duration.ofMinutes(20))
    testLogging { exceptionFormat = TestExceptionFormat.FULL }
}
