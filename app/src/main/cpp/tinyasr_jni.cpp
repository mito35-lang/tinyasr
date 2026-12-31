#include <jni.h>
#include <string>
#include <exception>
#include "asr_core.h"

namespace {

struct Str {
    JNIEnv *env;
    jstring js;
    const char *c;
    Str(JNIEnv *e, jstring s) : env(e), js(s), c(e->GetStringUTFChars(s, nullptr)) {}
    ~Str() { env->ReleaseStringUTFChars(js, c); }
};

jbyteArray toBytes(JNIEnv *env, const std::string &s) {
    jbyteArray out = env->NewByteArray(static_cast<jsize>(s.size()));
    env->SetByteArrayRegion(out, 0, static_cast<jsize>(s.size()),
                            reinterpret_cast<const jbyte *>(s.data()));
    return out;
}

void throwJava(JNIEnv *env, const char *message) {
    env->ThrowNew(env->FindClass("java/lang/IllegalStateException"), message);
}

} // namespace

extern "C" {

JNIEXPORT jbyteArray JNICALL
Java_com_tinyasr_whatsapp_engine_TinyAsrEngine_nativeDetectLanguage(
        JNIEnv *env, jobject, jstring lid, jstring vad, jstring pcm, jstring candidates) {
    Str l(env, lid), v(env, vad), p(env, pcm), c(env, candidates);
    try {
        return toBytes(env, detectLanguage(l.c, v.c, p.c, c.c));
    } catch (const std::exception &e) {
        throwJava(env, e.what());
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_tinyasr_whatsapp_engine_TinyAsrEngine_nativeTranscribe(
        JNIEnv *env, jobject, jstring asr, jstring vad, jstring pcm, jstring lang, jint threads) {
    Str a(env, asr), v(env, vad), p(env, pcm), l(env, lang);
    try {
        return toBytes(env, transcribeFile(a.c, v.c, p.c, l.c, threads));
    } catch (const std::exception &e) {
        throwJava(env, e.what());
        return nullptr;
    }
}

} // extern "C"
