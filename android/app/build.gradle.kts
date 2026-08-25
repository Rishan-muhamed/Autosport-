import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
}

fun String.asBuildConfigString(): String = "\"" + replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val shopifyDomain = providers.gradleProperty("SHOPIFY_DOMAIN")
    .orElse(providers.environmentVariable("SHOPIFY_DOMAIN"))
    .orElse("zucrmy-sr.myshopify.com")
val shopifyApiVersion = providers.gradleProperty("SHOPIFY_API_VERSION")
    .orElse(providers.environmentVariable("SHOPIFY_API_VERSION"))
    .orElse("2026-07")
val shopifyStorefrontToken = providers.gradleProperty("SHOPIFY_STOREFRONT_TOKEN")
    .orElse(providers.environmentVariable("SHOPIFY_STOREFRONT_TOKEN"))
    .orElse("")

android {
    namespace = "com.autosportscarcare.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.autosportscarcare.app"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        buildConfigField("String", "SHOPIFY_DOMAIN", shopifyDomain.get().asBuildConfigString())
        buildConfigField("String", "SHOPIFY_API_VERSION", shopifyApiVersion.get().asBuildConfigString())
        buildConfigField("String", "SHOPIFY_STOREFRONT_TOKEN", shopifyStorefrontToken.get().asBuildConfigString())
    }

    buildFeatures {
        compose = true
        buildConfig = true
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

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.ktx)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.coroutines.android)
    implementation(libs.retrofit)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.shopify.checkout)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.mockwebserver)
}
