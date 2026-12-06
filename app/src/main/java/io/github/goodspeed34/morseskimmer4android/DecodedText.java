// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

import java.util.Arrays;

record DecodedText(String value, boolean[] callsigns) {
    static final DecodedText EMPTY = new DecodedText("", new boolean[0]);

    DecodedText from(int start) {
        if (start == 0) {
            return this;
        }
        return new DecodedText(value.substring(start),
                Arrays.copyOfRange(callsigns, start, callsigns.length));
    }

    boolean sameContent(DecodedText other) {
        return value.equals(other.value) && Arrays.equals(callsigns, other.callsigns);
    }
}
