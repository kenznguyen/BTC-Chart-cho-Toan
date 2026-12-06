# WebView JS bridge methods are called by name from app.js.
-keepclassmembers,allowobfuscation class * {
    @android.webkit.JavascriptInterface <methods>;
}
