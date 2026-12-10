# Shizuku UserService 与 AIDL 反射实例化保护
-keep class com.example.winexplorer.FileUserService {
    public <init>(...);
}
-keepclassmembers class * implements android.os.IInterface {
    public static ** asInterface(android.os.IBinder);
}

# SMBJ 安全提供者、工厂及 mbassy 事件回调反射保护（保留 R8 瘦身效果）
-keep class * implements com.hierynomus.security.SecurityProvider {
    public <init>(...);
}
-keep class com.hierynomus.smbj.auth.NtlmAuthenticator$Factory {
    public <init>(...);
}
-keep class com.hierynomus.smbj.auth.SpnegoAuthenticator$Factory {
    public <init>(...);
}
-keepclassmembers class com.hierynomus.** {
    @net.engio.mbassy.listener.Handler <methods>;
}

# Release 构建剔除调试日志
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int i(...);
    public static int w(...);
    public static int d(...);
    public static int e(...);
}

-dontwarn org.bouncycastle.**
-dontwarn javax.naming.**
-dontwarn org.ietf.jgss.**
-dontwarn com.sun.jna.**
-dontwarn javax.el.**
