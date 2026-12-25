-keep class org.mozilla.** { *; }
-dontwarn org.mozilla.**
-dontwarn javax.annotation.**

# Google Play services looks its FIDO answers up by class name, so those names have to stay. GeckoView's own rules
# have this from 163 on (Mozilla bug 2093295).
-keepnames class com.google.android.gms.fido.** implements android.os.Parcelable
