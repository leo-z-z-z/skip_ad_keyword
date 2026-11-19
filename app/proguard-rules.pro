# 混淆规则：保留无障碍服务和组件，避免被混淆导致无法绑定
-keep class com.example.dramaassist.AdSkipAccessibilityService { *; }
-keep class com.example.dramaassist.MainActivity { *; }

# 保留资源引用的类（R8 full mode 需要）
-keepclassmembers class ** {
    @androidx.annotation.Keep *;
}

# 允许混淆 AndroidX 内部实现，仅保留公开 API
# -keep class androidx.** { *; }  -- 由 R8 自动推断

# 保留 Kotlin 标准库必要部分
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }

# 移除日志调用（可选，release 时减小体积）
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}