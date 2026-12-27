# Preserve JNI entry points and native method signatures for libarchon.so
-keep class com.archon.chess.engine.NativeEngine {
    native <methods>;
    public static ** isLibraryLoaded;
    public static ** Companion;
}

-keep class com.archon.chess.engine.NativeEngine$Companion {
    public <methods>;
}

# Preserve callback interface invoked from native C++ via GetMethodID:
# "(IIIIZIIIIJJLjava/lang/String;)V"
-keep interface com.archon.chess.engine.NativeEngine$SearchInfoListener {
    public void onSearchInfo(int, int, int, int, boolean, int, int, int, int, long, long, java.lang.String);
}

-keepclassmembers class * implements com.archon.chess.engine.NativeEngine$SearchInfoListener {
    public void onSearchInfo(int, int, int, int, boolean, int, int, int, int, long, long, java.lang.String);
}

# Keep line numbers for cleaner crash diagnostics
-keepattributes SourceFile,LineNumberTable
