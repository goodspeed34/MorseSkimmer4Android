// SPDX-License-Identifier: GPL-3.0-or-later
#include "engine.h"

#include <fftw3.h>
#include <math.h>
#include <stdlib.h>

enum { FFT_SIZE = 4096, PLOT_HZ = 25 };

struct skimmer_engine {
    morsedec_decoder_t *decoder;
    fftwf_plan plan;
    float *fft_in;
    fftwf_complex *fft_out;
    float ring[FFT_SIZE];
    float window[FFT_SIZE];
    float gain;
    unsigned position;
    unsigned samples_since_plot;
    unsigned plot_interval;
    int sample_rate;
};

skimmer_engine *skimmer_create(int sample_rate)
{
    if (sample_rate != 48000 && sample_rate != 44100)
        return NULL;
    skimmer_engine *engine = calloc(1, sizeof(*engine));
    if (!engine)
        return NULL;

    struct morsedec_config config;
    md_config_init(&config);
    config.sample_rate = (uint32_t)sample_rate;
    config.min_frequency = SKIMMER_MIN_HZ - 100;
    config.max_frequency = SKIMMER_MAX_HZ + 100;
    config.max_channels = SKIMMER_MAX_CHANNELS;
    engine->decoder = md_new_with_threads(&config, 1);
    engine->fft_in = fftwf_alloc_real(FFT_SIZE);
    engine->fft_out = fftwf_alloc_complex(FFT_SIZE / 2 + 1);
    if (!engine->decoder || !engine->fft_in || !engine->fft_out)
        goto fail;
    engine->plan = fftwf_plan_dft_r2c_1d(FFT_SIZE, engine->fft_in, engine->fft_out,
                                       FFTW_ESTIMATE);
    if (!engine->plan)
        goto fail;

    float sum = 0;
    for (unsigned i = 0; i < FFT_SIZE; ++i) {
        engine->window[i] = 0.5f - 0.5f * cosf(6.28318530718f * i / FFT_SIZE);
        sum += engine->window[i];
    }
    engine->gain = 2.0f / sum;
    engine->sample_rate = sample_rate;
    engine->plot_interval = (unsigned)sample_rate / PLOT_HZ;
    return engine;

fail:
    skimmer_destroy(engine);
    return NULL;
}

void skimmer_destroy(skimmer_engine *engine)
{
    if (!engine)
        return;
    if (engine->plan)
        fftwf_destroy_plan(engine->plan);
    fftwf_free(engine->fft_in);
    fftwf_free(engine->fft_out);
    md_delete(engine->decoder);
    free(engine);
}

int skimmer_process(skimmer_engine *engine, const int16_t *pcm, size_t count)
{
    if (!md_process_s16(engine->decoder, pcm, count))
        return 0;
    for (size_t i = 0; i < count; ++i) {
        engine->ring[engine->position] = pcm[i] * (1.0f / 32768.0f);
        engine->position = (engine->position + 1) % FFT_SIZE;
    }
    engine->samples_since_plot += (unsigned)count;
    return 1;
}

static float bin_power(const fftwf_complex bin)
{
    return bin[0] * bin[0] + bin[1] * bin[1];
}

int skimmer_take_spectrum(skimmer_engine *engine, float db[SKIMMER_BINS])
{
    if (engine->samples_since_plot < engine->plot_interval)
        return 0;
    engine->samples_since_plot %= engine->plot_interval;
    for (unsigned i = 0; i < FFT_SIZE; ++i)
        engine->fft_in[i] = engine->ring[(engine->position + i) % FFT_SIZE] * engine->window[i];
    fftwf_execute(engine->plan);
    for (unsigned i = 0; i < SKIMMER_BINS; ++i) {
        float hz = SKIMMER_MIN_HZ + i * ((SKIMMER_MAX_HZ - SKIMMER_MIN_HZ) /
                                        (float)(SKIMMER_BINS - 1));
        float bin = hz * FFT_SIZE / engine->sample_rate;
        unsigned lower = (unsigned)bin;
        float fraction = bin - lower;
        float power = (1 - fraction) * bin_power(engine->fft_out[lower]) +
                      fraction * bin_power(engine->fft_out[lower + 1]);
        db[i] = 10 * log10f(fmaxf(power * engine->gain * engine->gain, 1e-12f));
    }
    return 1;
}

morsedec_decoder_t *skimmer_decoder(skimmer_engine *engine)
{
    return engine->decoder;
}
