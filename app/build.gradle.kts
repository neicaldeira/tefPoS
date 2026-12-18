plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "br.com.varejoforte.tefpos"
    compileSdk = 35

    defaultConfig {
        // VF Smart (antes tefPoS), de varejoforte.com.br, CNPJ 42.282.859/0001-89 (Nei, 2026-12-18).
        applicationId = "br.com.varejoforte.vfsmart"
        // Smart POS antigos ainda rodam Android 5.1/7; confirmar por modelo na etapa 6.
        minSdk = 22
        targetSdk = 34 // 35 obriga edge-to-edge; as maquininhas rodam Android bem mais antigo
        versionCode = 2
        versionName = "0.2.0"
        // Endereço sugerido na ativação (o QR do ERP traz o certo).
        buildConfigField("String", "DESENVOLVEDOR", "\"varejoforte.com.br\"")
        buildConfigField("String", "CNPJ_DESENVOLVEDOR", "\"42282859000189\"")
        buildConfigField("String", "API_PADRAO", "\"https://erp.varejoforte.com.br/api/pos/v1\"")
    }

    // Um APK por credenciadora: cada uma publica o app na loja dela (docs/CREDENCIADORAS.md).
    flavorDimensions += "credenciadora"
    productFlavors {
        create("simulador") {
            dimension = "credenciadora"
            applicationIdSuffix = ".simulador"
            versionNameSuffix = "-simulador"
            buildConfigField("String", "CREDENCIADORA", "\"simulador\"")
        }
    }

    // APK com o nome do app: VF-Smart-simulador-0.2.0.apk
    base.archivesName.set("VF-Smart")

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources.excludes += setOf("META-INF/AL2.0", "META-INF/LGPL2.1", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(project(":core:domain"))
    "simuladorImplementation"(project(":acquirer:simulator"))

    implementation(libs.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.work.runtime)

    implementation(libs.zxing.embedded) { isTransitive = false }
    implementation(libs.zxing.core)
}
