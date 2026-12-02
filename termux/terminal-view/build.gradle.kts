plugins { id("com.android.library") }

android {
    namespace = "com.termux.view"
    compileSdk = 35
    defaultConfig { minSdk = 26; targetSdk = 35 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            proguardFiles("proguard-rules.pro")
        }
    }
}
dependencies {
    api(project(":termux:terminal-emulator"))
    implementation("androidx.annotation:annotation:1.8.2")
}
