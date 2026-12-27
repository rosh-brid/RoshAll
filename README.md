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

> Progressbar Infinity
```xml
<lib.widget.SnackBar/>
```

> TreeView (FolderView)
```xml
<lib.widget.FolderView/>
```

```kotlin
import lib.widget.FolderView

class myClass : RoshActivity(){

    private lateinit var folderView:FolderView

    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setView(R.layout.my_view)
        folderView = findViewById(R.id.folder_view)
        
        folderView.setFile(myfile) //if use file content
        folderView.setUri(myUri) //if use uri content
    }
}

```

> Auto Icon for file
```kotlin
import lib.view.IconFile

val img = findViewById<ImageView>(R.id.img)
val icf = IconFile(this)

icf.setFile(myFile) //if use file
icf.setUri(myUri) //if use Uri

img.setImageResource(icf.getSource())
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
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        setView(R.layout.mylayout) //setContentView
        
        myButton()
    }
    
    private fun myButton(){
        backPressedSystem{  //rosh library
            //android system back
        }
    }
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