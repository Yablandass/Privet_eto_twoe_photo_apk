plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "app.planner"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.planner"
        minSdk = 26
        targetSdk = 34
        versionCode = 26
        versionName = "0.20.0"
        // Оставляем только русский: меньше вес
        resourceConfigurations += listOf("ru")
    }

    // Постоянный ключ подписи: благодаря ему новые версии ставятся поверх старой без потери данных.
    // Ключ лежит в проекте, потому что приложение личное и ставится вручную, не через магазин.
    signingConfigs {
        create("planner") {
            storeFile = file("planner.keystore")
            storePassword = "planner123"
            keyAlias = "planner"
            keyPassword = "planner123"
        }
    }

    buildTypes {
        release {
            // Сжатие кода и ресурсов — главный способ сделать APK лёгким
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("planner")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    // Проверка стиля (lint) не должна останавливать сборку APK
    lint { checkReleaseBuilds = false; abortOnError = false }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.navigation:navigation-compose:2.8.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
}
