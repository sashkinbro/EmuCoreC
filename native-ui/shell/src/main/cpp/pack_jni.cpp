// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "emucorec/extract/pack_extractor.h"

#include <jni.h>
#include <string>

namespace {

std::string jstr_to_utf8(JNIEnv* env, jstring js) {
    if (!js) return {};
    const char* chars = env->GetStringUTFChars(js, nullptr);
    if (!chars) return {};
    std::string out(chars);
    env->ReleaseStringUTFChars(js, chars);
    return out;
}

}  // namespace

extern "C" {

JNIEXPORT jint JNICALL
Java_com_sbro_emucorec_nativeui_Ps3FirmwarePack_nativeExtractorRevision(JNIEnv*, jclass) {
    return emucorec::extract::kExtractorRevision;
}

JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorec_nativeui_Ps3FirmwarePack_nativeSourcesPresent(JNIEnv* env, jclass, jstring ps3Root) {
    std::string root = jstr_to_utf8(env, ps3Root);
    return emucorec::extract::firmware_present(root) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jstring JNICALL
Java_com_sbro_emucorec_nativeui_Ps3FirmwarePack_nativeExtractPack(
    JNIEnv* env,
    jclass,
    jstring ps3Root,
    jstring outDir,
    jobject callback) {
    std::string root = jstr_to_utf8(env, ps3Root);
    std::string out = jstr_to_utf8(env, outDir);

    jmethodID onProgress = nullptr;
    if (callback) {
        jclass cls = env->GetObjectClass(callback);
        if (cls) {
            onProgress = env->GetMethodID(cls, "onProgress", "(ILjava/lang/String;)V");
            env->DeleteLocalRef(cls);
        }
    }

    auto res = emucorec::extract::extract_pack(
        root, out,
        [&](int percent, const char* stage) {
            if (callback && onProgress) {
                jstring jstage = env->NewStringUTF(stage ? stage : "");
                env->CallVoidMethod(callback, onProgress, static_cast<jint>(percent), jstage);
                env->DeleteLocalRef(jstage);
            }
        });

    if (res.ok) return nullptr;
    return env->NewStringUTF(res.error.empty() ? "Extraction failed" : res.error.c_str());
}

}  // extern "C"
