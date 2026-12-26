// SPDX-FileCopyrightText: 2026 EmuCore Team
// SPDX-License-Identifier: GPL-2.0-or-later

#include "ps3_xmb_renderer.h"
#include "third_party/at3_standalone/at3_decoder.h"

#include <android/log.h>
#include <jni.h>
#include <chrono>
#include <cstring>
#include <memory>
#include <mutex>
#include <unordered_map>

namespace {

JavaVM* g_vm = nullptr;
jclass g_host_cls = nullptr;
jmethodID g_mid_sound = nullptr;
jmethodID g_mid_game_focus = nullptr;
jmethodID g_mid_game_sel = nullptr;
jmethodID g_mid_state_sel = nullptr;
jmethodID g_mid_del_game = nullptr;
jmethodID g_mid_del_save = nullptr;
jmethodID g_mid_del_state = nullptr;
jmethodID g_mid_installer = nullptr;
jmethodID g_mid_fw_update = nullptr;
jmethodID g_mid_browser = nullptr;
jmethodID g_mid_settings = nullptr;
jmethodID g_mid_exit = nullptr;
jmethodID g_mid_raster = nullptr;

std::mutex g_renderer_mtx;
std::shared_ptr<ps3xmb::Ps3XmbRenderer> g_renderer;
std::chrono::steady_clock::time_point g_start_time = std::chrono::steady_clock::now();

std::shared_ptr<ps3xmb::Ps3XmbRenderer> get_renderer() {
    std::lock_guard<std::mutex> lock(g_renderer_mtx);
    return g_renderer;
}

JNIEnv* get_env(bool& attached) {
    attached = false;
    if (!g_vm) return nullptr;
    JNIEnv* env = nullptr;
    if (g_vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) == JNI_OK) return env;
    if (g_vm->AttachCurrentThread(&env, nullptr) == JNI_OK) {
        attached = true;
        return env;
    }
    return nullptr;
}

std::string j2s(JNIEnv* env, jstring s) {
    if (!s) return {};
    const char* c = env->GetStringUTFChars(s, nullptr);
    if (!c) return {};
    std::string out(c);
    env->ReleaseStringUTFChars(s, c);
    return out;
}

}  // namespace

namespace ps3xmb {

void host_play_sound(SoundId id) {
    if (!g_host_cls || !g_mid_sound) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_sound, static_cast<jint>(id));
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_game_focused(int index) {
    if (!g_host_cls || !g_mid_game_focus) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_game_focus, static_cast<jint>(index));
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_game_selected(int index) {
    if (!g_host_cls || !g_mid_game_sel) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_game_sel, static_cast<jint>(index));
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_save_state_selected(int index) {
    if (!g_host_cls || !g_mid_state_sel) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_state_sel, static_cast<jint>(index));
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_delete_game(int index) {
    if (!g_host_cls || !g_mid_del_game) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_del_game, static_cast<jint>(index));
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_delete_save_data(int index) {
    if (!g_host_cls || !g_mid_del_save) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_del_save, static_cast<jint>(index));
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_delete_save_state(int index) {
    if (!g_host_cls || !g_mid_del_state) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_del_state, static_cast<jint>(index));
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_open_installer() {
    if (!g_host_cls || !g_mid_installer) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_installer);
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_open_firmware_update() {
    if (!g_host_cls || !g_mid_fw_update) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_fw_update);
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_open_browser(const std::string& url) {
    if (!g_host_cls || !g_mid_browser) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) {
        jstring ju = env->NewStringUTF(url.c_str());
        env->CallStaticVoidMethod(g_host_cls, g_mid_browser, ju);
        env->DeleteLocalRef(ju);
    }
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_settings_changed(const XmbSettings& s) {
    if (!g_host_cls || !g_mid_settings) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) {
        jint vals[16] = {
            s.theme_style, s.color_index, s.bg_mode, s.wave_mode,
            s.sparkles ? 1 : 0, s.key_tone ? 1 : 0, s.coldboot_sound ? 1 : 0, s.game_bgm ? 1 : 0,
            s.date_format, s.time_24h ? 1 : 0, s.swap_confirm ? 1 : 0, s.power_save_dim,
            s.aspect_mode, s.touch_controls ? 1 : 0, s.language_index, s.safe_area_pct
        };
        jintArray arr = env->NewIntArray(16);
        env->SetIntArrayRegion(arr, 0, 16, vals);
        env->CallStaticVoidMethod(g_host_cls, g_mid_settings, arr);
        env->DeleteLocalRef(arr);
    }
    if (att && g_vm) g_vm->DetachCurrentThread();
}

void host_exit_requested() {
    if (!g_host_cls || !g_mid_exit) return;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (env) env->CallStaticVoidMethod(g_host_cls, g_mid_exit);
    if (att && g_vm) g_vm->DetachCurrentThread();
}

bool rasterize_shaped_line_host(
    const std::string& text,
    int font_px,
    bool bold,
    int max_width_px,
    int& out_w,
    int& out_h,
    std::vector<uint8_t>& out_rgba) {
    out_w = out_h = 0;
    out_rgba.clear();
    if (!g_host_cls || !g_mid_raster) return false;
    bool att = false;
    JNIEnv* env = get_env(att);
    if (!env) return false;

    jstring jtext = env->NewStringUTF(text.c_str());
    jintArray meta = env->NewIntArray(2);
    jbyteArray bytes = static_cast<jbyteArray>(
        env->CallStaticObjectMethod(g_host_cls, g_mid_raster, jtext, font_px, bold ? JNI_TRUE : JNI_FALSE, max_width_px, meta));
    env->DeleteLocalRef(jtext);
    bool ok = false;
    if (bytes) {
        jint wh[2] = {0, 0};
        env->GetIntArrayRegion(meta, 0, 2, wh);
        jsize len = env->GetArrayLength(bytes);
        if (wh[0] > 0 && wh[1] > 0 && len == wh[0] * wh[1] * 4) {
            out_w = wh[0];
            out_h = wh[1];
            out_rgba.resize(static_cast<size_t>(len));
            env->GetByteArrayRegion(bytes, 0, len, reinterpret_cast<jbyte*>(out_rgba.data()));
            ok = true;
        }
        env->DeleteLocalRef(bytes);
    }
    env->DeleteLocalRef(meta);
    if (att && g_vm) g_vm->DetachCurrentThread();
    return ok;
}

}  // namespace ps3xmb

extern "C" {

JNIEXPORT jint JNI_OnLoad(JavaVM* vm, void*) {
    g_vm = vm;
    JNIEnv* env = nullptr;
    if (vm->GetEnv(reinterpret_cast<void**>(&env), JNI_VERSION_1_6) != JNI_OK) return JNI_VERSION_1_6;
    jclass local = env->FindClass("com/sbro/emucorec/nativeui/Ps3XmbHost");
    if (local) {
        g_host_cls = static_cast<jclass>(env->NewGlobalRef(local));
        env->DeleteLocalRef(local);
        g_mid_sound      = env->GetStaticMethodID(g_host_cls, "onPlaySound", "(I)V");
        g_mid_game_focus = env->GetStaticMethodID(g_host_cls, "onGameFocused", "(I)V");
        g_mid_game_sel   = env->GetStaticMethodID(g_host_cls, "onGameSelected", "(I)V");
        g_mid_state_sel  = env->GetStaticMethodID(g_host_cls, "onSaveStateSelected", "(I)V");
        g_mid_del_game   = env->GetStaticMethodID(g_host_cls, "onDeleteGame", "(I)V");
        g_mid_del_save   = env->GetStaticMethodID(g_host_cls, "onDeleteSaveData", "(I)V");
        g_mid_del_state  = env->GetStaticMethodID(g_host_cls, "onDeleteSaveState", "(I)V");
        g_mid_installer  = env->GetStaticMethodID(g_host_cls, "onOpenInstaller", "()V");
        g_mid_fw_update  = env->GetStaticMethodID(g_host_cls, "onOpenFirmwareUpdate", "()V");
        g_mid_browser    = env->GetStaticMethodID(g_host_cls, "onOpenBrowser", "(Ljava/lang/String;)V");
        g_mid_settings   = env->GetStaticMethodID(g_host_cls, "onSettingsChanged", "([I)V");
        g_mid_exit       = env->GetStaticMethodID(g_host_cls, "onExitRequested", "()V");
        g_mid_raster     = env->GetStaticMethodID(g_host_cls, "rasterizeTextLine", "(Ljava/lang/String;IZI[I)[B");
    }
    return JNI_VERSION_1_6;
}

JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeInit(JNIEnv* env, jclass, jstring resourceRoot) {
    g_start_time = std::chrono::steady_clock::now();
    auto r = std::make_shared<ps3xmb::Ps3XmbRenderer>();
    if (!r->init(j2s(env, resourceRoot))) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(g_renderer_mtx);
    g_renderer = std::move(r);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeResize(JNIEnv*, jclass, jint w, jint h) {
    if (auto r = get_renderer()) r->resize(w, h);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetSafeArea(JNIEnv*, jclass, jfloat l, jfloat t, jfloat r_, jfloat b) {
    if (auto r = get_renderer()) r->set_safe_area(l, t, r_, b);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeDraw(JNIEnv*, jclass) {
    auto r = get_renderer();
    if (!r) return;
    float elapsed = std::chrono::duration<float>(std::chrono::steady_clock::now() - g_start_time).count();
    r->draw(elapsed);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeShutdown(JNIEnv*, jclass) {
    std::shared_ptr<ps3xmb::Ps3XmbRenderer> old;
    {
        std::lock_guard<std::mutex> lock(g_renderer_mtx);
        old = std::move(g_renderer);
    }
    if (old) old->shutdown();
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeKey(JNIEnv*, jclass, jint code) {
    if (auto r = get_renderer()) r->key_pressed(static_cast<ps3xmb::KeyCode>(code));
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeTouchTap(JNIEnv*, jclass, jfloat nx, jfloat ny) {
    if (auto r = get_renderer()) r->touch_tap(nx, ny);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeTouchSwipe(JNIEnv*, jclass, jint dir) {
    if (auto r = get_renderer()) r->touch_swipe(dir);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetStrings(
    JNIEnv* env, jclass, jobjectArray keys, jobjectArray values) {
    auto r = get_renderer();
    if (!r || !keys || !values) return;
    jsize n = env->GetArrayLength(keys);
    std::unordered_map<std::string, std::string> map;
    map.reserve(n);
    for (jsize i = 0; i < n; ++i) {
        auto jk = static_cast<jstring>(env->GetObjectArrayElement(keys, i));
        auto jv = static_cast<jstring>(env->GetObjectArrayElement(values, i));
        map[j2s(env, jk)] = j2s(env, jv);
        env->DeleteLocalRef(jk);
        env->DeleteLocalRef(jv);
    }
    r->set_strings(map);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetGames(
    JNIEnv* env, jclass,
    jobjectArray titleIds, jobjectArray titles, jobjectArray versions,
    jobjectArray subtitles, jobjectArray iconPaths, jobjectArray pic0Paths,
    jobjectArray pic1Paths, jobjectArray sizeStrs, jobjectArray updatedStrs) {
    auto r = get_renderer();
    if (!r || !titleIds) return;
    jsize n = env->GetArrayLength(titleIds);
    std::vector<ps3xmb::GameEntry> list;
    list.reserve(n);
    auto get_s = [&](jobjectArray arr, jsize i) -> std::string {
        if (!arr) return {};
        auto js = static_cast<jstring>(env->GetObjectArrayElement(arr, i));
        std::string s = j2s(env, js);
        env->DeleteLocalRef(js);
        return s;
    };
    for (jsize i = 0; i < n; ++i) {
        ps3xmb::GameEntry g;
        g.title_id = get_s(titleIds, i);
        g.title = get_s(titles, i);
        g.version = get_s(versions, i);
        g.subtitle = get_s(subtitles, i);
        g.icon_path = get_s(iconPaths, i);
        g.pic0_path = get_s(pic0Paths, i);
        g.pic1_path = get_s(pic1Paths, i);
        g.size_str = get_s(sizeStrs, i);
        g.updated_str = get_s(updatedStrs, i);
        list.push_back(std::move(g));
    }
    r->set_games(list);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetTrophies(
    JNIEnv* env, jclass,
    jobjectArray commIds, jobjectArray titles, jobjectArray iconPaths,
    jintArray counts, jobjectArray packedItems) {
    auto r = get_renderer();
    if (!r || !commIds) return;
    jsize n = env->GetArrayLength(commIds);
    std::vector<ps3xmb::TrophyGameEntry> list;
    list.reserve(n);
    auto get_s = [&](jobjectArray arr, jsize i) -> std::string {
        if (!arr) return {};
        auto js = static_cast<jstring>(env->GetObjectArrayElement(arr, i));
        std::string s = j2s(env, js);
        env->DeleteLocalRef(js);
        return s;
    };
    std::vector<jint> cbuf(static_cast<size_t>(n) * 6, 0);
    if (counts) env->GetIntArrayRegion(counts, 0, n * 6, cbuf.data());
    for (jsize i = 0; i < n; ++i) {
        ps3xmb::TrophyGameEntry tg;
        tg.comm_id = get_s(commIds, i);
        tg.title = get_s(titles, i);
        tg.icon_path = get_s(iconPaths, i);
        tg.plat = cbuf[i * 6 + 0];
        tg.gold = cbuf[i * 6 + 1];
        tg.silver = cbuf[i * 6 + 2];
        tg.bronze = cbuf[i * 6 + 3];
        tg.unlocked = cbuf[i * 6 + 4];
        tg.total = cbuf[i * 6 + 5];
        // Parse packed newline-separated trophy items: grade\thidden\tunlocked\tname\tdetail\tdate\ticonPath
        std::string raw = get_s(packedItems, i);
        size_t pos = 0;
        while (pos < raw.size()) {
            size_t nl = raw.find('\n', pos);
            std::string line = (nl == std::string::npos) ? raw.substr(pos) : raw.substr(pos, nl - pos);
            if (!line.empty()) {
                ps3xmb::TrophyEntry te;
                std::vector<std::string> cols;
                size_t p = 0;
                while (true) {
                    size_t tb = line.find('\t', p);
                    cols.push_back(tb == std::string::npos ? line.substr(p) : line.substr(p, tb - p));
                    if (tb == std::string::npos) break;
                    p = tb + 1;
                }
                if (cols.size() >= 7) {
                    te.grade = std::atoi(cols[0].c_str());
                    te.hidden = cols[1] == "1";
                    te.unlocked = cols[2] == "1";
                    te.name = cols[3];
                    te.detail = cols[4];
                    te.unlocked_str = cols[5];
                    te.icon_path = cols[6];
                    tg.trophies.push_back(std::move(te));
                }
            }
            if (nl == std::string::npos) break;
            pos = nl + 1;
        }
        list.push_back(std::move(tg));
    }
    r->set_trophies(list);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetSaveData(
    JNIEnv* env, jclass,
    jobjectArray ids, jobjectArray titles, jobjectArray iconPaths,
    jobjectArray sizes, jobjectArray dates) {
    auto r = get_renderer();
    if (!r || !ids) return;
    jsize n = env->GetArrayLength(ids);
    auto get_s = [&](jobjectArray arr, jsize i) -> std::string {
        if (!arr) return {};
        auto js = static_cast<jstring>(env->GetObjectArrayElement(arr, i));
        std::string s = j2s(env, js);
        env->DeleteLocalRef(js);
        return s;
    };
    std::vector<ps3xmb::SaveDataEntry> list;
    list.reserve(n);
    for (jsize i = 0; i < n; ++i) {
        list.push_back({get_s(ids, i), get_s(titles, i), get_s(iconPaths, i), get_s(sizes, i), get_s(dates, i)});
    }
    r->set_save_data(list);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetSaveStates(
    JNIEnv* env, jclass,
    jobjectArray titleIds, jobjectArray titles, jobjectArray slotLabels,
    jobjectArray thumbPaths, jobjectArray sizes, jobjectArray dates, jintArray slots) {
    auto r = get_renderer();
    if (!r || !titleIds) return;
    jsize n = env->GetArrayLength(titleIds);
    auto get_s = [&](jobjectArray arr, jsize i) -> std::string {
        if (!arr) return {};
        auto js = static_cast<jstring>(env->GetObjectArrayElement(arr, i));
        std::string s = j2s(env, js);
        env->DeleteLocalRef(js);
        return s;
    };
    std::vector<jint> sbuf(n, 0);
    if (slots) env->GetIntArrayRegion(slots, 0, n, sbuf.data());
    std::vector<ps3xmb::SaveStateEntry> list;
    list.reserve(n);
    for (jsize i = 0; i < n; ++i) {
        list.push_back({get_s(titleIds, i), get_s(titles, i), get_s(slotLabels, i),
                        get_s(thumbPaths, i), get_s(sizes, i), get_s(dates, i), sbuf[i]});
    }
    r->set_save_states(list);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetSettings(JNIEnv* env, jclass, jintArray arr) {
    auto r = get_renderer();
    if (!r || !arr || env->GetArrayLength(arr) < 16) return;
    jint v[16];
    env->GetIntArrayRegion(arr, 0, 16, v);
    ps3xmb::XmbSettings s;
    s.theme_style = v[0];
    s.color_index = v[1];
    s.bg_mode = v[2];
    s.wave_mode = v[3];
    s.sparkles = v[4] != 0;
    s.key_tone = v[5] != 0;
    s.coldboot_sound = v[6] != 0;
    s.game_bgm = v[7] != 0;
    s.date_format = v[8];
    s.time_24h = v[9] != 0;
    s.swap_confirm = v[10] != 0;
    s.power_save_dim = v[11];
    s.aspect_mode = v[12];
    s.touch_controls = v[13] != 0;
    s.language_index = v[14];
    s.safe_area_pct = v[15];
    r->set_settings(s);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetStatus(
    JNIEnv* env, jclass, jint bat, jboolean chg, jboolean wifi, jboolean bt, jboolean muted,
    jstring user, jstring freeSpace) {
    if (auto r = get_renderer()) r->set_status(bat, chg, wifi, bt, muted, j2s(env, user), j2s(env, freeSpace));
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetSystemInfo(
    JNIEnv* env, jclass, jstring appVer, jstring fwVer, jstring devInfo, jstring storageInfo) {
    if (auto r = get_renderer()) r->set_system_info(j2s(env, appVer), j2s(env, fwVer), j2s(env, devInfo), j2s(env, storageInfo));
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetTouchMode(JNIEnv*, jclass, jboolean active, jboolean tutorial) {
    if (auto r = get_renderer()) r->set_touch_mode(active, tutorial);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetLoading(JNIEnv* env, jclass, jboolean loading, jfloat progress, jstring label) {
    if (auto r = get_renderer()) r->set_loading_mode(loading, progress, j2s(env, label));
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeTriggerTransition(JNIEnv*, jclass, jint kind) {
    if (auto r = get_renderer()) r->trigger_transition(kind);
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeShowToast(JNIEnv* env, jclass, jstring msg) {
    if (auto r = get_renderer()) r->show_toast(j2s(env, msg));
}

JNIEXPORT void JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeSetState(JNIEnv*, jclass, jint cat, jint item) {
    if (auto r = get_renderer()) r->set_state(cat, item);
}

JNIEXPORT jintArray JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeGetState(JNIEnv* env, jclass) {
    jintArray out = env->NewIntArray(2);
    jint pair[2] = {5, 0};
    if (auto r = get_renderer()) {
        auto st = r->get_state();
        pair[0] = st.first;
        pair[1] = st.second;
    }
    env->SetIntArrayRegion(out, 0, 2, pair);
    return out;
}

JNIEXPORT jboolean JNICALL
Java_com_sbro_emucorec_nativeui_Ps3XmbNative_nativeDecodeAt3ToWav(
    JNIEnv* env, jclass, jstring at3Path, jstring wavPath) {
    if (!at3Path || !wavPath) return JNI_FALSE;
    return xmb::DecodeAt3FileToWavFile(j2s(env, at3Path), j2s(env, wavPath)) ? JNI_TRUE : JNI_FALSE;
}

}  // extern "C"
