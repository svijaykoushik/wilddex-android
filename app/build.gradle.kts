import groovy.json.JsonSlurper
import java.security.MessageDigest
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.roborazzi)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val classificationIndexReleaseVersion = "0.1.0"
val classificationIndexSpecVersion = "3.0"
val classificationIndexSha256 = "e8e2916e27c95fee2ff712f6e4cbc7f69f03ecbeef4642b3daa56882dad0472a"
val classificationIndexAssetPath = "classification_index/wilddex_animal_dataset.json"

abstract class GenerateClassificationIndexAssetTask : DefaultTask() {
  @get:InputFile
  @get:Optional
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val sourceDatasetFile: RegularFileProperty

  @get:InputFile
  @get:Optional
  @get:PathSensitive(PathSensitivity.NONE)
  abstract val sourceChangelogFile: RegularFileProperty

  @get:Input
  abstract val expectedReleaseVersion: Property<String>

  @get:Input
  abstract val expectedSpecVersion: Property<String>

  @get:Input
  abstract val expectedSha256: Property<String>

  @get:Input
  abstract val relativeAssetPath: Property<String>

  @get:OutputDirectory
  abstract val outputAssetsDir: DirectoryProperty

  @TaskAction
  fun generate() {
    val datasetFile = sourceDatasetFile.orNull?.asFile
    if (datasetFile == null || !datasetFile.isFile) {
      throw GradleException(
        "Missing first-party WildDex Classification Index dataset at " +
          "${datasetFile?.absolutePath ?: "data/wilddex-classification-index/wilddex_animal_dataset.json"}."
      )
    }

    val changelogFile = sourceChangelogFile.orNull?.asFile
    if (changelogFile == null || !changelogFile.isFile) {
      throw GradleException(
        "Missing first-party WildDex Classification Index CHANGELOG.md at " +
          "${changelogFile?.absolutePath ?: "data/wilddex-classification-index/CHANGELOG.md"}."
      )
    }

    val expectedRelease = expectedReleaseVersion.get()
    val changelogText = changelogFile.readText(Charsets.UTF_8)
    val releaseHeaderRegex = Regex("""(?m)^##\s+${Regex.escape(expectedRelease)}\b""")
    if (!releaseHeaderRegex.containsMatchIn(changelogText)) {
      throw GradleException(
        "WildDex Classification Index release version mismatch: expected release '$expectedRelease' " +
          "to be documented in ${changelogFile.absolutePath}."
      )
    }

    val bytes = datasetFile.readBytes()
    val actualSha256 = MessageDigest.getInstance("SHA-256")
      .digest(bytes)
      .joinToString("") { "%02x".format(it) }
    val pinnedSha256 = expectedSha256.get()
    if (!actualSha256.equals(pinnedSha256, ignoreCase = true)) {
      throw GradleException(
        "WildDex Classification Index SHA-256 checksum mismatch for ${datasetFile.absolutePath}: " +
          "expected '$pinnedSha256', actual '$actualSha256'."
      )
    }

    @Suppress("UNCHECKED_CAST")
    val parsed = JsonSlurper().parse(datasetFile, "UTF-8") as? Map<String, Any?>
      ?: throw GradleException("Invalid JSON object in ${datasetFile.absolutePath}.")
    @Suppress("UNCHECKED_CAST")
    val metadata = parsed["metadata"] as? Map<String, Any?>
      ?: throw GradleException("Missing 'metadata' object in ${datasetFile.absolutePath}.")
    val actualSpecVersion = metadata["spec_version"]?.toString()
    val pinnedSpecVersion = expectedSpecVersion.get()
    if (actualSpecVersion != pinnedSpecVersion) {
      throw GradleException(
        "WildDex Classification Index spec_version mismatch: " +
          "expected '$pinnedSpecVersion', actual '$actualSpecVersion'."
      )
    }

    val outRoot = outputAssetsDir.get().asFile
    val targetFile = outRoot.resolve(relativeAssetPath.get())
    targetFile.parentFile?.mkdirs()
    targetFile.writeBytes(bytes)
  }
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.wilddex.retro"
    minSdk = 26
    targetSdk = 36
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    buildConfigField("String", "CLASSIFICATION_INDEX_VERSION", "\"$classificationIndexReleaseVersion\"")
    buildConfigField("String", "CLASSIFICATION_INDEX_SPEC_VERSION", "\"$classificationIndexSpecVersion\"")
    buildConfigField("String", "CLASSIFICATION_INDEX_SHA256", "\"$classificationIndexSha256\"")
    buildConfigField("String", "CLASSIFICATION_INDEX_ASSET_PATH", "\"$classificationIndexAssetPath\"")
  }

  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  sourceSets {
    getByName("main") { resources.srcDir("../data/wilddex-profiles/resources") }
  }
}

androidComponents {
  onVariants { variant ->
    val capitalized = variant.name.replaceFirstChar { it.uppercaseChar() }
    val generateTask = tasks.register<GenerateClassificationIndexAssetTask>(
      "generate${capitalized}ClassificationIndexAsset"
    ) {
      val datasetFile = rootProject.layout.projectDirectory.file("data/wilddex-classification-index/wilddex_animal_dataset.json").asFile
      val changelogFile = rootProject.layout.projectDirectory.file("data/wilddex-classification-index/CHANGELOG.md").asFile
      if (datasetFile.isFile) {
        sourceDatasetFile.set(datasetFile)
      }
      if (changelogFile.isFile) {
        sourceChangelogFile.set(changelogFile)
      }
      expectedReleaseVersion.set(classificationIndexReleaseVersion)
      expectedSpecVersion.set(classificationIndexSpecVersion)
      expectedSha256.set(classificationIndexSha256)
      relativeAssetPath.set(classificationIndexAssetPath)
    }
    variant.sources.assets?.addGeneratedSourceDirectory(
      generateTask,
      GenerateClassificationIndexAssetTask::outputAssetsDir
    )
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.firebase.ai)
  implementation(libs.firebase.ai.ondevice)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.firebase.appcheck.debug)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.litertlm.android)
  implementation(libs.litert)
  implementation(libs.mlkit.image.labeling)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  ksp(libs.firebase.ai.ksp.processor)
  ksp(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
