import java.util.Base64

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

android {
    namespace = "app.faqyeah"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.faqyeah"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = System.getenv("GITHUB_REF_NAME")?.takeIf { it.startsWith("v") }?.removePrefix("v") ?: "0.6.0"
        manifestPlaceholders["label"] = "FAQ Yeah"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    signingConfigs {
        // A throwaway key, public on purpose, so every preview build can update the last one.
        // Previews use their own app ID. A real release needs a private key that never enters this repo.
        create("preview") { storeFile = file("../preview.keystore"); storePassword = "android"; keyAlias = "preview"; keyPassword = "android" }
    }
    // The private key arrives as one GitHub secret, "password:base64 of the keystore", and is never written to the repo.
    val secret = System.getenv("SIGNING_KEY").orEmpty().trim()
    if (secret.contains(':')) signingConfigs.create("private") {
        val file = layout.buildDirectory.file("private.p12").get().asFile; file.parentFile.mkdirs(); file.writeBytes(Base64.getMimeDecoder().decode(secret.substringAfter(':')))
        storeFile = file; storePassword = secret.substringBefore(':'); keyAlias = "faqyeah"; keyPassword = secret.substringBefore(':'); storeType = "pkcs12"
    }
    buildTypes {
        release { isMinifyEnabled = false; ndk { abiFilters += "arm64-v8a" }; signingConfig = signingConfigs.findByName("private") }
        create("preview") { initWith(getByName("release")); applicationIdSuffix = ".preview"; manifestPlaceholders["label"] = "FAQ Yeah Preview"; signingConfig = signingConfigs.getByName("preview") }
        debug { ndk { abiFilters += listOf("x86_64", "arm64-v8a") }; applicationIdSuffix = ".debug"; manifestPlaceholders["label"] = "FAQ Yeah Debug" }
    }
    buildFeatures { buildConfig = true }
    sourceSets["main"].assets.srcDir("../../web")      // the reader is the same code as the web version
    sourceSets["main"].assets.srcDir("src/main/ocr")    // the models behind "Where am I?"
    androidResources { noCompress += "onnx" }
    packaging { jniLibs.useLegacyPackaging = true }     // a much smaller download
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
    lint { warningsAsErrors = false; abortOnError = true }
}

dependencies {
    implementation("androidx.webkit:webkit:1.13.0")
    implementation("androidx.core:core:1.15.0")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
