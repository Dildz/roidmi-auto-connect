plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
  namespace = "com.dildz.roidmiautoconnect"
  compileSdk = 37
  defaultConfig {
    applicationId = "com.dildz.roidmiautoconnect"
    minSdk = 31
    targetSdk = 37
    versionCode = 2
    versionName = "1.0.1"
  }
  // Release signing comes from CI secrets (see .github/workflows/release.yml). Without them a
  // local release build is left unsigned, which is fine for checking that it builds.
  val keystore = System.getenv("RELEASE_KEYSTORE")
  if (keystore != null) {
    signingConfigs.create("release") {
      storeFile = file(keystore)
      storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
      keyAlias = System.getenv("RELEASE_KEY_ALIAS")
      keyPassword = System.getenv("RELEASE_KEY_PASSWORD")
    }
  }
  buildTypes {
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
      if (keystore != null) signingConfig = signingConfigs.getByName("release")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
  }
}

kotlin {
  jvmToolchain(17)
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)
}
