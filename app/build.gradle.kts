plugins { id("com.android.application") }
android {
    namespace = "com.sucerry.friends"
    buildFeatures { buildConfig = true }
    compileSdk = 35
    defaultConfig {
        applicationId = "com.sucerry.friends"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.gradleProperty("APP_VERSION_CODE").get().toInt()
        versionName = providers.gradleProperty("APP_VERSION_NAME").get()
    }
    signingConfigs {
        create("persistentRelease") {
            val keyPath = System.getenv("FRIENDS_KEYSTORE_PATH")
            if (!keyPath.isNullOrBlank()) {
                storeFile = file(keyPath)
                storePassword = System.getenv("FRIENDS_STORE_PASSWORD")
                keyAlias = System.getenv("FRIENDS_KEY_ALIAS")
                keyPassword = System.getenv("FRIENDS_KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.getByName("persistentRelease"); isMinifyEnabled = false }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
