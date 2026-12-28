# RoshAll

A Kotlin library for Android with ready-made widgets, utilities, icons, fonts and a theme, so you can get straight to the core of your app.

## Install

`settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

`build.gradle.kts`:

```kotlin
dependencies {
    implementation("com.github.rosh-brid:RoshAll:2.5.0")
}
```

Requires Android 7.0+ (minSdk 24).

## What's inside

| Class | What it does |
|---|---|
| `RoshActivity` | Base activity with edge-to-edge insets |
| `RoshModelActivity` | 3D viewer for `.glb` files (Filament) |
| `RoshService` | Foreground service (work in progress) |
| `Dialog` | Popup dialog |
| `Click` | Click and long-click with animation |
| `Notification` | Notifications with up to 3 buttons |
| `Storage` | Storage volumes and file access (SAF) |
| `Internet` | Connection test and downloads |
| `RoshFont`, `IconFile` | Font picker and file-type icons |
| `CodeEditor`, `FolderView`, `TerminalView`, `SnackBar` | Custom views |
| `Zip` | Not implemented yet |

## Examples

Theme (`AndroidManifest.xml`):

```xml
<application android:theme="@style/RoshTheme">
```

Dialog (inside an `Activity`):

```kotlin
Dialog(this)
    .setTitle("Exit")
    .setMessage("Close the app?")
    .setPositiveButton("Yes") { finish() }
    .setNegativeButton("Cancel")
    .show()
```

Notification (Android 13+ needs the `POST_NOTIFICATIONS` runtime permission):

```kotlin
val notif = Notification(this)
notif.setTitle("Hello")
notif.setText("It works")
notif.start()
```

Click animation:

```kotlin
Click(button).one { /* action */ }
```

Download:

```kotlin
Internet(this).download(url, getExternalFilesDir(null)!!.absolutePath) { result ->
    result.onSuccess { file -> /* use file */ }
}
```

Folder view (`folderView` is a `lib.widget.FolderView`):

```kotlin
folderView.setUri(treeUri)
folderView.onClickFile { uri -> /* open */ }
```

Terminal (`terminal` is a `lib.widget.TerminalView`):

```kotlin
terminal.onRunTerminalListener { command -> terminal.append("run: $command") }
```

## License

MIT, see [LICENSE](LICENSE). Bundled fonts and third-party icons or logos keep their own licenses.
