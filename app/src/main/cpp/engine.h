// SPDX-License-Identifier: GPL-3.0-or-later
#ifndef SKIMMER_ENGINE_H
#define SKIMMER_ENGINE_H

#include <stddef.h>
#include <vail.h>

enum {
    SKIMMER_MIN_HZ = 250,
    SKIMMER_MAX_HZ = 2500,
    SKIMMER_BINS = 384,
    SKIMMER_SLICES = 3,
    SKIMMER_TEXT_CAP = 500 * 3 + 1  // Vail message plus up to two spaces per character
};

typedef struct skimmer_engine skimmer_engine;

skimmer_engine *skimmer_create(int sample_rate);
void skimmer_destroy(skimmer_engine *engine);
int skimmer_process(skimmer_engine *engine, const int16_t *pcm, size_t count);
int skimmer_take_spectrum(skimmer_engine *engine, float db[SKIMMER_BINS]);
void skimmer_flush(skimmer_engine *engine);

typedef struct {
    vail_api *decoder;
    int index;
    int64_t id;
    float frequency;
} skimmer_channel;

// Channels remain valid until the next process, flush or destroy.
size_t skimmer_channels(skimmer_engine *engine, const skimmer_channel **out);

#endif
