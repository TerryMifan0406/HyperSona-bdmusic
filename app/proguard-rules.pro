# 原生迁移保留 ProGuard 默认规则

-keep class top.yukonga.miuix.** { *; }
-keep class com.kyant.** { *; }
-keep class com.aritxonly.deadliner.** { *; }
-dontwarn org.json.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn coil.**
-dontwarn androidx.media3.**

# ColorOS supplies this compile-only SDK on supported devices.
-dontwarn com.oplus.animation.**

# QuickJS JNI bridge resolves wrapper classes and callbacks by name from native code.
-keep class com.whl.quickjs.** { *; }
-dontwarn java.awt.**
