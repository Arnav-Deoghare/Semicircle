import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

// The base version. Raise it when you like; every build adds its own timestamp after it.
val baseVersion = "1.1.0"

// GitHub Actions passes its own values (see .github/workflows/release.yml).
val buildTime: Instant = Instant.now()
val appVersionName = providers.gradleProperty("ptracker.versionName").orNull
    ?: (baseVersion + "-local." + DateTimeFormatter.ofPattern("yyyyMMddHHmm")
        .withZone(ZoneId.of("Asia/Kolkata")).format(buildTime))

// Seconds since 1970. Her phone already has 1789899665 or lower from the Firebase days, and Android
// refuses any lower number, so this must stay in seconds. It fits until 2038.
val appVersionCode = providers.gradleProperty("ptracker.versionCode").orNull?.toInt()
    ?: buildTime.epochSecond.toInt()

// Every build is signed with the key that signed the app already on her phone: this PC's Android
// debug key. Android only installs an update signed with the same key, and uninstalling to get
// around that would delete her data. The key stays outside the project so it can't be committed.
val signingKey: File? = listOfNotNull(
    System.getenv("PTRACKER_KEYSTORE_FILE")?.takeIf { it.isNotBlank() },
    "${System.getProperty("user.home")}/.ptracker-keys/ptracker-signing.keystore",
    "${System.getProperty("user.home")}/.android/debug.keystore"
).map(::File).firstOrNull { it.exists() }

android {
    namespace = "com.arnav.periodtracker"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.arnav.periodtracker"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField(
            "String", "UPDATE_REPO",
            "\"${providers.gradleProperty("ptracker.updateRepo").getOrElse("").trim()}\""
        )
    }

    signingConfigs {
        if (signingKey != null) {
            create("ptracker") {
                storeFile = signingKey
                // The standard, publicly known passwords of every Android debug key.
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        // Both types use the same key, so either installs over the other without losing data.
        debug {
            signingConfigs.findByName("ptracker")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("ptracker")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    testOptions {
        // Lets MigrationTest run against a real SQLite database.
        unitTests.isIncludeAndroidResources = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Room writes each database version's layout here. Commit these files: they are the record that
// future migrations are checked against.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.3")
    implementation("androidx.activity:activity-compose:1.9.1")

    // Compose
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")

    // Room (local database)
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // DataStore for settings
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // WorkManager for reminders
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    // Android's own org.json is only a stub in unit tests, so tests use the real library.
    testImplementation("org.json:json:20240303")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    // Simulated Android, for testing that saved data survives a database upgrade.
    testImplementation("org.robolectric:robolectric:4.13")
}
