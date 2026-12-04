# GeckoTap R8 / ProGuard keep rules
-keep class com.solanamobile.** { *; }
-keep class com.funkatronics.** { *; }
-keep class com.geckotap.seeker.widget.** { *; }
-keep class com.geckotap.seeker.worker.** { *; }
# Room creates the WorkManager database implementation by reflection at startup.
-keep class androidx.work.impl.WorkDatabase_Impl { <init>(); }
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
