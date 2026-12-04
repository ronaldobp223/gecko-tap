# GeckoTap R8 / ProGuard keep rules
-keep class com.solanamobile.** { *; }
-keep class com.funkatronics.** { *; }
-keep class com.geckotap.seeker.widget.** { *; }
-keep class com.geckotap.seeker.worker.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
