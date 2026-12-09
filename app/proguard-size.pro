# These entry points are reached through WebView or JNI, not a direct Java call.
-keepclassmembers class com.linguax.app.MainActivity$Bridge {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.linguax.app.PhonemeAligner {
    native <methods>;
}
