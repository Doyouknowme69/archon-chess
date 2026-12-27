# Preserve JNI entry points and native method signatures for libarchon.so
-keep class com.archon.chess.engine.NativeEngine {
    public <init>();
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

-keep class * implements com.archon.chess.engine.NativeEngine$SearchInfoListener {
    public void onSearchInfo(int, int, int, int, boolean, int, int, int, int, long, long, java.lang.String);
}

# Keep Kotlin engine/analysis data models and generic metadata intact under R8 fullMode
-keep class com.archon.chess.engine.EngineLine { *; }
-keep class com.archon.chess.engine.EvalScore { *; }
-keep class com.archon.chess.engine.Wdl { *; }
-keep class com.archon.chess.engine.EngineSearchResult { *; }

# Keep WorkManager CoroutineWorker subclasses instantiated reflectively
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class com.archon.chess.learner.AutoLearnWorker { *; }

# Keep online hub, puzzles, coach, and dialogue models clean under R8 optimization
-keep class com.archon.chess.net.OnlineChessHub { *; }
-keep class com.archon.chess.net.TablebaseResult { *; }
-keep class com.archon.chess.net.TablebaseMove { *; }
-keep class com.archon.chess.net.CloudEvalResult { *; }
-keep class com.archon.chess.net.ExplorerOnlineMove { *; }
-keep class com.archon.chess.puzzles.PuzzleItem { *; }
-keep class com.archon.chess.mistakes.UserMistakeRecord { *; }
-keep class com.archon.chess.coach.CoachPersona { *; }

# Keep attributes for clean coroutine metadata and stack traces
-keepattributes Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable
