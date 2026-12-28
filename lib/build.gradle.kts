plugins {
    id("com.android.library")
    id("maven-publish")
}

group = "com.github.rosh-brid"
version = "2.5.0"

android {
    namespace = "lib"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }

    sourceSets {
        getByName("main") {
            jniLibs.directories.add("src/main/jniLibs")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget("17"))
    }
}

dependencies {
    api("androidx.appcompat:appcompat:1.8.0")
    api("androidx.documentfile:documentfile:1.1.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.2")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.activity:activity:1.14.0-alpha03")
    implementation("androidx.annotation:annotation:1.7.0")
    implementation("com.google.android.filament:filament-android:1.75.1")
    implementation("com.google.android.filament:filament-utils-android:1.75.1")
    implementation("androidx.activity:activity-ktx:1.13.1")
}

publishing {
    publications {
        register<MavenPublication>("release") {
            groupId = project.group.toString()
            artifactId = "lib"
            version = project.version.toString()

            afterEvaluate {
                from(components["release"])
            }
        }
    }
}
