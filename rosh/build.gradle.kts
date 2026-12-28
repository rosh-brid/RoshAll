plugins {
    id("com.android.application")
}

val kunciPass: String? = System.getenv("KUNCI_PASS")?.takeIf { it.isNotBlank() }
    ?: rootProject.file("releasePass.txt").takeIf { it.exists() }?.readText()?.trim()

android {
    namespace = "rosh.rosh"
    compileSdk = 36

    defaultConfig {
        applicationId = "rosh.rosh"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        vectorDrawables { useSupportLibrary = true }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    
    signingConfigs {
        create("release") {
            storeFile = rootProject.file("rosh.jks")
            storePassword = kunciPass
            keyAlias = "rosh"
            keyPassword = kunciPass
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget("17"))
        }
    }
}

dependencies {
    implementation(project(":lib"))
    implementation(project(":gambar"))
    implementation(project(":video"))
    implementation(project(":musik"))
    implementation(project(":pdf"))
    implementation(project(":browser"))
    implementation(project(":berkas"))
    implementation(project(":terminal"))
    implementation(project(":code"))
    implementation(project(":asisten"))
    implementation(project(":model"))

    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity:1.10.1")

    implementation("com.google.android.play:review-ktx:2.0.2")

    testImplementation("junit:junit:4.13.2")
}
