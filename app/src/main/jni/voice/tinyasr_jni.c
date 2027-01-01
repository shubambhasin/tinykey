/* JNI bridge between helium314.keyboard.voice.TinyAsr and the tinyasr speech recognition library
 * (https://github.com/dkaraush/tinyasr, Apache-2.0), linked from prebuilt/<abi>/libtinyasr.a. */
#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdio.h>
#include <string.h>
#include "tinyasr.h"

#define VOICE(name) Java_helium314_keyboard_voice_TinyAsr_##name

static void throw_error(JNIEnv *env, const char *message) {
    jclass type = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (type != NULL) (*env)->ThrowNew(env, type, message);
}

/* The library's JSON is UTF-8, which NewStringUTF does not take for every character: hand back the bytes. */
static jbyteArray to_bytes(JNIEnv *env, const char *json) {
    if (json == NULL) return NULL;
    jsize length = (jsize) strlen(json);
    jbyteArray bytes = (*env)->NewByteArray(env, length);
    if (bytes != NULL) (*env)->SetByteArrayRegion(env, bytes, 0, length, (const jbyte *) json);
    return bytes;
}

/* Pins the calling thread to the phone's fastest cores and returns how many there are (0: unknown, not pinned).
 * The library is fastest on those cores alone; from the recipe in tinyasr.h. */
JNIEXPORT jint JNICALL VOICE(nativePinToBigCores)(JNIEnv *env, jclass type) {
    int capacity[CPU_SETSIZE], count = 0, highest = 0, big = 0;
    for (; count < CPU_SETSIZE; count++) {
        char path[64];
        snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d/cpu_capacity", count);
        FILE *file = fopen(path, "r");
        if (file == NULL) break;
        if (fscanf(file, "%d", &capacity[count]) != 1) capacity[count] = 0;
        fclose(file);
        if (capacity[count] > highest) highest = capacity[count];
    }
    cpu_set_t set;
    CPU_ZERO(&set);
    for (int i = 0; i < count; i++) {
        if (highest > 0 && capacity[i] * 10 >= highest * 9) {
            CPU_SET(i, &set);
            big++;
        }
    }
    if (big > 0) sched_setaffinity(0, sizeof set, &set);
    return big;
}

JNIEXPORT jlong JNICALL VOICE(nativeLoad)(JNIEnv *env, jclass type, jstring modelPath, jstring voiceDetectorPath,
                                          jint threads) {
    const char *model = (*env)->GetStringUTFChars(env, modelPath, NULL);
    const char *voice_detector = (*env)->GetStringUTFChars(env, voiceDetectorPath, NULL);
    char error[512] = "";
    tinyasr_models *models = tinyasr_load_file(model, voice_detector, error, sizeof error);
    (*env)->ReleaseStringUTFChars(env, modelPath, model);
    (*env)->ReleaseStringUTFChars(env, voiceDetectorPath, voice_detector);
    if (models == NULL) {
        throw_error(env, error[0] ? error : "could not load the speech model");
        return 0;
    }
    if (threads > 1) tinyasr_set_threads(models, (uint32_t) threads);
    return (jlong) (intptr_t) models;
}

JNIEXPORT void JNICALL VOICE(nativeFree)(JNIEnv *env, jclass type, jlong models) {
    tinyasr_free((tinyasr_models *) (intptr_t) models);
}

JNIEXPORT jlong JNICALL VOICE(nativeStartSession)(JNIEnv *env, jclass type, jlong models, jstring languageCode) {
    const char *language = (*env)->GetStringUTFChars(env, languageCode, NULL);
    char error[512] = "";
    tinyasr_session *session =
            tinyasr_session_new((tinyasr_models *) (intptr_t) models, language, NULL, 0, 0, error, sizeof error);
    (*env)->ReleaseStringUTFChars(env, languageCode, language);
    if (session == NULL) throw_error(env, error[0] ? error : "could not start recognition");
    return (jlong) (intptr_t) session;
}

/* 16 kHz mono samples in, a JSON array of events out (see tinyasr.h). */
JNIEXPORT jbyteArray JNICALL VOICE(nativePush)(JNIEnv *env, jclass type, jlong session, jfloatArray samples,
                                               jint count) {
    jfloat *pcm = (*env)->GetFloatArrayElements(env, samples, NULL);
    const char *json = tinyasr_session_push((tinyasr_session *) (intptr_t) session, pcm, (size_t) count);
    (*env)->ReleaseFloatArrayElements(env, samples, pcm, JNI_ABORT);
    return to_bytes(env, json);
}

/* Ends the session, returns its last events and frees it. */
JNIEXPORT jbyteArray JNICALL VOICE(nativeFinishSession)(JNIEnv *env, jclass type, jlong session) {
    tinyasr_session *s = (tinyasr_session *) (intptr_t) session;
    jbyteArray events = to_bytes(env, tinyasr_session_finish(s));
    tinyasr_session_free(s);
    return events;
}
