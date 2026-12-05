// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Arrays;

@SuppressLint("ViewConstructor") // Constructed in code with a required tuning callback.
final class SpectrumView extends View {
    enum DisplayMode {
        SPECTRUM(R.string.plot_spectrum),
        WATERFALL(R.string.plot_waterfall),
        BOTH(R.string.plot_both);

        final int label;

        DisplayMode(int label) {
            this.label = label;
        }

        static DisplayMode fromPreference(String name) {
            for (DisplayMode mode : values()) {
                if (mode.name().equals(name)) {
                    return mode;
                }
            }
            return BOTH;
        }
    }

    interface Tuner {
        void select(float frequency);
    }

    private static final int BINS = 384;
    private static final int ROWS = 240;
    private static final float WATERFALL_RANGE_DB = 48;
    private static final int MARKER = 0xff74e3c8;
    private static final int[] PALETTE = palette();
    private final Bitmap waterfall = Bitmap.createBitmap(BINS, ROWS, Bitmap.Config.ARGB_8888);
    private final int[] row = new int[BINS];
    private final float[] sortedBins = new float[BINS];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint waterfallPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path trace = new Path();
    private final Rect source = new Rect();
    private final RectF destination = new RectF();
    private final Tuner tuner;
    private final float density;
    private int newestRow;
    private DisplayMode displayMode = DisplayMode.BOTH;
    private float[] spectrum;
    private float waterfallFloor = Float.NaN;
    private float selection = Float.NaN;
    private float touchedFrequency;

    SpectrumView(Context context, Tuner tuner) {
        super(context);
        this.tuner = tuner;
        density = getResources().getDisplayMetrics().density;
        paint.setTextSize(12 * getResources().getDisplayMetrics().scaledDensity);
        setContentDescription(context.getText(displayMode.label));
        setClickable(true);
        setFocusable(true);
        reset();
    }

    void reset() {
        newestRow = 0;
        spectrum = null;
        waterfallFloor = Float.NaN;
        waterfall.eraseColor(PALETTE[0]);
        invalidate();
    }

    void addSpectrum(float[] spectrum) {
        this.spectrum = spectrum;
        newestRow = (newestRow + ROWS - 1) % ROWS;
        System.arraycopy(spectrum, 0, sortedBins, 0, BINS);
        Arrays.sort(sortedBins);
        // A median ignores narrow carriers. Move the floor gradually so a
        // passing signal or a brief noise burst doesn't change every color.
        float floor = Math.max(-100, Math.min(-40, sortedBins[BINS / 2] + 3));
        if (Float.isNaN(waterfallFloor)) {
            waterfallFloor = floor;
        } else {
            waterfallFloor += 0.06f * (floor - waterfallFloor);
        }
        for (int i = 0; i < BINS; ++i) {
            float intensity = Math.max(0, Math.min(1,
                    (spectrum[i] - waterfallFloor) / WATERFALL_RANGE_DB));
            // Keep low-level noise dark without averaging across CW marks.
            row[i] = PALETTE[Math.round(intensity * intensity * 255)];
        }
        waterfall.setPixels(row, 0, BINS, 0, newestRow, BINS, 1);
        invalidate();
    }

    void setSelection(float frequency) {
        if (Float.compare(selection, frequency) != 0) {
            selection = frequency;
            invalidate();
        }
    }

    void setDisplayMode(DisplayMode mode) {
        displayMode = mode;
        setContentDescription(getResources().getText(mode.label));
        invalidate();
    }

    private static float level(float db) {
        return Math.max(0, Math.min(1, (db + 92) / 72));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float bottom = Math.max(0, getHeight() - Math.max(23 * density, paint.getTextSize() + 8 * density));
        float split = switch (displayMode) {
            case SPECTRUM -> bottom;
            case WATERFALL -> 0;
            case BOTH -> bottom * 0.33f;
        };
        canvas.drawColor(0xff0b1422);
        if (displayMode != DisplayMode.SPECTRUM) {
            drawWaterfall(canvas, width, split, bottom);
        }

        if (displayMode == DisplayMode.BOTH) {
            paint.setColor(0xff304359);
            paint.setStrokeWidth(density);
            canvas.drawLine(0, split, width, split, paint);
        }
        if (spectrum != null && split > 2) {
            trace.rewind();
            for (int i = 0; i < BINS; ++i) {
                float x = i * width / (BINS - 1);
                float y = split - 1 - level(spectrum[i]) * (split - 2);
                if (i == 0) {
                    trace.moveTo(x, y);
                } else {
                    trace.lineTo(x, y);
                }
            }
            paint.setColor(0xffa0c4ff);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawPath(trace, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        if (!Float.isNaN(selection)) {
            float x = Math.max(density, Math.min(width - density, position(selection)));
            paint.setColor(MARKER);
            paint.setStrokeWidth(2 * density);
            canvas.drawLine(x, 0, x, bottom + 4 * density, paint);
        }

        paint.setColor(0xffbfcee1);
        paint.setStrokeWidth(density);
        int interval = width >= paint.measureText("2500") * 13 ? 250 : 500;
        for (int hz = Tuning.MIN_HZ; hz <= Tuning.MAX_HZ; hz += 250) {
            float x = position(hz);
            canvas.drawLine(x, bottom, x, bottom + 5 * density, paint);
            if (hz == Tuning.MIN_HZ || hz % interval == 0
                    && (interval == 250 || hz != 500 || width >= 340 * density)) {
                String label = Integer.toString(hz);
                float textWidth = paint.measureText(label);
                float labelX = Math.max(4 * density, Math.min(width - textWidth - 4 * density,
                        x - textWidth / 2));
                canvas.drawText(label, labelX, getHeight() - 4 * density, paint);
            }
        }
        if (isFocused()) {
            paint.setColor(MARKER);
            paint.setStyle(Paint.Style.STROKE);
            canvas.drawRect(density, density, width - density, bottom, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    private void drawWaterfall(Canvas canvas, float width, float top, float bottom) {
        float middle = top + (bottom - top) * (ROWS - newestRow) / ROWS;
        source.set(0, newestRow, BINS, ROWS);
        destination.set(0, top, width, middle);
        canvas.drawBitmap(waterfall, source, destination, waterfallPaint);
        if (newestRow != 0) {
            source.set(0, 0, BINS, newestRow);
            destination.set(0, middle, width, bottom);
            canvas.drawBitmap(waterfall, source, destination, waterfallPaint);
        }
    }

    private float position(float frequency) {
        return getWidth() * (frequency - Tuning.MIN_HZ) / (Tuning.MAX_HZ - Tuning.MIN_HZ);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            float fraction = Math.max(0, Math.min(1, event.getX() / Math.max(1, getWidth())));
            touchedFrequency = Tuning.MIN_HZ + fraction * (Tuning.MAX_HZ - Tuning.MIN_HZ);
            performClick();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        if (touchedFrequency >= Tuning.MIN_HZ) {
            tuner.select(touchedFrequency);
            touchedFrequency = 0;
        } else if (Float.isNaN(selection)) {
            tuner.select(Tuning.MIN_HZ);
        }
        return true;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
            float current = Float.isNaN(selection) ? Tuning.MIN_HZ : selection;
            tuner.select(current + (keyCode == KeyEvent.KEYCODE_DPAD_LEFT ? -25 : 25));
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setRangeInfo(AccessibilityNodeInfo.RangeInfo.obtain(
                AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_FLOAT, Tuning.MIN_HZ, Tuning.MAX_HZ,
                Float.isNaN(selection) ? Tuning.MIN_HZ : selection));
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
    }

    @Override
    public boolean performAccessibilityAction(int action, Bundle arguments) {
        if (action == android.R.id.accessibilityActionSetProgress && arguments != null) {
            float frequency = arguments.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE);
            if (Float.isFinite(frequency)) {
                tuner.select(frequency);
                return true;
            }
        }
        return super.performAccessibilityAction(action, arguments);
    }

    private static int[] palette() {
        int[] stops = {0xff080f20, 0xff193568, 0xff216b96, 0xff50bac1, 0xffe6f5ae, 0xfffff5d0};
        int[] colors = new int[256];
        for (int i = 0; i < colors.length; ++i) {
            float x = i * (stops.length - 1) / 255f;
            int segment = Math.min(stops.length - 2, (int)x);
            int from = stops[segment];
            int to = stops[segment + 1];
            float fraction = x - segment;
            colors[i] = Color.rgb(mix(Color.red(from), Color.red(to), fraction),
                    mix(Color.green(from), Color.green(to), fraction),
                    mix(Color.blue(from), Color.blue(to), fraction));
        }
        return colors;
    }

    private static int mix(int from, int to, float fraction) {
        return Math.round(from + (to - from) * fraction);
    }
}
