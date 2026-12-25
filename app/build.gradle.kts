plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "br.com.guerreiroai.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "br.com.guerreiroai.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 43
        versionName = "1.0.15"
    }

    buildFeatures {
        compose = true
    }

    signingConfigs {
        // Assinatura fixa: sem ela, cada compilação no GitHub gera uma chave
        // diferente e o Android recusa atualizar por cima da versão anterior.
        create("guerreiro") {
            storeFile = file("../guerreiro.keystore")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: error("Defina KEYSTORE_PASSWORD para assinar o APK")
            keyAlias = "guerreiro"
            keyPassword = System.getenv("KEYSTORE_PASSWORD") ?: error("Defina KEYSTORE_PASSWORD para assinar o APK")
        }
    }

    buildTypes {
        // Encolhe o APK removendo código e recursos não usados (ex.: ícones).
        debug {
            signingConfig = signingConfigs.getByName("guerreiro")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        release {
            signingConfig = signingConfigs.getByName("guerreiro")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.03.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.activity:activity-compose:1.12.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Renderiza o GIF animado do Guerreiro enquanto uma tarefa está em execução.
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
