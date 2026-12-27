plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.gudocoach.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.gudocoach.app"
        // 색감을 촬영 화면에 바로 입히는 기능이 Android 12부터 있다.
        minSdk = 31
        targetSdk = 36
        versionCode = 2
        versionName = "0.2"
        // 요즘 안드로이드 폰은 모두 arm64다. 다른 기기용 파일을 빼서 설치 파일을 줄인다.
        ndk { abiFilters += "arm64-v8a" }
    }
    // keystore/debug.keystore 파일이 있으면 그 열쇠로 서명한다. 같은 열쇠로 빌드해야 새 버전을 덮어 설치할 수 있다.
    // 이 파일은 저장소에 올리지 않는다. 없으면 빌드하는 컴퓨터의 기본 디버그 열쇠를 쓴다.
    val projectKeystore = rootProject.file("keystore/debug.keystore")
    if (projectKeystore.exists()) {
        signingConfigs {
            getByName("debug") {
                storeFile = projectKeystore
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        // 설치 파일 안에서 코드와 라이브러리를 압축해 내려받는 크기를 줄인다.
        dex.useLegacyPackaging = true
        jniLibs.useLegacyPackaging = true
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/INDEX.LIST", "META-INF/DEPENDENCIES", "META-INF/*.kotlin_module")
    }
    testOptions { unitTests.isReturnDefaultValues = true }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.runtime:runtime-livedata")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")

    implementation("androidx.camera:camera-camera2:1.5.3")
    implementation("androidx.camera:camera-lifecycle:1.5.3")
    implementation("androidx.camera:camera-view:1.5.3")
    implementation("androidx.camera:camera-mlkit-vision:1.5.3")
    implementation("com.google.mlkit:face-detection:16.1.7")
    implementation("com.google.mlkit:object-detection:17.0.2")

    implementation("androidx.exifinterface:exifinterface:1.4.2")

    implementation("com.anthropic:anthropic-java:3.27.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
