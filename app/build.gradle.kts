plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kover)
}

/** The key of the published app, which only its releases use. */
val publishedKey: String? = providers.environmentVariable("SIGNING_KEY_FILE").orNull

android {
    namespace = "com.dadplayer"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.dadplayer"
        minSdk = 31
        targetSdk = 37
        versionCode = 31
        versionName = "1.0.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    signingConfigs {
        if (publishedKey != null) {
            create("published") {
                storeFile = file(publishedKey)
                storePassword = providers.environmentVariable("SIGNING_KEY_PASSWORD").get()
                keyAlias = "dadplayer"
                keyPassword = storePassword
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("published") ?: signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true }
    androidResources { generateLocaleConfig = true }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.maxParallelForks = 4 }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val ktlint: Configuration by configurations.creating

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.media3.exoplayer)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.coil.compose)
    implementation(libs.palette)
    implementation(libs.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.json)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.media3.test)
    ktlint(libs.ktlint) {
        attributes { attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL)) }
    }
}

kover {
    reports {
        filters {
            excludes {
                annotatedBy("androidx.compose.runtime.Composable")
                classes("com.dadplayer.MainActivity*", "com.dadplayer.ui.design.*", "com.dadplayer.ui.*Kt", "com.dadplayer.ui.*Kt$*")
                classes("*_Impl", "*_Impl$*", "*$\$serializer", "*.BuildConfig")
            }
        }
        verify {
            rule("Everything but the views is tested") { minBound(98) }
        }
    }
}

fun registerKtlint(name: String, about: String, vararg options: String) = tasks.register<JavaExec>(name) {
    group = "verification"
    description = about
    classpath = ktlint
    mainClass = "com.pinterest.ktlint.Main"
    args(*options, "src/**/*.kt", "*.kts")
}

registerKtlint("ktlint", "Checks the code style.")
registerKtlint("ktlintFormat", "Fixes the code style.", "--format")
