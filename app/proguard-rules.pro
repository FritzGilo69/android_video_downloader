# youtubedl-android uses Jackson reflection to map yt-dlp JSON into model classes.
-keep class com.fasterxml.jackson.** { *; }
-keep class com.yausername.youtubedl_android.mapper.** { *; }
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, Exceptions

-dontwarn com.fasterxml.jackson.**
-dontwarn org.apache.commons.**

# Keep the media engine entry points that are invoked by name from the library.
-keep class com.yausername.youtubedl_android.YoutubeDL { *; }
-keep class com.yausername.youtubedl_android.YoutubeDLRequest { *; }
-keep class com.yausername.ffmpeg.FFmpeg { *; }

# Apache Commons Compress instantiates extra-field handlers reflectively.
# R8 previously turned AsiExtraField into a non-concrete class, which made the
# packaged Python/yt-dlp runtime fail with "class ... is not a concrete class"
# during YoutubeDL.init(). Keep the whole implementation to avoid that.
-keep class org.apache.commons.compress.** { *; }
-dontwarn org.apache.commons.compress.**
