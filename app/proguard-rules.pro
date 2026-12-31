# Keep JS Bridge methods
-keepclassmembers class com.example.audiomassapp.MainActivity$AndroidAudioBridge {
    @android.webkit.JavascriptInterface <methods>;
}
