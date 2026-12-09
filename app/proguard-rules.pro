# Shizuku UserService 与 AIDL 反射实例化保护
-keep class com.example.winexplorer.FileUserService { *; }
-keep class com.example.winexplorer.IFileService** { *; }
-keep class com.example.winexplorer.FileItemParcel** { *; }
-keep class com.example.winexplorer.StorageVolumeParcel** { *; }
-keep class rikka.shizuku.** { *; }

# SMBJ 安全提供者、工厂及 mbassy 事件回调反射保护（保留 R8 瘦身效果）
-keep class * implements com.hierynomus.security.SecurityProvider { *; }
-keep class com.hierynomus.smbj.auth.NtlmAuthenticator* { *; }
-keep class com.hierynomus.smbj.auth.SpnegoAuthenticator* { *; }
-keepclassmembers class com.hierynomus.** {
    @net.engio.mbassy.listener.Handler <methods>;
}
-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn org.ietf.jgss.**
-dontwarn com.sun.jna.**
-dontwarn javax.el.**
