plugins {
    id("com.android.application") version "9.5.3"
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0"
}

val closedBeta = providers.gradleProperty("closedBeta").orNull == "true"

android {
    namespace = "net.maxritter.paperquiet"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    bundle.language.enableSplit = false
    defaultConfig {
        applicationId = "net.maxritter.paperquiet"
        minSdk = 35
        targetSdk = 37
        versionCode = 18
        buildConfigField("boolean", "FREE_BETA", "false")
        versionName = "0.7.1"
        buildConfigField("String", "EDITION", "\"personal\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    buildTypes {
        // Debug-signed personal build for local device installation.
        // Distribution to other people requires an independent release signing identity.
        create("personal") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        create("sandbox") {
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
            applicationIdSuffix = ".sandbox"
            buildConfigField("String", "EDITION", "\"sandbox\"")
        }
        create("website") {
            initWith(getByName("release"))
            matchingFallbacks += "release"
            applicationIdSuffix = ".direct"
            buildConfigField("boolean", "FREE_BETA", "true")
            buildConfigField("String", "EDITION", "\"website\"")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    buildTypes.create("play") {
        initWith(buildTypes.getByName("website"))
        buildConfigField("String", "EDITION", "\"play\"")
    }
    buildTypes.getByName("play").buildConfigField("boolean", "FREE_BETA", closedBeta.toString())
    // Free distributions must not ship checkout destinations or the Play billing client.
    sourceSets.getByName("website").assets.setSrcDirs(emptyList<String>())
    if (closedBeta) {
        sourceSets.getByName("play").apply {
            java.setSrcDirs(emptyList<String>())
            kotlin.setSrcDirs(listOf("src/nonPlay/java"))
            assets.setSrcDirs(emptyList<String>())
        }
    }
    buildTypes.filter { it.name != "play" }.forEach {
        sourceSets.getByName(it.name).kotlin.srcDir("src/nonPlay/java")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

androidComponents.onVariants(androidComponents.selector().withBuildType("play")) { variant ->
    val baseCode = android.defaultConfig.versionCode ?: 1
    val baseName = android.defaultConfig.versionName ?: "0.0.0"
    variant.outputs.forEach {
        it.versionCode.set(baseCode + if (closedBeta) 1 else 2)
        it.versionName.set(if (closedBeta) "$baseName-beta" else baseName)
    }
}

dependencies {
    if (!closedBeta) "playImplementation"("com.android.billingclient:billing:9.2.1")
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("com.squareup.okhttp3:okhttp:5.5.1")
    testImplementation("junit:junit:4.13.2")
}
