// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

record ChannelSnapshot(long id, float frequency, float snr, float wpm,
                       boolean decoding, String text) {
    boolean selectable() {
        return frequency >= Tuning.MIN_HZ && frequency <= Tuning.MAX_HZ
                && (decoding || !text.isEmpty());
    }
}
