plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.example.livetv"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    minSdk = 24
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  implementation(libs.okhttp)
  implementation(libs.media3.common)
  implementation(libs.media3.exoplayer)
}
