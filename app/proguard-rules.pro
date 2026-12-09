-dontwarn **
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep all application code
-keep class com.youtubetv.lite44.** { *; }
-keepclassmembers class com.youtubetv.lite44.** { *; }

# Keep ExoPlayer essential classes and reflection constructors
-keep class com.google.android.exoplayer2.ui.** { *; }
-keep class com.google.android.exoplayer2.source.dash.** { *; }
-keep class com.google.android.exoplayer2.source.ProgressiveMediaSource** { *; }
-keep class com.google.android.exoplayer2.source.MergingMediaSource** { *; }
-keep class com.google.android.exoplayer2.extractor.** { *; }
-keep class com.google.android.exoplayer2.mediacodec.** { *; }
-keep class com.google.android.exoplayer2.audio.** { *; }
-keep class com.google.android.exoplayer2.video.** { *; }
-keepclassmembers class com.google.android.exoplayer2.** {
    <init>(...);
}

# Keep OkHttp & Okio
-keep class okhttp3.** { *; }
-keepclassmembers class okhttp3.** { *; }
-keep class okio.** { *; }

# Keep Gson models
-keep class com.google.gson.** { *; }
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep Glide
-keep class com.bumptech.glide.** { *; }
-keep class * implements com.bumptech.glide.module.GlideModule
-keep public class * extends com.bumptech.glide.module.AppGlideModule
