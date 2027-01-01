/* JNI bridge between helium314.keyboard.voice.TinyAsr and the tinyasr speech recognition library
 * (https://github.com/dkaraush/tinyasr, Apache-2.0), linked from prebuilt/<abi>/libtinyasr.a. */
#define _GNU_SOURCE
#include <jni.h>
#include <sched.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include "tinyasr.h"
#include "tinylid.h"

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

/* How fast core `cpu` is, compared with the phone's others: its cpu_capacity, or on older kernels that lack it
 * (Linux 4.9, e.g. Snapdragon 845 phones) its highest clock speed. -1 when there is no such core. */
static int core_speed(int cpu) {
    static const char *const sources[] = {
            "/sys/devices/system/cpu/cpu%d/cpu_capacity",
            "/sys/devices/system/cpu/cpu%d/cpufreq/cpuinfo_max_freq",
    };
    char path[96];
    snprintf(path, sizeof path, "/sys/devices/system/cpu/cpu%d", cpu);
    FILE *core = fopen(path, "r");
    if (core == NULL) return -1;
    fclose(core);
    for (size_t i = 0; i < sizeof sources / sizeof sources[0]; i++) {
        snprintf(path, sizeof path, sources[i], cpu);
        FILE *file = fopen(path, "r");
        if (file == NULL) continue;
        int speed = 0;
        int read = fscanf(file, "%d", &speed);
        fclose(file);
        if (read == 1 && speed > 0) return speed;
    }
    return 0;   /* the core exists, its speed is unknown */
}

/* Pins the calling thread to the phone's fastest cores and returns how many there are (0: unknown, not pinned).
 * The library is fastest on those cores alone; from the recipe in tinyasr.h, which reads cpu_capacity only and
 * does not look at what the app is allowed. Returns the fast cores this thread may run on. */
JNIEXPORT jint JNICALL VOICE(nativePinToBigCores)(JNIEnv *env, jclass type) {
    int capacity[CPU_SETSIZE], count = 0, highest = 0, big = 0;
    for (; count < CPU_SETSIZE; count++) {
        capacity[count] = core_speed(count);
        if (capacity[count] < 0) break;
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
    if (big == 0) return 0;
    sched_setaffinity(0, sizeof set, &set);
    /* Android may keep some of those cores from the app (a screen that is off, battery saver): count the ones it
     * really got, so that the library does not start more threads than there are cores for them. */
    cpu_set_t allowed;
    CPU_ZERO(&allowed);
    if (sched_getaffinity(0, sizeof allowed, &allowed) != 0) return big;
    int usable = 0;
    for (int i = 0; i < count; i++) {
        if (CPU_ISSET(i, &set) && CPU_ISSET(i, &allowed)) usable++;
    }
    return usable > 0 ? usable : big;
}

JNIEXPORT jlong JNICALL VOICE(nativeLoad)(JNIEnv *env, jclass type, jstring modelPath, jstring voiceDetectorPath,
                                          jint threads) {
    const char *model = (*env)->GetStringUTFChars(env, modelPath, NULL);
    const char *voice_detector = (*env)->GetStringUTFChars(env, voiceDetectorPath, NULL);
    char error[512] = "";
    /* A NULL here means the VM is out of memory and has an exception pending; tinyasr then fails the load. */
    tinyasr_models *models =
            model != NULL && voice_detector != NULL ? tinyasr_load_file(model, voice_detector, error, sizeof error) : NULL;
    if (model != NULL) (*env)->ReleaseStringUTFChars(env, modelPath, model);
    if (voice_detector != NULL) (*env)->ReleaseStringUTFChars(env, voiceDetectorPath, voice_detector);
    if (models == NULL && (*env)->ExceptionCheck(env)) return 0;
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

/* beam: width of the full-context passes (0: the library's default, 4; 1: greedy, fastest). lowCpu: the library's
 * lighter mode for slow phones. */
JNIEXPORT jlong JNICALL VOICE(nativeStartSession)(JNIEnv *env, jclass type, jlong models, jstring languageCode,
                                                  jint beam, jboolean lowCpu) {
    const char *language = (*env)->GetStringUTFChars(env, languageCode, NULL);
    if (language == NULL) return 0;   /* out of memory; the exception is pending */
    char error[512] = "";
    tinyasr_session *session =
            tinyasr_session_new((tinyasr_models *) (intptr_t) models, language, NULL, (uint32_t) beam, lowCpu ? 1 : 0, error,
                                sizeof error);
    (*env)->ReleaseStringUTFChars(env, languageCode, language);
    if (session == NULL) throw_error(env, error[0] ? error : "could not start recognition");
    return (jlong) (intptr_t) session;
}

/* 16 kHz mono samples in, a JSON array of events out (see tinyasr.h). */
JNIEXPORT jbyteArray JNICALL VOICE(nativePush)(JNIEnv *env, jclass type, jlong session, jfloatArray samples,
                                               jint count) {
    jfloat *pcm = (*env)->GetFloatArrayElements(env, samples, NULL);
    if (pcm == NULL) return NULL;   /* out of memory; the exception is pending */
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

/* Drops a session without asking for its last words: for when its text is being thrown away. */
JNIEXPORT void JNICALL VOICE(nativeDiscardSession)(JNIEnv *env, jclass type, jlong session) {
    tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}

/* ---- Spoken language identification (tinylid, part of the same library) ---- */

static int read_file(const char *path, uint8_t **bytes, size_t *length) {
    FILE *file = fopen(path, "rb");
    if (file == NULL) return 0;
    fseek(file, 0, SEEK_END);
    long size = ftell(file);
    fseek(file, 0, SEEK_SET);
    *bytes = size > 0 ? malloc((size_t) size) : NULL;
    int ok = *bytes != NULL && fread(*bytes, 1, (size_t) size, file) == (size_t) size;
    fclose(file);
    if (!ok) {
        free(*bytes);
        *bytes = NULL;
        return 0;
    }
    *length = (size_t) size;
    return 1;
}

/* Loads tinylid.bin, with the voice detector so that it hears only speech. Returns 0 when a file cannot be used. */
JNIEXPORT jlong JNICALL VOICE(nativeLoadLanguageId)(JNIEnv *env, jclass type, jstring modelPath,
                                                    jstring voiceDetectorPath, jint threads) {
    const char *model_path = (*env)->GetStringUTFChars(env, modelPath, NULL);
    const char *voice_path = (*env)->GetStringUTFChars(env, voiceDetectorPath, NULL);
    uint8_t *bytes = NULL, *voice = NULL;
    size_t length = 0, voice_length = 0;
    TinylidModel *model = NULL;
    if (model_path != NULL && read_file(model_path, &bytes, &length)) model = tinylid_load(bytes, length);
    if (model != NULL && voice_path != NULL && read_file(voice_path, &voice, &voice_length)) {
        tinylid_set_vad(model, voice, voice_length);
    }
    if (model != NULL && threads > 1) tinylid_set_threads(model, (uint32_t) threads);
    free(bytes);   /* tinylid copies what it needs */
    free(voice);
    if (model_path != NULL) (*env)->ReleaseStringUTFChars(env, modelPath, model_path);
    if (voice_path != NULL) (*env)->ReleaseStringUTFChars(env, voiceDetectorPath, voice_path);
    return (jlong) (intptr_t) model;
}

/* Which of the comma-separated candidate codes is spoken in the samples. Returns "code confidence" (confidence
 * 0...1), or NULL when the samples hold no speech. */
JNIEXPORT jstring JNICALL VOICE(nativeDetectLanguage)(JNIEnv *env, jclass type, jlong languageId,
                                                      jfloatArray samples, jint count, jstring candidateCodes) {
    const char *candidates = (*env)->GetStringUTFChars(env, candidateCodes, NULL);
    jfloat *pcm = candidates != NULL ? (*env)->GetFloatArrayElements(env, samples, NULL) : NULL;
    char code[32] = "";
    float confidence = 0;
    int found = pcm == NULL ? 0 : tinylid_detect((TinylidModel *) (intptr_t) languageId, pcm, (size_t) count,
                                                 candidates, code, sizeof code, &confidence);
    if (pcm != NULL) (*env)->ReleaseFloatArrayElements(env, samples, pcm, JNI_ABORT);
    if (candidates != NULL) (*env)->ReleaseStringUTFChars(env, candidateCodes, candidates);
    if (found != 1) return NULL;
    char result[64];
    snprintf(result, sizeof result, "%s %.3f", code, confidence);
    return (*env)->NewStringUTF(env, result);   /* language codes are plain ASCII */
}
