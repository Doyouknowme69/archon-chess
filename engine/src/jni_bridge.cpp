#if defined(__ANDROID__) && defined(ARCHON_BUILD_JNI)

#include "engine_api.hpp"

#include <jni.h>
#include <string>

namespace {

archon::ArchonEngine* from_handle(jlong handle) {
    return reinterpret_cast<archon::ArchonEngine*>(handle);
}

struct JniCallbackCtx {
    JavaVM* vm = nullptr;
    jobject listener = nullptr;
    jmethodID on_info_method = nullptr;
};

void jni_info_bridge(int multipv,
                     int depth,
                     int seldepth,
                     int score_cp,
                     int is_mate,
                     int mate_in_moves,
                     int wdl_w,
                     int wdl_d,
                     int wdl_l,
                     uint64_t nodes,
                     uint64_t nps,
                     const char* pv_uci,
                     void* user_data) {
    auto* ctx = static_cast<JniCallbackCtx*>(user_data);
    if (!ctx || !ctx->vm || !ctx->listener || !ctx->on_info_method) return;

    JNIEnv* env = nullptr;
    bool attached = false;
    if (ctx->vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) {
        if (ctx->vm->AttachCurrentThread(&env, nullptr) != JNI_OK) return;
        attached = true;
    }

    jstring j_pv = env->NewStringUTF(pv_uci ? pv_uci : "");
    env->CallVoidMethod(
        ctx->listener, ctx->on_info_method,
        static_cast<jint>(multipv),
        static_cast<jint>(depth),
        static_cast<jint>(seldepth),
        static_cast<jint>(score_cp),
        static_cast<jboolean>(is_mate != 0),
        static_cast<jint>(mate_in_moves),
        static_cast<jint>(wdl_w),
        static_cast<jint>(wdl_d),
        static_cast<jint>(wdl_l),
        static_cast<jlong>(nodes),
        static_cast<jlong>(nps),
        j_pv);
    env->DeleteLocalRef(j_pv);

    if (attached) ctx->vm->DetachCurrentThread();
}

std::string to_std_string(JNIEnv* env, jstring s) {
    if (!s) return "";
    const char* utf = env->GetStringUTFChars(s, nullptr);
    std::string out(utf ? utf : "");
    if (utf) env->ReleaseStringUTFChars(s, utf);
    return out;
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeCreate(JNIEnv*, jobject) {
    return reinterpret_cast<jlong>(archon_create());
}

JNIEXPORT void JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeDestroy(JNIEnv*, jobject, jlong handle) {
    archon_destroy(from_handle(handle));
}

JNIEXPORT void JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeNewGame(JNIEnv*, jobject, jlong handle) {
    archon_new_game(from_handle(handle));
}

JNIEXPORT void JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeSetOptionInt(
    JNIEnv* env, jobject, jlong handle, jstring name, jint value) {
    const std::string k = to_std_string(env, name);
    archon_set_option_int(from_handle(handle), k.c_str(), static_cast<int>(value));
}

JNIEXPORT void JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeSetOptionBool(
    JNIEnv* env, jobject, jlong handle, jstring name, jboolean value) {
    const std::string k = to_std_string(env, name);
    archon_set_option_bool(from_handle(handle), k.c_str(), value ? 1 : 0);
}

JNIEXPORT jboolean JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeSetSyzygyPath(
    JNIEnv* env, jobject, jlong handle, jstring path) {
    const std::string p = to_std_string(env, path);
    return archon_set_syzygy_path(from_handle(handle), p.c_str()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeLoadExp(
    JNIEnv* env, jobject, jlong handle, jstring path) {
    const std::string p = to_std_string(env, path);
    return archon_load_exp(from_handle(handle), p.c_str()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeSaveExp(
    JNIEnv* env, jobject, jlong handle, jstring path) {
    const std::string p = to_std_string(env, path);
    return archon_save_exp(from_handle(handle), p.c_str()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jlong JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeExpCount(JNIEnv*, jobject, jlong handle) {
    return static_cast<jlong>(archon_exp_count(from_handle(handle)));
}

JNIEXPORT jint JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeTeachGame(
    JNIEnv* env, jobject, jlong handle,
    jstring start_fen, jstring moves_uci, jint side_to_learn,
    jint drop_threshold_cp, jint research_depth) {
    const std::string f = to_std_string(env, start_fen);
    const std::string m = to_std_string(env, moves_uci);
    return static_cast<jint>(archon_teach_game(
        from_handle(handle), f.c_str(), m.c_str(),
        static_cast<int>(side_to_learn),
        static_cast<int>(drop_threshold_cp),
        static_cast<int>(research_depth)));
}

JNIEXPORT jstring JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeSearch(
    JNIEnv* env, jobject, jlong handle,
    jstring fen, jstring moves_uci,
    jint depth, jlong movetime_ms, jint multipv,
    jobject listener) {
    const std::string f = to_std_string(env, fen);
    const std::string m = to_std_string(env, moves_uci);

    JniCallbackCtx ctx;
    if (listener) {
        env->GetJavaVM(&ctx.vm);
        ctx.listener = env->NewGlobalRef(listener);
        jclass cls = env->GetObjectClass(listener);
        ctx.on_info_method = env->GetMethodID(cls, "onSearchInfo", "(IIIIZIIIIJJLjava/lang/String;)V");
        env->DeleteLocalRef(cls);
    }

    char bestmove[16]{};
    archon_search(
        from_handle(handle), f.c_str(), m.c_str(),
        static_cast<int>(depth),
        static_cast<int64_t>(movetime_ms),
        static_cast<int>(multipv),
        listener ? jni_info_bridge : nullptr,
        listener ? &ctx : nullptr,
        bestmove,
        sizeof(bestmove));

    if (ctx.listener) env->DeleteGlobalRef(ctx.listener);
    return env->NewStringUTF(bestmove);
}

JNIEXPORT void JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeStop(JNIEnv*, jobject, jlong handle) {
    archon_stop(from_handle(handle));
}

JNIEXPORT jlong JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeBenchmarkNps(
    JNIEnv*, jobject, jlong handle, jint depth) {
    return static_cast<jlong>(archon_benchmark_nps(from_handle(handle), static_cast<int>(depth)));
}

JNIEXPORT jboolean JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeLoadNnueFile(
    JNIEnv* env, jobject, jlong handle, jstring path) {
    const std::string p = to_std_string(env, path);
    return archon_load_nnue_file(from_handle(handle), p.c_str()) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeLoadNnueBytes(
    JNIEnv* env, jobject, jlong handle, jbyteArray bytes, jstring label) {
    if (!bytes) return JNI_FALSE;
    const jsize len = env->GetArrayLength(bytes);
    if (len <= 0) return JNI_FALSE;
    jbyte* ptr = env->GetByteArrayElements(bytes, nullptr);
    if (!ptr) return JNI_FALSE;
    const std::string lbl = to_std_string(env, label);
    const int ok = archon_load_nnue_bytes(
        from_handle(handle),
        reinterpret_cast<const uint8_t*>(ptr),
        static_cast<size_t>(len),
        lbl.empty() ? "<assets>" : lbl.c_str());
    env->ReleaseByteArrayElements(bytes, ptr, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeSetUseNnue(
    JNIEnv*, jobject, jlong handle, jboolean enabled) {
    archon_set_use_nnue(from_handle(handle), enabled ? 1 : 0);
}

JNIEXPORT jboolean JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeIsNnueLoaded(
    JNIEnv*, jobject, jlong handle) {
    return archon_is_nnue_loaded(from_handle(handle)) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_archon_chess_engine_NativeEngine_nativeNnueInfo(
    JNIEnv* env, jobject, jlong handle) {
    char buf[512]{};
    archon_nnue_info(from_handle(handle), buf, sizeof(buf));
    return env->NewStringUTF(buf);
}

} // extern "C"

#endif // defined(__ANDROID__) && defined(ARCHON_BUILD_JNI)
