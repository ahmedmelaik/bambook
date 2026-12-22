-dontwarn org.slf4j.**
-dontwarn org.apache.commons.**
-dontwarn org.tukaani.**
-dontwarn com.github.junrar.**
-dontwarn org.brotli.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.objectweb.asm.**
# JPEG 2000 pictures in PDF files; only their text is read here.
-dontwarn com.gemalto.jp2.**

# WebView bridge: methods called from JavaScript by name.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepattributes JavascriptInterface, *Annotation*, Signature, InnerClasses, EnclosingMethod

# Archive libraries used for comics (some use reflection).
-keep class com.github.junrar.** { *; }
-keep class org.apache.commons.compress.** { *; }
-keep class org.tukaani.xz.** { *; }

# Media3 playback service is referenced from the manifest; keep it whole to be safe.
-keep class com.bambook.app.playback.** { *; }

# Natural voices: both libraries look their classes up by name from native code.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class ai.onnxruntime.** { *; }
