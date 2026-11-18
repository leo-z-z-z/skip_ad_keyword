# 混淆规则：保留无障碍服务和组件，避免被混淆导致无法绑定
-keep class com.example.dramaassist.AdSkipAccessibilityService { *; }
-keep class com.example.dramaassist.MainActivity { *; }
-keep class com.example.dramaassist.SettingsActivity { *; }

# 保留 AndroidX
-keep class androidx.** { *; }