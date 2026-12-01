plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.bolaodosvei.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.bolaodosvei.app"
        minSdk = 24
        targetSdk = 36
        // O workflow de release passa a versão a partir da tag vX.Y.Z; no build local fica 1 / 1.0.0.
        versionCode = project.findProperty("appVersionCode")?.toString()?.toInt() ?: 1
        versionName = project.findProperty("appVersionName")?.toString() ?: "1.0.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            // Assinado só quando o workflow de release fornece a chave (segredos do GitHub).
            // Sem ela, o release sai sem assinatura, como antes.
            System.getenv("BOLAO_KEYSTORE_PATH")?.let { keystore ->
                signingConfig = signingConfigs.create("release") {
                    storeFile = file(keystore)
                    storePassword = System.getenv("BOLAO_KEYSTORE_PASSWORD")
                    keyAlias = System.getenv("BOLAO_KEY_ALIAS")
                    keyPassword = System.getenv("BOLAO_KEY_PASSWORD")
                }
            }
            // R8 tira código e recursos que o app não usa (material-icons-extended sozinho tem milhares de ícones).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")

    testImplementation("junit:junit:4.13.2")
}
