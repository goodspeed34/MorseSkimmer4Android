// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

final class NativeDecoder {
    static {
        System.loadLibrary("skimmer_jni");
    }

    static native long create(int sampleRate);
    static native boolean process(long handle, short[] pcm, int count);
    static native float[] takeSpectrum(long handle);
    static native ChannelSnapshot[] channels(long handle);
    static native boolean flush(long handle);
    static native void destroy(long handle);

    private NativeDecoder() {}
}
