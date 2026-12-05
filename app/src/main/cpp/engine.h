// SPDX-License-Identifier: GPL-3.0-or-later
#ifndef SKIMMER_ENGINE_H
#define SKIMMER_ENGINE_H

#include <morsedec.h>

enum {
    SKIMMER_MIN_HZ = 250,
    SKIMMER_MAX_HZ = 2500,
    SKIMMER_BINS = 384,
    SKIMMER_MAX_CHANNELS = 16
};

typedef struct skimmer_engine skimmer_engine;

skimmer_engine *skimmer_create(int sample_rate);
void skimmer_destroy(skimmer_engine *engine);
int skimmer_process(skimmer_engine *engine, const int16_t *pcm, size_t count);
int skimmer_take_spectrum(skimmer_engine *engine, float db[SKIMMER_BINS]);
morsedec_decoder_t *skimmer_decoder(skimmer_engine *engine);

#endif
