// SPDX-License-Identifier: GPL-3.0-or-later
#include "engine.h"

#include <math.h>
#include <stdlib.h>
#include <string.h>

// Each slice searches local bins 10..117. Together they cover bins
// 28..327 with a 12-bin overlap, including 250..2500 Hz at both rates.
enum { FIRST = 18, STEP = 96, PLOT_HZ = 25,
       MAX_HOP = 48000 * VAIL_HOP_SAMPLES / VAIL_SAMPLE_RATE };

struct skimmer_engine {
    vail_iq *frontend;
    vail_api *decoder[SKIMMER_SLICES];
    double bin_hz;
    float iq[2 * MAX_HOP];
    int filled;
    const float *power;
    unsigned samples_since_plot;
    unsigned plot_interval;
    unsigned frames;
    skimmer_channel *channels;
    size_t capacity;
};

skimmer_engine *skimmer_create(int sample_rate)
{
    if (sample_rate != 48000 && sample_rate != 44100)
        return NULL;
    skimmer_engine *engine = calloc(1, sizeof(*engine));
    if (!engine)
        return NULL;
    engine->frontend = vail_iq_new(sample_rate);
    if (!engine->frontend)
        goto fail;
    engine->bin_hz = vail_iq_bin_hz(engine->frontend);
    engine->plot_interval = (unsigned)sample_rate / PLOT_HZ;
    for (int i = 0; i < SKIMMER_SLICES; ++i) {
        engine->decoder[i] = API_New();
        if (!engine->decoder[i])
            goto fail;
        API_BinGrid(engine->decoder[i], (FIRST + i * STEP) * engine->bin_hz, engine->bin_hz);
    }
    return engine;

fail:
    skimmer_destroy(engine);
    return NULL;
}

void skimmer_destroy(skimmer_engine *engine)
{
    if (!engine)
        return;
    for (int i = 0; i < SKIMMER_SLICES; ++i)
        API_Free(engine->decoder[i]);
    vail_iq_free(engine->frontend);
    free(engine->channels);
    free(engine);
}

static void feed_frame(skimmer_engine *engine)
{
    int center = vail_iq_bins(engine->frontend) / 2;
    engine->power = vail_iq_process(engine->frontend, engine->iq) + center;
    const float *bins = vail_iq_complex(engine->frontend) + 2 * center;
    engine->filled = 0;
    for (int i = 0; i < SKIMMER_SLICES; ++i) {
        int start = FIRST + i * STEP;
        int end = start + VAIL_N_BINS;
        float outside = 0;
        for (int k = start - VAIL_OUTSIDE_BINS; k < end + VAIL_OUTSIDE_BINS; ++k) {
            if (k >= 0 && (k < start || k >= end) && engine->power[k] > outside)
                outside = engine->power[k];
        }
        API_FeedBins(engine->decoder[i], bins + 2 * start, outside);
    }
    if (++engine->frames % 8 == 0)
        vail_share_effort(engine->decoder, SKIMMER_SLICES, VAIL_EFFORT);
}

int skimmer_process(skimmer_engine *engine, const int16_t *pcm, size_t count)
{
    // Real microphone samples occupy I only. At 44.1 kHz the hop varies.
    engine->samples_since_plot += (unsigned)count;
    while (count) {
        int hop = vail_iq_hop(engine->frontend);
        while (count && engine->filled < hop) {
            engine->iq[2 * engine->filled++] = *pcm++ * (1.0f / 32768.0f);
            --count;
        }
        if (engine->filled == hop)
            feed_frame(engine);
    }
    return 1;
}

void skimmer_flush(skimmer_engine *engine)
{
    if (engine->filled) {
        memset(engine->iq + 2 * engine->filled, 0,
               (MAX_HOP - engine->filled) * 2 * sizeof(float));
        feed_frame(engine);
    }
    memset(engine->iq, 0, sizeof(engine->iq));
    for (int i = 0; i < VAIL_FE_DELAY; ++i)
        feed_frame(engine);
    for (int i = 0; i < SKIMMER_SLICES; ++i)
        API_Flush(engine->decoder[i], VAIL_FE_DELAY);
}

int skimmer_take_spectrum(skimmer_engine *engine, float db[SKIMMER_BINS])
{
    if (engine->samples_since_plot < engine->plot_interval || !engine->power)
        return 0;
    engine->samples_since_plot %= engine->plot_interval;
    for (unsigned i = 0; i < SKIMMER_BINS; ++i) {
        float hz = SKIMMER_MIN_HZ + i * ((SKIMMER_MAX_HZ - SKIMMER_MIN_HZ) /
                                        (float)(SKIMMER_BINS - 1));
        float bin = hz / engine->bin_hz;
        unsigned lower = (unsigned)bin;
        float fraction = bin - lower;
        float power = (1 - fraction) * engine->power[lower] + fraction * engine->power[lower + 1];
        // Full-scale real sine power with Vail's window and FFT scaling.
        db[i] = 10 * log10f(fmaxf(power / 11.70902f, 1e-12f));
    }
    return 1;
}

size_t skimmer_channels(skimmer_engine *engine, const skimmer_channel **out)
{
    size_t total = 0;
    for (int i = 0; i < SKIMMER_SLICES; ++i)
        total += vail_channel_count_all(engine->decoder[i]);
    if (total > engine->capacity) {
        skimmer_channel *channels = realloc(engine->channels, total * sizeof(*channels));
        if (!channels) {
            *out = NULL;
            return 0;
        }
        engine->channels = channels;
        engine->capacity = total;
    }
    size_t count = 0;
    for (int i = 0; i < SKIMMER_SLICES; ++i) {
        vail_api *api = engine->decoder[i];
        for (int j = 0; j < vail_channel_count_all(api); ++j) {
            int pitch, id;
            char unused[1];
            vail_channel_text(api, j, unused, sizeof(unused), &pitch, &id);
            // Vail returns local pitch even with a custom bin grid. Assign
            // half of each overlap to each engine to avoid duplicate stations.
            int bin = (int)lround((pitch - 200) / 7.8125);
            if ((i > 0 && bin < 16) || (i + 1 < SKIMMER_SLICES && bin >= 16 + STEP))
                continue;
            float hz = (FIRST + i * STEP + bin) * engine->bin_hz;
            if (hz < SKIMMER_MIN_HZ - 4 || hz > SKIMMER_MAX_HZ + 4)
                continue;
            engine->channels[count++] = (skimmer_channel){
                api, j, ((int64_t)i << 32) | (uint32_t)id,
                fminf(SKIMMER_MAX_HZ, fmaxf(SKIMMER_MIN_HZ, hz))
            };
        }
    }
    *out = engine->channels;
    return count;
}
