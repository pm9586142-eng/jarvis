# Keep @JavascriptInterface bridges intact for WebView JS <-> Kotlin calls
-keepattributes JavascriptInterface
-keepclassmembers class com.example.bridge.AMNativeBridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.example.ui.components.YouTubePlayerBridge {
    @android.webkit.JavascriptInterface <methods>;
}

# Preserve Kotlin metadata & annotations for Moshi / Retrofit / Compose / WorkManager
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod

# Keep Moshi KSP-generated JsonAdapters & DTOs
-keep @com.squareup.moshi.JsonClass class *
-keepclassmembers @com.squareup.moshi.JsonClass class * {
    <fields>;
    <init>(...);
}
-keep class * extends com.squareup.moshi.JsonAdapter {
    public <init>(com.squareup.moshi.Moshi);
}
-keep class com.example.media.*Dto { *; }
-keep class com.example.media.*JsonAdapter { *; }

# Keep Room database, entities, and DAOs
-keep class com.example.data.db.** { *; }

# Keep WorkManager worker and Android components declared in Manifest
-keep class com.example.data.sync.DeferredSyncWorker { *; }
-keep class com.example.phone.ScreenMirrorService { *; }
-keep class com.example.phone.AMAccessibilityService { *; }
-keep class com.example.productivity.ReminderBroadcastReceiver { *; }

# Keep LiteRT-LM JNI bindings
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# Keep AM AI Messages models, FCM service, and WebRTC native bindings
-keep class com.example.messaging.** { *; }
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# OkHttp / Conscrypt optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
