#RoshAll

RoshAll is an Android development library written in Kotlin, designed to simplify Android application development through reusable components, utilities, and system integrations.

Modules

Module| Description
"lib"| Core library containing reusable UI components and Android utilities.
"gambar"| Image and gallery handling utilities for Android.
"rosh"| Main application module.

##Installation

Add JitPack to your repositories:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

Add the library dependency:

```kotlin
dependencies {
    implementation("com.github.rosh-brid.RoshAll:RoshAll:2.5.0")
}
```

Requirements

- Android SDK 24+
- Kotlin
- AndroidX

Source Code

https://github.com/rosh-brid/RoshAll

License

See the "LICENSE" (LICENSE) file for licensing information.

##More Library

> CodeEditor
```xml
<lib.widget.CodeEditor/>
```

> TerminalView
```xml
<lib.widget.TerminalView/>
```

> Dialog

```kotlin
import lib.app.Dialog

Dialog(this)
    .setTitle("my title")
    .setMessage("my message")
    .setPositiveButton("yes"){} //my action
    .setNegativeButton("cencel") {} //my action
    .setMoreButton("more"){} // no set = View.gone
    .show()
```
> RoshActivity
```kotlin
import lib.app.RoshActivity

class MyClass : RoshActivity(){
    //without edge(auto)
}

```

> Hendle Click
```koltin
import lib.action.Click

Click(findViewById<View>(R.id.myview)).one{
    //one Click
}

Click(findViewById<View>(R.id.myview)).long{
    //long Click
}

```