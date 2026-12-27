# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.**
-keep class app.maket.model.** { *; }
-keepclassmembers class app.maket.** {
    *** Companion;
}
-keepclasseswithmembers class app.maket.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.maket.**$$serializer { *; }

# Called by name from the plugins' engine (native/engine.c) and from their pages
-keep class app.maket.plugins.Quick { *; }
-keep class app.maket.plugins.QuickHost { *; }
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
