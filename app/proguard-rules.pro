-keep class org.mozilla.** { *; }
-dontwarn org.mozilla.**
-dontwarn javax.annotation.**

# Firefox Sync / Application Services (UniFFI + JNA). Without these, release builds strip the
# generated bindings and crash when Sync is opened.
-keep class mozilla.appservices.** { *; }
-keep class mozilla.telemetry.** { *; }
-keep class com.sun.jna.** { *; }
-keepclassmembers class * extends com.sun.jna.** { public *; }
-dontwarn mozilla.**
-dontwarn com.sun.jna.**
