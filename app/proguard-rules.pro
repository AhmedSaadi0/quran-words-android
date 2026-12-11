-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# OkHttp optional TLS providers are not bundled; platform TLS remains available.
-dontwarn org.bouncycastle.jsse.BCSSLParameters
-dontwarn org.bouncycastle.jsse.BCSSLSocket
-dontwarn org.bouncycastle.jsse.provider.BouncyCastleJsseProvider
-dontwarn org.conscrypt.Conscrypt$Version
-dontwarn org.conscrypt.Conscrypt
-dontwarn org.conscrypt.ConscryptHostnameVerifier
-dontwarn org.openjsse.javax.net.ssl.SSLParameters
-dontwarn org.openjsse.javax.net.ssl.SSLSocket
-dontwarn org.openjsse.net.ssl.OpenJSSE

# Play Console يفحص الـ DEX بحثًا عن استدعاء التفعيل. R8 يدمج
# androidx.activity.EdgeToEdge.enable داخل MainActivity.onCreate ويمحو الرمز،
# فتُعيد هذه القاعدة ظهوره للفحص الثابت. احذفها إذا لم يعد الفحص يحتاجها
# (سجل القرارات #58).
-keep class androidx.activity.EdgeToEdge { *; }
