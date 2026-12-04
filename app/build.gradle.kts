plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Dépôt des données : suit le propriétaire du dépôt GitHub (compte ou organisation) au moment de la compilation.
val depotDonnees = providers.gradleProperty("depotDonnees").getOrElse("OFLIN-BJ/gunble")
// Android exige un numéro croissant, et un nom lisible : 0.1.0 pour l'étiquette v0.1.0.
val numero = providers.environmentVariable("GITHUB_RUN_NUMBER").getOrElse("1").toInt()
val etiquette = providers.environmentVariable("GITHUB_REF_NAME").getOrElse("")
val cle: String? = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull
// Base OFLIN (Supabase) : adresse et clé PUBLIQUE, données par les secrets GitHub. Absentes : envoi manuel.
val supabaseUrl = providers.environmentVariable("SUPABASE_URL").getOrElse("")
val supabaseCle = providers.environmentVariable("SUPABASE_CLE_PUBLIQUE").getOrElse("")

android {
    namespace = "bj.gunble.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "bj.gunble.app"
        minSdk = 24
        targetSdk = 35
        versionCode = numero
        versionName = if (Regex("v\\d.*").matches(etiquette)) etiquette.drop(1) else "0.0.$numero"
        buildConfigField("String", "DEPOT_DONNEES", "\"$depotDonnees\"")
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_CLE", "\"$supabaseCle\"")
    }
    signingConfigs {
        if (cle != null) create("diffusion") {
            storeFile = file(cle)
            storeType = "pkcs12"
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = "gunble"
            keyPassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        getByName("debug") { applicationIdSuffix = ".test" }   // la version de test s'installe à côté de la vraie
        getByName("release") {
            isMinifyEnabled = false
            if (cle != null) signingConfig = signingConfigs.getByName("diffusion")
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(bom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.core:core-ktx:1.15.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")   // org.json d'Android n'existe pas dans les tests locaux
}
