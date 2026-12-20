plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "pt.ipt.tpsi.quizarena"
    compileSdk = 35

    defaultConfig {
        applicationId = "pt.ipt.tpsi.quizarena"
        // Justificação no README.md (secção "minSdk").
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        // Endereços oficiais do servidor (enunciado, secção 2.1). Único sítio onde são definidos.
        // Com quizArena.secureTransport=true (gradle.properties) a app usa https/wss e a
        // configuração de rede estrita, sem qualquer exceção para texto claro.
        // Ver docs/SEGURANCA-REDE.md: fica a false até o servidor confirmar suporte de TLS.
        val secureTransport = providers.gradleProperty("quizArena.secureTransport")
            .orNull?.toBoolean() ?: false
        val httpScheme = if (secureTransport) "https" else "http"
        val wsScheme = if (secureTransport) "wss" else "ws"
        val serverHost = "quiz-arena.pmonteiro.ovh"
        buildConfigField("String", "API_BASE_URL", "\"$httpScheme://$serverHost/api/\"")
        buildConfigField("String", "WS_PLAYER_URL", "\"$wsScheme://$serverHost/ws/player\"")
        buildConfigField("boolean", "SECURE_TRANSPORT", secureTransport.toString())
        manifestPlaceholders["networkSecurityConfig"] =
            if (secureTransport) "@xml/network_security_config_strict" else "@xml/network_security_config"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    debugImplementation(libs.androidx.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
}
