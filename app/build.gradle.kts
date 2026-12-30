plugins {
    id("com.android.application") version "8.10.1"
    id("org.jetbrains.kotlin.android") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
}

android {
    namespace = "dev.terra.code"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.terra.code"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.3.0"
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
    }
    // Compress the inference libraries for distribution. Android extracts
    // only the matching ABI at install time, including on 16 KiB devices.
    packaging { jniLibs.useLegacyPackaging = true }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.0")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.window:window:1.3.0")
    implementation("com.google.mlkit:genai-prompt:1.0.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.16.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

// ./gradlew -PuiTests :app:testDebugUnitTest also exercises Android views,
// storage providers and the overlay with Robolectric. No device is required.
if (providers.gradleProperty("uiTests").isPresent) {
    val androidJars = providers.gradleProperty("robolectricJars").orNull
    android {
        sourceSets.getByName("test").java.srcDir("src/uiTest/java")
        testOptions.unitTests.isIncludeAndroidResources = true
        testOptions.unitTests.all {
            it.maxHeapSize = "1200m"
            it.systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
            if (androidJars != null) it.systemProperty("robolectric.dependency.dir", androidJars)
        }
    }
    dependencies {
        testImplementation("androidx.compose.ui:ui-test-junit4")
        testImplementation("org.robolectric:robolectric:4.14.1")
        debugImplementation("androidx.compose.ui:ui-test-manifest")
    }
}
