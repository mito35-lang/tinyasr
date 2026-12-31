# Keep JNI
-keep class com.tinyasr.whatsapp.engine.TinyAsrEngine { *; }
-keepclassmembers class com.tinyasr.whatsapp.engine.TinyAsrEngine {
    native <methods>;
}
