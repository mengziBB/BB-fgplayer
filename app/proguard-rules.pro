# BB-fgplayer release R8 rules (2027-01-01 P1-2)
# Keep metadata useful for crash reports and Kotlin/Compose annotations.
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, Exceptions, SourceFile, LineNumberTable

# ---- JNI entry points: libmpv (dev.jdtech.mpv) ----
-keep class dev.jdtech.mpv.** { *; }
-keepclasseswithmembernames class dev.jdtech.mpv.** { native <methods>; }

# ---- JNI entry points: Frayxel FXFG bridge ----
-keep class com.bbfg.player.lsfg.LsfgFramegen { *; }
-keepclassmembers class com.bbfg.player.lsfg.LsfgFramegen { *; }
-keep class com.lsfg.android.session.** { *; }
-keepclasseswithmembernames class com.lsfg.android.session.** { native <methods>; }

# ---- JNI entry points: Rust core libbbfg_core.so ----
-keep class com.bbfg.player.nativecore.RustCoreBridge { *; }
-keepclassmembers class com.bbfg.player.nativecore.RustCoreBridge { *; }
-keepclasseswithmembernames class com.bbfg.player.nativecore.** { native <methods>; }

# ---- Data models / reflection & JSON mapping ----
-keep class com.bbfg.player.data.** { *; }
-keep class com.bbfg.player.player.PlayerRequest { *; }
-keep class com.bbfg.player.player.PlayerState { *; }
-keep class com.bbfg.player.update.UpdateInfo { *; }

# ---- Kotlin coroutines ----
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-keep class kotlinx.coroutines.android.** { *; }

# ---- Jetpack Compose ----
# [2027-01-01 R8 修复] 不整体 keep Compose 成员，避免阻碍 R8 处理接口默认方法导致
# IncompatibleClassChangeError: Conflicting default method implementations；使用 Compose 自带 consumer 规则。
-dontwarn androidx.compose.**
