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
    morsedec_decoder_t *decoder = skimmer_decoder(from_handle(handle));
    jclass channel_class = (*env)->FindClass(env, CHANNEL_CLASS);
    if (!channel_class)
        return NULL;
    jmethodID constructor = (*env)->GetMethodID(env, channel_class, "<init>",
                                               "(JFFFZLjava/lang/String;[J[Z)V");
    if (!constructor)
        return NULL;
    size_t count = md_get_channel_count(decoder);
    jobjectArray result = (*env)->NewObjectArray(env, (jsize)count, channel_class, NULL);
    if (!result)
        return NULL;
    for (size_t i = 0; i < count; ++i) {
        struct morsedec_channel channel;
        const struct morsedec_character *characters;
        size_t character_count;
        if (!md_get_channel(decoder, i, &channel) ||
            !md_get_characters(decoder, channel.id, &characters, &character_count))
            return NULL;
        jchar text[3 * MORSEDEC_MESSAGE_CAPACITY];
        jlong ordinals[3 * MORSEDEC_MESSAGE_CAPACITY];
        jboolean callsigns[3 * MORSEDEC_MESSAGE_CAPACITY];
        jsize length = 0;
        for (size_t j = 0; j < character_count; ++j) {
            const struct morsedec_character *character = &characters[j];
            text[length] = character->character;
            callsigns[length] = character->word_type == MORSEDEC_WORD_CALLSIGN;
            ordinals[length++] = (jlong)character->ordinal;
            for (int space = 0; space < character->word_end; ++space) {
                text[length] = ' ';
                callsigns[length] = JNI_FALSE;
                ordinals[length++] = (jlong)character->ordinal;
            }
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
        jboolean decoding = channel.state == MORSEDEC_STATE_DECODING ||
                            channel.state == MORSEDEC_STATE_LOCKED_DECODING;
        jobject value = (*env)->NewObject(env, channel_class, constructor, (jlong)channel.id,
                                         channel.frequency, channel.snr, channel.wpm,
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
    return md_flush(skimmer_decoder(from_handle(handle))) ? JNI_TRUE : JNI_FALSE;
}
