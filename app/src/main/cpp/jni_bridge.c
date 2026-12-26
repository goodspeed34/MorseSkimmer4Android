// SPDX-License-Identifier: GPL-3.0-or-later
#include "engine.h"

#include <jni.h>
#include <stdint.h>

#define BRIDGE(name) Java_io_github_goodspeed34_morseskimmer4android_NativeDecoder_##name
#define CHANNEL_CLASS "io/github/goodspeed34/morseskimmer4android/ChannelSnapshot"

static skimmer_engine *from_handle(jlong handle)
{
    return (skimmer_engine *)(intptr_t)handle;
}

JNIEXPORT jlong JNICALL BRIDGE(create)(JNIEnv *env, jclass type, jint sample_rate)
{
    (void)env;
    (void)type;
    return (jlong)(intptr_t)skimmer_create(sample_rate);
}

JNIEXPORT void JNICALL BRIDGE(destroy)(JNIEnv *env, jclass type, jlong handle)
{
    (void)env;
    (void)type;
    skimmer_destroy(from_handle(handle));
}

JNIEXPORT jboolean JNICALL BRIDGE(process)(JNIEnv *env, jclass type, jlong handle,
                                          jshortArray samples, jint count)
{
    (void)type;
    if (count < 0 || count > (*env)->GetArrayLength(env, samples))
        return JNI_FALSE;
    jshort *pcm = (*env)->GetShortArrayElements(env, samples, NULL);
    if (!pcm)
        return JNI_FALSE;
    int ok = skimmer_process(from_handle(handle), pcm, (size_t)count);
    (*env)->ReleaseShortArrayElements(env, samples, pcm, JNI_ABORT);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jfloatArray JNICALL BRIDGE(takeSpectrum)(JNIEnv *env, jclass type, jlong handle)
{
    (void)type;
    float db[SKIMMER_BINS];
    if (!skimmer_take_spectrum(from_handle(handle), db))
        return NULL;
    jfloatArray result = (*env)->NewFloatArray(env, SKIMMER_BINS);
    if (result)
        (*env)->SetFloatArrayRegion(env, result, 0, SKIMMER_BINS, db);
    return result;
}

JNIEXPORT jobjectArray JNICALL BRIDGE(channels)(JNIEnv *env, jclass type, jlong handle)
{
    (void)type;
    const skimmer_channel *channels;
    jclass channel_class = (*env)->FindClass(env, CHANNEL_CLASS);
    if (!channel_class)
        return NULL;
    jmethodID constructor = (*env)->GetMethodID(env, channel_class, "<init>",
                                               "(JFFFZLjava/lang/String;[J[Z)V");
    if (!constructor)
        return NULL;
    size_t count = skimmer_channels(from_handle(handle), &channels);
    jobjectArray result = (*env)->NewObjectArray(env, (jsize)count, channel_class, NULL);
    if (!result)
        return NULL;
    for (size_t i = 0; i < count; ++i) {
        const skimmer_channel *channel = &channels[i];
        vail_api *api = channel->decoder;
        int index = channel->index;
        int snr, wpm, state;
        vail_char characters[SKIMMER_TEXT_CAP];
        vail_place places[SKIMMER_TEXT_CAP];
        jsize length = vail_channel_chars(api, index, characters, SKIMMER_TEXT_CAP);
        if (length < 0 || vail_channel_places(api, index, places, SKIMMER_TEXT_CAP) != length ||
            !vail_channel_stats(api, index, &snr, &wpm, &state))
            return NULL;
        jchar text[SKIMMER_TEXT_CAP];
        jlong ordinals[SKIMMER_TEXT_CAP];
        jboolean callsigns[SKIMMER_TEXT_CAP];
        for (jsize j = 0; j < length; ++j) {
            text[j] = characters[j].ch;
            callsigns[j] = characters[j].wordType == VAIL_WORD_CALL;
            ordinals[j] = places[j].frame;
        }
        jstring message = (*env)->NewString(env, text, length);
        if (!message)
            return NULL;
        jlongArray positions = (*env)->NewLongArray(env, length);
        if (!positions)
            return NULL;
        jbooleanArray highlighted = (*env)->NewBooleanArray(env, length);
        if (!highlighted)
            return NULL;
        if (length) {
            (*env)->SetLongArrayRegion(env, positions, 0, length, ordinals);
            (*env)->SetBooleanArrayRegion(env, highlighted, 0, length, callsigns);
        }
        jboolean decoding = state == API_STATE_DECODING ||
                            state == API_STATE_LOCKED_DECODING;
        jobject value = (*env)->NewObject(env, channel_class, constructor, (jlong)channel->id,
                                         channel->frequency, (float)snr, (float)wpm,
                                         (jint)decoding, message, positions, highlighted);
        (*env)->DeleteLocalRef(env, message);
        (*env)->DeleteLocalRef(env, positions);
        (*env)->DeleteLocalRef(env, highlighted);
        if (!value)
            return NULL;
        (*env)->SetObjectArrayElement(env, result, (jsize)i, value);
        (*env)->DeleteLocalRef(env, value);
        if ((*env)->ExceptionCheck(env))
            return NULL;
    }
    return result;
}

JNIEXPORT jboolean JNICALL BRIDGE(flush)(JNIEnv *env, jclass type, jlong handle)
{
    (void)env;
    (void)type;
    skimmer_flush(from_handle(handle));
    return JNI_TRUE;
}
