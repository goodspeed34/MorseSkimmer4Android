// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

import java.util.HashMap;
import java.util.Map;

final class Tuning {
    static final int MIN_HZ = 250;
    static final int MAX_HZ = 2500;
    private static final float MATCH_HZ = 50;

    private float target = Float.NaN;
    private boolean manual;
    private ChannelSnapshot selected;
    private DecodedText text = DecodedText.EMPTY;
    private final Map<Long, Long> clearedThrough = new HashMap<>();

    void resetForCapture() {
        if (!manual) {
            target = Float.NaN;
        }
        selected = null;
        text = DecodedText.EMPTY;
        clearedThrough.clear();
    }

    void restore(float frequency, boolean wasManual, DecodedText previousText) {
        target = frequency;
        manual = wasManual;
        text = previousText;
    }

    void tap(float frequency, ChannelSnapshot[] channels) {
        target = Math.max(MIN_HZ, Math.min(MAX_HZ, frequency));
        manual = true;
        selected = null;
        text = DecodedText.EMPTY;
        update(channels);
        if (selected != null) {
            target = selected.frequency();
        }
    }

    void update(ChannelSnapshot[] channels) {
        clearedThrough.keySet().removeIf(id -> !containsChannel(channels, id));
        if (selected != null) {
            for (ChannelSnapshot channel : channels) {
                if (selected.id() == channel.id() && channel.frequency() >= MIN_HZ
                        && channel.frequency() <= MAX_HZ) {
                    follow(channel);
                    return;
                }
            }
            selected = null;
        }

        ChannelSnapshot best = null;
        if (Float.isNaN(target)) {
            for (ChannelSnapshot channel : channels) {
                if (channel.selectable() && !channel.text().isEmpty()
                        && (best == null || channel.snr() > best.snr()
                        || (channel.snr() == best.snr() && channel.frequency() < best.frequency()))) {
                    best = channel;
                }
            }
        } else {
            float bestDistance = MATCH_HZ;
            for (ChannelSnapshot channel : channels) {
                float distance = Math.abs(channel.frequency() - target);
                if (channel.selectable() && distance <= MATCH_HZ
                        && (best == null || distance < bestDistance
                        || (distance == bestDistance && channel.frequency() < best.frequency()))) {
                    bestDistance = distance;
                    best = channel;
                }
            }
        }
        if (best != null) {
            if (Float.isNaN(target)) {
                target = best.frequency();
            }
            follow(best);
        }
    }

    private void follow(ChannelSnapshot channel) {
        selected = channel;
        text = channel.decodedText(clearedThrough.get(channel.id()));
    }

    void clearText() {
        if (selected != null && !selected.text().isEmpty()) {
            // Snapshots overlap and can revise their tail. Keep the cutoff
            // on the decoder's timebase, even after old characters roll off.
            clearedThrough.merge(selected.id(), selected.lastOrdinal(), Math::max);
        }
        text = DecodedText.EMPTY;
    }

    private static boolean containsChannel(ChannelSnapshot[] channels, long id) {
        for (ChannelSnapshot channel : channels) {
            if (channel.id() == id) {
                return true;
            }
        }
        return false;
    }

    float target() { return target; }
    boolean manual() { return manual; }
    float frequency() { return selected == null ? target : selected.frequency(); }
    ChannelSnapshot selected() { return selected; }
    DecodedText text() { return text; }
}
