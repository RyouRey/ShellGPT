plugins { id("com.android.library") }

android {
    namespace = "com.termux.terminal"
    compileSdk = 35

    // Code On The Go sample project uses this installed NDK version with CMake.
    ndkVersion = "29.0.14206865"

    defaultConfig {
        minSdk = 26
        targetSdk = 35
        ndk {
            // The target device / current Code On The Go environment is ARM64.
            abiFilters += "arm64-v8a"
        }
        externalNativeBuild {
            cmake {
                arguments += "-DANDROID_STL=none"
                cFlags += listOf("-std=c11", "-Wall", "-Wextra", "-Os")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
        }
    }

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
