-dontwarn **
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# Keep app data models (Gson serialization & Intent Serializable)
-keep class com.youtubetv.lite44.model.** { *; }
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}

# Keep Conscrypt BoringSSL JNI native bindings (KitKat API 19-22 TLS 1.3/1.2)
-keep class org.conscrypt.** { *; }
-keepclassmembers class org.conscrypt.** { *; }

# Keep Rhino JS interpreter core used by TvPlayerJsDecryptor (allow stripping tools/debugger/optimizer/xmlimpl)
-keep class org.mozilla.javascript.* { *; }
-keep class org.mozilla.javascript.ast.** { *; }
-keep class org.mozilla.javascript.regexp.** { *; }
-keep class org.mozilla.javascript.typedarrays.** { *; }
-keep class org.mozilla.javascript.v8dtoa.** { *; }

# Keep Glide AppGlideModule & OkHttp integration
-keep public class com.youtubetv.lite44.util.LiteGlideModule { *; }
-keep public class com.bumptech.glide.GeneratedAppGlideModuleImpl { *; }
-keep class com.bumptech.glide.integration.okhttp3.** { *; }
-keep class * implements com.bumptech.glide.module.GlideModule
-keep public class * extends com.bumptech.glide.module.AppGlideModule

# Keep ExoPlayer reflection constructors & custom renderers/sources
-keep class com.youtubetv.lite44.player.KitKatRenderersFactory { *; }
-keep class com.google.android.exoplayer2.ui.** { *; }
-keep class com.google.android.exoplayer2.source.hls.** { *; }
-keep class com.google.android.exoplayer2.source.dash.** { *; }
-keep class com.google.android.exoplayer2.extractor.** { *; }
-keepclassmembers class com.google.android.exoplayer2.** {
    <init>(...);
}

# Keep OkHttp public suffix DB & Gson SerializedName fields
-keep class okhttp3.internal.publicsuffix.PublicSuffixDatabase { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}
