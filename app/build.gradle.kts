import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.ZipFile

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.jarvis.hqyztx"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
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
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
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
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        it.maxHeapSize = "2048m"
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

androidComponents {
  onVariants { variant ->
    variant.hostTests.values.forEach { hostTest ->
      hostTest.manifestPlaceholders.put("MAPS_API_KEY", "MY_MAPS_API_KEY")
    }
  }
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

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
  implementation(libs.reorderable)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.firebase.ai)
  // Firestore & Firebase Auth with Google Sign-In via Credential Manager:
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.storage)
  implementation(libs.firebase.messaging)
  implementation(libs.stream.webrtc)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.firebase.appcheck.recaptcha)
  debugImplementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.play.services.location)
  implementation(libs.maps.compose)
  implementation(libs.retrofit)
  implementation("com.google.ai.edge.litertlm:litertlm-android:0.16.1")
  testImplementation(platform(libs.androidx.compose.bom))
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.androidx.work.testing)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}

// --- Deterministic Robolectric Runtime Staging (CI & Offline Container Safe) ---
val robolectricArtifactCoord = "org.robolectric:android-all-instrumented:16-robolectric-13921718-i7"
val robolectricArtifactJarName = "android-all-instrumented-16-robolectric-13921718-i7.jar"

val robolectricAndroidRuntime by configurations.creating {
  isCanBeConsumed = false
  isCanBeResolved = true
  isTransitive = false
}

dependencies {
  robolectricAndroidRuntime(robolectricArtifactCoord)
}

fun isValidRobolectricRuntimeJar(candidate: File): Boolean {
  if (!candidate.exists() || !candidate.isFile || candidate.length() < 1_000_000L) return false
  return try {
    ZipFile(candidate).use { zip -> zip.size() > 0 }
  } catch (_: Exception) {
    false
  }
}

abstract class StageRobolectricRuntimeTask : DefaultTask() {
  @get:Input
  abstract val artifactFileName: Property<String>

  @get:Input
  @get:Optional
  abstract val preseededLocalDir: Property<String>

  @get:InputFiles
  @get:Classpath
  @get:Optional
  abstract val gradleResolvedFiles: ConfigurableFileCollection

  @get:OutputDirectory
  abstract val stagedDir: DirectoryProperty

  @TaskAction
  fun stage() {
    val expectedName = artifactFileName.get()
    val localPath = preseededLocalDir.orNull
    if (!localPath.isNullOrBlank()) {
      val localJar = File(localPath, expectedName)
      if (!localJar.exists() || !localJar.isFile || localJar.length() < 1_000_000L) {
        throw GradleException(
          "Pre-seeded Robolectric runtime JAR missing or invalid at ${localJar.absolutePath}"
        )
      }
      ZipFile(localJar).use { zip ->
        if (zip.size() <= 0) {
          throw GradleException("Pre-seeded Robolectric runtime JAR is empty: ${localJar.absolutePath}")
        }
      }
      val outDir = stagedDir.get().asFile
      if (!outDir.exists() && !outDir.mkdirs()) {
        throw GradleException("Failed to create Robolectric marker directory: ${outDir.absolutePath}")
      }
      return
    }

    val targetDir = stagedDir.get().asFile
    if (!targetDir.exists() && !targetDir.mkdirs()) {
      throw GradleException("Failed to create Robolectric staging directory: ${targetDir.absolutePath}")
    }

    val resolvedFiles = gradleResolvedFiles.files
    val sourceJar = resolvedFiles.firstOrNull {
      it.name == expectedName && it.isFile && it.length() >= 1_000_000L
    } ?: resolvedFiles.firstOrNull {
      it.name.endsWith(".jar") && it.isFile && it.length() >= 1_000_000L
    } ?: throw GradleException(
      "Could not resolve valid Robolectric runtime JAR '$expectedName'. Resolved files: ${resolvedFiles.map { it.absolutePath }}"
    )

    ZipFile(sourceJar).use { zip ->
      if (zip.size() <= 0) {
        throw GradleException("Downloaded Robolectric runtime JAR is corrupted: ${sourceJar.absolutePath}")
      }
    }

    val targetJar = File(targetDir, expectedName)
    if (!targetJar.isFile || targetJar.length() != sourceJar.length()) {
      val tempFile = File(targetDir, "$expectedName.tmp-${ProcessHandle.current().pid()}")
      try {
        sourceJar.copyTo(tempFile, overwrite = true)
        ZipFile(tempFile).use { zip ->
          if (zip.size() <= 0) {
            throw GradleException("Staged Robolectric JAR failed integrity check: ${tempFile.absolutePath}")
          }
        }
        Files.move(
          tempFile.toPath(),
          targetJar.toPath(),
          StandardCopyOption.REPLACE_EXISTING
        )
      } finally {
        if (tempFile.exists()) tempFile.delete()
      }
    }
  }
}

class RobolectricOfflineArgProvider(
  @get:InputDirectory
  @get:PathSensitive(PathSensitivity.NONE)
  val dependencyDir: Provider<Directory>
) : CommandLineArgumentProvider {
  override fun asArguments(): Iterable<String> = listOf(
    "-Drobolectric.offline=true",
    "-Drobolectric.dependency.dir=${dependencyDir.get().asFile.absolutePath}"
  )
}

val forceGradleRobolectricStage =
  providers.gradleProperty("robolectricForceGradleStage").orNull == "true"

val candidateRobolectricDirs = listOfNotNull(
  System.getenv("ROBOLECTRIC_DEPENDENCY_DIR")?.takeIf { it.isNotBlank() }?.let { File(it) },
  File("/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7"),
  File("${System.getProperty("user.home")}/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7")
)
val verifiedLocalRobolectricDir = if (forceGradleRobolectricStage) {
  null
} else {
  candidateRobolectricDirs.firstOrNull { dir ->
    isValidRobolectricRuntimeJar(File(dir, robolectricArtifactJarName))
  }
}

val stageRobolectricRuntime = tasks.register<StageRobolectricRuntimeTask>("stageRobolectricRuntime") {
  artifactFileName.set(robolectricArtifactJarName)
  if (verifiedLocalRobolectricDir != null) {
    preseededLocalDir.set(verifiedLocalRobolectricDir.absolutePath)
  } else {
    gradleResolvedFiles.from(robolectricAndroidRuntime)
  }
  stagedDir.set(layout.buildDirectory.dir("robolectric-deps"))
}

val effectiveRobolectricDirProvider: Provider<Directory> = if (verifiedLocalRobolectricDir != null) {
  objects.directoryProperty().apply { set(verifiedLocalRobolectricDir) }
} else {
  stageRobolectricRuntime.flatMap { it.stagedDir }
}

tasks.withType<Test>().configureEach {
  dependsOn(stageRobolectricRuntime)
  jvmArgumentProviders.add(RobolectricOfflineArgProvider(effectiveRobolectricDirProvider))
}

