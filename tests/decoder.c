// SPDX-License-Identifier: GPL-3.0-or-later
#include "engine.h"

#include <math.h>
#include <stdio.h>
#include <string.h>

// "CQ" at 20 WPM with a seven-dot word gap.
static const char pattern[] = "11101011101" "000" "1110111010111" "0000000";

static int check(int rate)
{
    const int tones[] = {250, 1015, 1750, 2500};
    skimmer_engine *engine = skimmer_create(rate);
    if (!engine)
        return 1;
    int16_t pcm[733];
    unsigned noise = 1;
    int dot = rate * 60 / 1000;
    int period = dot * (sizeof(pattern) - 1);
    int length = 4 * period;
    float spectrum[SKIMMER_BINS];
    int plots = 0;
    for (int t = 0; t < length;) {
        int n = length - t < 733 ? length - t : 733;
        for (int i = 0; i < n; ++i, ++t) {
            noise = noise * 1664525u + 1013904223u;
            double sample = (int)(noise >> 24) - 128;
            for (int j = 0; j < 4; ++j) {
                int time = t - j * dot;
                if (time >= 0 && pattern[(time % period) / dot] == '1')
                    sample += 4000 * sin(6.28318530718 * tones[j] * t / rate);
            }
            pcm[i] = (int16_t)sample;
        }
        skimmer_process(engine, pcm, n);
        plots += skimmer_take_spectrum(engine, spectrum);
    }
    skimmer_flush(engine);
    const skimmer_channel *channels;
    size_t count = skimmer_channels(engine, &channels);
    int found[4] = {0};
    for (size_t i = 0; i < count; ++i) {
        char text[SKIMMER_TEXT_CAP];
        vail_channel_text(channels[i].decoder, channels[i].index, text, sizeof(text), NULL, NULL);
        printf("%d Hz input, %.1f Hz carrier: %s\n", rate, channels[i].frequency, text);
        for (int j = 0; j < 4; ++j)
            if (fabs(channels[i].frequency - tones[j]) < 10 && strstr(text, "CQ"))
                ++found[j];
    }
    skimmer_destroy(engine);
    return !plots || found[0] != 1 || found[1] != 1 || found[2] != 1 || found[3] != 1;
}

int main(void)
{
    int result = check(44100);
    return check(48000) || result;
}
