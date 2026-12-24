# kotlinx.serialization is used with JsonElement only (no generated serializers needed), keep defaults.
-keepattributes *Annotation*, InnerClasses
-dontwarn org.jetbrains.annotations.**
# WebRTC (calls): native code looks these classes/methods up by name over JNI.
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# the Ludo page inside the app talks to these
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
