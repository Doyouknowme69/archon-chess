# Preserve JNI entry points and native method signatures for libarchon.so
-keep class com.archon.chess.engine.NativeEngine {
    public <init>();
    native <methods>;
    public static ** isLibraryLoaded;
    public static ** loadError;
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

# Preserve Android entry points and ViewModel constructor under R8 fullMode
-keep class com.archon.chess.ArchonApp { public <init>(); *; }
-keep class com.archon.chess.MainActivity { public <init>(); }
-keep class com.archon.chess.CrashReportActivity { public <init>(); }
-keep class com.archon.chess.ui.ArchonViewModel {
    public <init>(android.app.Application);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    public <init>(android.app.Application);
}

# Keep Kotlin engine/analysis/opening/persistence data models intact under R8 fullMode
-keep class com.archon.chess.engine.EngineLine { *; }
-keep class com.archon.chess.engine.EvalScore { *; }
-keep class com.archon.chess.engine.Wdl { *; }
-keep class com.archon.chess.engine.EngineSearchResult { *; }
-keep class com.archon.chess.openings.OpeningCourse { *; }
-keep class com.archon.chess.openings.OpeningLine { *; }
-keep class com.archon.chess.openings.OpeningStep { *; }
-keep class com.archon.chess.analysis.EcoEntry { *; }
-keep class com.archon.chess.data.SavedGameRecord { *; }
-keep class com.archon.chess.data.AutoLearnLogRecord { *; }

# Keep WorkManager 2.10.0, App Startup, and Room WorkDatabase_Impl reflective constructors
# (Fixes R8 fullMode NoSuchMethodException: WorkDatabase_Impl.<init> crash on Android 12 launch)
-keep class androidx.work.impl.WorkDatabase_Impl {
    public <init>();
}
-keep class androidx.work.impl.WorkDatabase { *; }
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class androidx.work.** { *; }
-keep class androidx.startup.** { *; }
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
-keep class com.archon.chess.coach.CoachMoveFeedback { *; }
-keep class com.archon.chess.coach.CoachPlanAdvice { *; }
-keep class com.archon.chess.learner.AutoLearnOutcome { *; }

# Keep attributes for coroutine metadata, annotations, Room/WorkManager, and stack traces
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,SourceFile,LineNumberTable
