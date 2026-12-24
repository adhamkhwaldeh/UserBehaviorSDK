import org.gradle.plugins.signing.Sign
import org.jetbrains.dokka.gradle.DokkaTaskPartial
import java.net.URI

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.dokka)
    alias(libs.plugins.parcelize)
    alias(libs.plugins.kotlin.kapt)
    id("maven-publish")
}
// THIS IS THE MOST IMPORTANT PART FOR THIS ERROR
// Or your intended release version, e.g., "0.1.2"
group = "io.github.adhamkhwaldeh"
version = "1.0.7"

android {
    namespace = "com.kerberos.livetrackingsdk"
    compileSdk =
        libs.versions.compileSdk
            .get()
            .toInt()
    buildToolsVersion = libs.versions.buildTools.get()

    defaultConfig {
        minSdk =
            libs.versions.minSdk
                .get()
                .toInt()
        version = "1.0.7"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    java {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(17))
        }
    }

    buildFeatures {
        aidl = true // Ensure this is true or remove the line (as true is default)
        dataBinding = true
        resValues = true
        buildConfig = true
        viewBinding = true
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    implementation(libs.play.services.location)
    implementation(libs.play.services.maps)
    implementation(libs.timber)

    implementation(libs.androidx.datastore.preferences) // Or the latest version
    implementation(libs.androidx.lifecycle.runtime.ktx) // Often used with DataStore for coroutine scopes

//    api("com.github.adhamkhwaldeh.WeatherSdk:CommonSDK:1.0.9")
    api(libs.commonsdk)
}

afterEvaluate {
    publishing {
        publications {
            create<MavenPublication>("release") {
                from(components["release"])
                groupId = "com.sons.jawad"
                artifactId = "livetrackingsdk"
                version = "1.0.0"
            }
        }
    }
}

dokka {
    moduleName.set("mainlibrary")
}
