pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven{url = uri("https://jitpack.io")}
    }
}

rootProject.name = "RoshAll"

include(
  ":rosh", ":lib",":gambar",
  ":terminal", ":browser", ":video",
  ":musik", ":berkas", ":pdf",
  ":code",":asisten", ":model"
)

