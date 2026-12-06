// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

record ChannelSnapshot(long id, float frequency, float snr, float wpm,
                       boolean decoding, String text, long[] ordinals, boolean[] callsigns) {
    boolean selectable() {
        return frequency >= Tuning.MIN_HZ && frequency <= Tuning.MAX_HZ
                && (decoding || !text.isEmpty());
    }

    long lastOrdinal() {
        return ordinals[ordinals.length - 1];
    }

    DecodedText decodedText(Long cutoff) {
        int first = 0;
        if (cutoff != null) {
            while (first < ordinals.length && ordinals[first] <= cutoff) {
                first++;
            }
        }
        return new DecodedText(text, callsigns).from(first);
    }
}
