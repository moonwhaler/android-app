fun packIndexUrl(debugOverride: Boolean = false): String {
  val override = providers.gradleProperty("hush.packIndexUrl").orNull
  return if (debugOverride &&
    override != null
  ) {
    override
  } else {
    "https://raw.githubusercontent.com/moonwhaler/hush-sounds/main/index.json"
  }
}

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.ksp)
  alias(libs.plugins.hilt)
  alias(libs.plugins.navigation.safeargs)
  alias(libs.plugins.aboutlibraries)
}

android {
  namespace = "com.nordinary.hush"
  compileSdk = 37

  defaultConfig {
    applicationId = "com.nordinary.hush"
    minSdk = 31
    targetSdk = 37
    versionCode = 1
    versionName = "0.1.0"
    testInstrumentationRunner = "com.nordinary.hush.InstrumentedTestRunner"
    buildConfigField("String", "PACK_INDEX_URL", "\"${packIndexUrl()}\"")
  }

  signingConfigs {
    create("release") {
      val keystore = rootProject.file("keystore.jks")
      if (keystore.exists()) {
        storeFile = keystore
        keyAlias = System.getenv("KEY_ALIAS")
        storePassword = System.getenv("STORE_PASSWORD")
        keyPassword = System.getenv("KEY_PASSWORD")
      }
    }
  }

  androidResources {
    noCompress += "opus"
  }

  buildFeatures {
    buildConfig = true
    viewBinding = true
  }

  buildTypes {
    debug {
      buildConfigField("String", "PACK_INDEX_URL", "\"${packIndexUrl(debugOverride = true)}\"")
    }

    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
  }

  lint {
    ignoreTestSources = true
  }

  sourceSets {
    getByName("androidTest").assets.directories.add("$projectDir/schemas")
  }

  testOptions {
    unitTests.isIncludeAndroidResources = true
    unitTests.all { it.systemProperty("user.timezone", "UTC") }
  }

  packaging {
    // https://github.com/Kotlin/kotlinx.coroutines#avoiding-including-the-debug-infrastructure-in-the-resulting-apk
    resources.excludes += "DebugProbesKt.bin"
    // MockK attaches its JVMTI agent from an extracted .so in instrumented tests.
    jniLibs.useLegacyPackaging = true
  }
}

kotlin {
  jvmToolchain(21)
  compilerOptions {
    optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi")
  }
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
  ksp(libs.hilt.compiler)
  ksp(libs.androidx.room.compiler)

  implementation(libs.aboutlibraries)
  implementation(libs.android.about.page)
  implementation(libs.androidx.activity.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.browser)
  implementation(libs.androidx.constraintlayout)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.service)
  implementation(libs.androidx.lifecycle.viewmodel.ktx)
  implementation(libs.androidx.media)
  implementation(libs.androidx.media3.common)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.navigation.fragment.ktx)
  implementation(libs.androidx.navigation.ui.ktx)
  implementation(libs.androidx.paging.runtime.ktx)
  implementation(libs.androidx.preference.ktx)
  implementation(libs.androidx.recyclerview)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.paging)
  implementation(libs.androidx.room.runtime)
  implementation(libs.flexbox)
  implementation(libs.gson)
  implementation(libs.hilt.android)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.markwon.core)
  implementation(libs.material)

  kspTest(libs.hilt.compiler)
  testImplementation(libs.androidx.test.core)
  testImplementation(libs.hilt.android.testing)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.mockk.jvm)
  testImplementation(libs.mockwebserver)
  testImplementation(libs.robolectric)

  kspAndroidTest(libs.hilt.compiler)
  androidTestImplementation(libs.androidx.room.testing)
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.rules)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.espresso.contrib)
  androidTestImplementation(libs.espresso.core)
  androidTestImplementation(libs.espresso.intents)
  androidTestImplementation(libs.hilt.android.testing)
  androidTestImplementation(libs.junit)
  androidTestImplementation(libs.mockk.android) {
    exclude(group = "org.junit.jupiter")
  }
}
