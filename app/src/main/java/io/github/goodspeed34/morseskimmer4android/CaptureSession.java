// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.util.Log;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;

final class CaptureSession {
    enum State { STARTING, LISTENING, STOPPED, INPUT_UNAVAILABLE, INPUT_ERROR, DECODER_ERROR }

    record Frame(float[] spectrum, ChannelSnapshot[] channels) {}

    // FFTW planner operations and all calls on a decoder live on this worker,
    // including when Android recreates an activity during a stop.
    private static final Executor WORKER = Executors.newSingleThreadExecutor();
    private final AtomicReference<Frame> latest = new AtomicReference<>();
    private final Context context;
    private volatile boolean cancelled;
    private volatile State state = State.STARTING;

    CaptureSession(Context context) {
        this.context = context.getApplicationContext();
    }

    void start() { WORKER.execute(this::run); }
    void stop() { cancelled = true; }
    State state() { return state; }
    Frame takeLatest() { return latest.getAndSet(null); }

    private void run() {
        AudioRecord record = null;
        long decoder = 0;
        State result = State.STOPPED;
        boolean processedAudio = false;
        try {
            if (cancelled) {
                return;
            }
            record = openInput();
            if (record == null) {
                result = State.INPUT_UNAVAILABLE;
                return;
            }
            int sampleRate = record.getSampleRate();
            decoder = NativeDecoder.create(sampleRate);
            if (decoder == 0) {
                result = State.DECODER_ERROR;
                return;
            }
            if (cancelled) {
                return;
            }
            short[] samples = new short[sampleRate / 50];
            state = State.LISTENING;
            while (!cancelled) {
                int count = record.read(samples, 0, samples.length, AudioRecord.READ_NON_BLOCKING);
                if (count < 0) {
                    result = State.INPUT_ERROR;
                    break;
                }
                if (count == 0) {
                    LockSupport.parkNanos(5_000_000L);
                    continue;
                }
                if (!NativeDecoder.process(decoder, samples, count)) {
                    result = State.DECODER_ERROR;
                    break;
                }
                processedAudio = true;
                float[] spectrum = NativeDecoder.takeSpectrum(decoder);
                if (spectrum != null) {
                    publish(decoder, spectrum);
                }
            }
        } catch (SecurityException | IllegalStateException error) {
            Log.e("MorseSkimmer", "Audio capture failed", error);
            result = State.INPUT_ERROR;
        } catch (LinkageError error) {
            Log.e("MorseSkimmer", "Native decoder failed to load", error);
            result = State.DECODER_ERROR;
        } finally {
            if (record != null) {
                try {
                    record.stop();
                } catch (IllegalStateException ignored) {
                    // Android may already have stopped a disconnected input.
                } finally {
                    record.release();
                }
            }
            if (decoder != 0) {
                try {
                    if (processedAudio && NativeDecoder.flush(decoder)) {
                        Frame pending = latest.getAndSet(null);
                        publish(decoder, pending == null ? null : pending.spectrum());
                    }
                } finally {
                    NativeDecoder.destroy(decoder);
                }
            }
            state = result;
        }
    }

    private void publish(long decoder, float[] spectrum) {
        ChannelSnapshot[] channels = NativeDecoder.channels(decoder);
        if (channels != null) {
            latest.set(new Frame(spectrum, channels));
        }
    }

    private AudioRecord openInput() {
        AudioManager audioManager = context.getSystemService(AudioManager.class);
        boolean raw = "true".equalsIgnoreCase(audioManager.getProperty(
                AudioManager.PROPERTY_SUPPORT_AUDIO_SOURCE_UNPROCESSED));
        int preferredSource = raw ? MediaRecorder.AudioSource.UNPROCESSED
                : MediaRecorder.AudioSource.VOICE_RECOGNITION;
        for (int rate : new int[]{48000, 44100}) {
            int size = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT);
            if (size <= 0) {
                continue;
            }
            for (int source : new int[]{preferredSource, MediaRecorder.AudioSource.MIC}) {
                if (cancelled) {
                    return null;
                }
                AudioRecord attempt = null;
                boolean started = false;
                try {
                    if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                            != PackageManager.PERMISSION_GRANTED) {
                        throw new SecurityException("Microphone permission was revoked");
                    }
                    attempt = new AudioRecord.Builder().setAudioSource(source)
                            .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate)
                                    .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                            .setBufferSizeInBytes(Math.max(2 * size, rate / 5)).build();
                    if (attempt.getState() == AudioRecord.STATE_INITIALIZED) {
                        attempt.startRecording();
                        started = attempt.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING;
                    }
                    if (started) {
                        return attempt;
                    }
                } catch (UnsupportedOperationException | IllegalArgumentException
                         | IllegalStateException ignored) {
                    // Try the next recording configuration.
                } finally {
                    if (attempt != null && !started) {
                        attempt.release();
                    }
                }
            }
        }
        return null;
    }
}
