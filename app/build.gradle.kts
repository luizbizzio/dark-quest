plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.luizbizzio.darkquest"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.luizbizzio.darkquest"
        minSdk = 28
        targetSdk = 34
        versionCode = 29
        versionName = "1.0.0"
    }
    // One fixed key for every build, so updates install over the previous version and keep the ADB pairing.
    // CI provides it from GitHub Secrets; local builds without it fall back to the default debug key.
    val keystore = System.getenv("DARKQUEST_KEYSTORE")?.takeIf { it.isNotBlank() && file(it).exists() }
    signingConfigs {
        if (keystore != null) create("darkquest") {
            storeFile = file(keystore)
            storeType = "PKCS12"
            storePassword = System.getenv("DARKQUEST_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("DARKQUEST_KEY_ALIAS") ?: "darkquest"
            keyPassword = System.getenv("DARKQUEST_KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        val fixed = signingConfigs.findByName("darkquest")
        getByName("debug") { if (fixed != null) signingConfig = fixed }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = fixed ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    packaging {
        resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE", "META-INF/LICENSE.txt", "META-INF/NOTICE", "META-INF/NOTICE.txt", "META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
}
dependencies {
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.80")
    testImplementation("junit:junit:4.13.2")
}
// libadb and bcpkix must share one Bouncy Castle provider family.
configurations.configureEach {
    exclude(group = "org.bouncycastle", module = "bcprov-jdk15to18")
}
