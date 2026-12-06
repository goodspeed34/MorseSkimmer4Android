// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.preference.PreferenceManager;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class MainActivity extends Activity {
    private static final int MIC_REQUEST = 1;
    private static final String MIC_PROMPTED = "microphone_prompted";
    private static final ChannelSnapshot[] NO_CHANNELS = new ChannelSnapshot[0];

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::updateCapture;
    private final Tuning tuning = new Tuning();
    private DecodedText renderedText = DecodedText.EMPTY;
    private ChannelSnapshot[] channels = NO_CHANNELS;
    private CaptureSession capture;
    private boolean visible;

    private SpectrumView plot;
    private TextView frequency;
    private TextView metrics;
    private TextView transcript;
    private TextView feedback;
    private LinearLayout feedbackRow;
    private Button feedbackAction;
    private ScrollView scroll;
    private Button clearText;
    private LinearLayout screen;
    private LinearLayout infoBar;
    private LinearLayout readouts;
    private LinearLayout controls;
    private LinearLayout settingsPanel;
    private OnBackInvokedCallback settingsBack;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved != null) {
            boolean[] callsigns = saved.getBooleanArray("callsigns");
            tuning.restore(saved.getFloat("frequency", Float.NaN),
                    saved.getBoolean("manual"), new DecodedText(saved.getString("text", ""),
                            callsigns == null ? new boolean[0] : callsigns));
        }
        createScreen();
        applyOrientationPreference();
        hideSystemBars();
        getFragmentManager().addOnBackStackChangedListener(this::updateSettingsVisibility);
        updateSettingsVisibility();
        setPlotMode(SettingsFragment.displayMode(this));
        refreshTuning(true);
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        if (capture != null) {
            updateCapture();
        } else if (hasPermission()) {
            startCapture();
        } else {
            var preferences = PreferenceManager.getDefaultSharedPreferences(this);
            if (preferences.getBoolean(MIC_PROMPTED, false)) {
                showPermissionFeedback();
            } else {
                preferences.edit().putBoolean(MIC_PROMPTED, true).apply();
                requestMicrophonePermission();
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        layoutInfoBar(configuration);
    }

    void applyOrientationPreference() {
        int orientation = SettingsFragment.requestedOrientation(this);
        if (getRequestedOrientation() != orientation) {
            setRequestedOrientation(orientation);
        }
    }

    @Override
    protected void onStop() {
        visible = false;
        if (capture != null) {
            capture.stop();
        }
        main.removeCallbacks(tick);
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        super.onStop();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putFloat("frequency", tuning.target());
        out.putBoolean("manual", tuning.manual());
        out.putString("text", tuning.text().value());
        out.putBooleanArray("callsigns", tuning.text().callsigns());
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideSystemBars();
        }
    }

    @SuppressWarnings("deprecation") // Android 8 and 9 use the legacy immersive flags.
    private void hideSystemBars() {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = getWindow().getInsetsController();
            controller.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controller.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void createScreen() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        if (Build.VERSION.SDK_INT >= 28 && Build.VERSION.SDK_INT < 35) {
            WindowManager.LayoutParams attributes = getWindow().getAttributes();
            attributes.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(attributes);
        }
        FrameLayout content = new FrameLayout(this);
        content.setBackgroundColor(0xff12202c);
        screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        content.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var safe = insets.getInsets(WindowInsets.Type.displayCutout()
                        | WindowInsets.Type.captionBar());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            } else if (Build.VERSION.SDK_INT >= 28) {
                var cutout = insets.getDisplayCutout();
                if (cutout == null) {
                    view.setPadding(0, 0, 0, 0);
                } else {
                    view.setPadding(cutout.getSafeInsetLeft(), cutout.getSafeInsetTop(),
                            cutout.getSafeInsetRight(), cutout.getSafeInsetBottom());
                }
            }
            return insets;
        });
        content.addView(screen, new FrameLayout.LayoutParams(-1, -1));
        content.addView(createSettingsPanel(), new FrameLayout.LayoutParams(-1, -1));
        setContentView(content);
        content.requestApplyInsets();

        createInfoBar();

        LinearLayout textPane = new LinearLayout(this);
        textPane.setOrientation(LinearLayout.VERTICAL);
        textPane.setBackgroundColor(0xffeef2f4);
        screen.addView(textPane, new LinearLayout.LayoutParams(-1, 0, 0.64f));

        feedbackRow = new LinearLayout(this);
        feedbackRow.setGravity(Gravity.CENTER_VERTICAL);
        feedbackRow.setPadding(dp(16), 0, dp(8), 0);
        feedbackRow.setVisibility(View.GONE);
        textPane.addView(feedbackRow, new LinearLayout.LayoutParams(-1, -2));

        feedback = label(14, 0xff792f22);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        feedbackRow.addView(feedback, new LinearLayout.LayoutParams(0, -2, 1));
        feedbackAction = new Button(this);
        feedbackAction.setAllCaps(false);
        feedbackAction.setTextColor(0xffeef2f4);
        feedbackAction.setBackgroundTintList(ColorStateList.valueOf(0xff34485c));
        feedbackRow.addView(feedbackAction, new LinearLayout.LayoutParams(-2, -2));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        textPane.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        transcript = label(19, 0xff1c2936);
        transcript.setHintTextColor(0xff526171);
        transcript.setTextIsSelectable(true);
        transcript.setTypeface(getResources().getFont(R.font.jetbrains_mono_regular));
        transcript.setGravity(Gravity.TOP | Gravity.START);
        transcript.setPadding(dp(16), dp(14), dp(16), dp(14));
        scroll.addView(transcript, new ScrollView.LayoutParams(-1, -2));

        plot = new SpectrumView(this, requested -> {
            tuning.tap(requested, channels);
            refreshTuning(true);
        });
        screen.addView(plot, new LinearLayout.LayoutParams(-1, 0, 0.36f));
    }

    private void createInfoBar() {
        infoBar = new LinearLayout(this);
        infoBar.setGravity(Gravity.CENTER_VERTICAL);
        infoBar.setPadding(dp(16), 0, dp(8), 0);
        screen.addView(infoBar, new LinearLayout.LayoutParams(-1, -2));

        readouts = new LinearLayout(this);
        readouts.setGravity(Gravity.CENTER_VERTICAL);
        infoBar.addView(readouts);
        controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        infoBar.addView(controls);

        frequency = label(20, 0xfff0f6fc);
        frequency.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        frequency.setSingleLine();
        readouts.addView(frequency, new LinearLayout.LayoutParams(-2, -2));

        metrics = label(14, 0xffb7c7d8);
        metrics.setSingleLine();
        metrics.setEllipsize(TextUtils.TruncateAt.END);
        metrics.setPadding(dp(12), 0, dp(8), 0);
        readouts.addView(metrics, new LinearLayout.LayoutParams(0, -2, 1));

        clearText = new Button(this, null, android.R.attr.borderlessButtonStyle);
        clearText.setAllCaps(false);
        clearText.setText(R.string.clear_text);
        clearText.setContentDescription(getString(R.string.clear_decoded_text));
        clearText.setOnClickListener(view -> {
            tuning.clearText();
            refreshTuning(true);
        });
        controls.addView(clearText, new LinearLayout.LayoutParams(-2, -2));

        Button settings = new Button(this, null, android.R.attr.borderlessButtonStyle);
        settings.setAllCaps(false);
        settings.setText(R.string.settings);
        settings.setTextColor(0xfff0f6fc);
        settings.setOnClickListener(view -> showSettings());
        controls.addView(settings, new LinearLayout.LayoutParams(-2, -2));
        layoutInfoBar(getResources().getConfiguration());
    }

    private void layoutInfoBar(Configuration configuration) {
        boolean stacked = configuration.orientation == Configuration.ORIENTATION_PORTRAIT
                || configuration.screenWidthDp < 480;
        infoBar.setOrientation(stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        readouts.setPadding(0, stacked ? dp(8) : 0, 0, 0);
        readouts.setLayoutParams(new LinearLayout.LayoutParams(stacked ? -1 : 0,
                -2, stacked ? 0 : 1));
        controls.setLayoutParams(new LinearLayout.LayoutParams(stacked ? -1 : -2, -2));
        controls.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
    }

    private View createSettingsPanel() {
        settingsPanel = new LinearLayout(this);
        settingsPanel.setOrientation(LinearLayout.VERTICAL);
        settingsPanel.setVisibility(View.GONE);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), 0, dp(8), 0);
        TextView title = label(20, 0xfff0f6fc);
        title.setText(R.string.settings);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button back = new Button(this, null, android.R.attr.borderlessButtonStyle);
        back.setAllCaps(false);
        back.setText(R.string.back);
        back.setOnClickListener(view -> getFragmentManager().popBackStack());
        header.addView(back, new LinearLayout.LayoutParams(-2, -2));
        settingsPanel.addView(header, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout preferences = new FrameLayout(this);
        preferences.setId(R.id.settings_content);
        settingsPanel.addView(preferences, new LinearLayout.LayoutParams(-1, 0, 1));
        return settingsPanel;
    }

    private void showSettings() {
        getFragmentManager().executePendingTransactions();
        if (getFragmentManager().findFragmentById(R.id.settings_content) == null) {
            getFragmentManager().beginTransaction()
                    .add(R.id.settings_content, new SettingsFragment())
                    .addToBackStack(null)
                    .commit();
        }
    }

    private void updateSettingsVisibility() {
        boolean open = getFragmentManager().findFragmentById(R.id.settings_content) != null;
        screen.setVisibility(open ? View.GONE : View.VISIBLE);
        settingsPanel.setVisibility(open ? View.VISIBLE : View.GONE);
        if (Build.VERSION.SDK_INT >= 33) {
            if (open && settingsBack == null) {
                settingsBack = () -> getFragmentManager().popBackStack();
                getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                        OnBackInvokedDispatcher.PRIORITY_DEFAULT, settingsBack);
            } else if (!open && settingsBack != null) {
                getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(settingsBack);
                settingsBack = null;
            }
        }
    }

    void setPlotMode(SpectrumView.DisplayMode mode) {
        plot.setDisplayMode(mode);
    }

    private TextView label(float sp, int color) {
        TextView view = new TextView(this);
        view.setTextSize(sp);
        view.setTextColor(color);
        return view;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private boolean hasPermission() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestMicrophonePermission() {
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_REQUEST);
    }

    private void showPermissionFeedback() {
        if (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
            showFeedback(R.string.permission_needed, R.string.allow_microphone,
                    this::requestMicrophonePermission);
        } else {
            showFeedback(R.string.permission_blocked, R.string.app_settings,
                    () -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", getPackageName(), null))));
        }
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != MIC_REQUEST) {
            return;
        }
        if (hasPermission()) {
            startCapture();
        } else {
            showPermissionFeedback();
        }
    }

    private void startCapture() {
        if (capture != null || !visible || !hasPermission()) {
            return;
        }
        feedbackRow.setVisibility(View.GONE);
        channels = NO_CHANNELS;
        tuning.resetForCapture();
        plot.reset();
        capture = new CaptureSession(this);
        capture.start();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        refreshTuning(true);
        updateCapture();
    }

    private void updateCapture() {
        main.removeCallbacks(tick);
        if (capture == null) {
            return;
        }
        CaptureSession.State state = capture.state();
        CaptureSession.Frame frame = capture.takeLatest();
        if (frame != null) {
            long previous = tuning.selected() == null ? 0 : tuning.selected().id();
            channels = frame.channels();
            tuning.update(channels);
            long next = tuning.selected() == null ? 0 : tuning.selected().id();
            if (frame.spectrum() != null) {
                plot.addSpectrum(frame.spectrum());
            }
            refreshTuning(next != 0 && previous != next);
        }
        switch (state) {
            case STARTING, LISTENING -> {
                if (visible) {
                    main.postDelayed(tick, 40);
                }
            }
            default -> {
                capture = null;
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                if (!visible) {
                    return;
                }
                if (!hasPermission()) {
                    showPermissionFeedback();
                    return;
                }
                if (state == CaptureSession.State.STOPPED) {
                    startCapture();
                    return;
                }
                int message = switch (state) {
                    case INPUT_UNAVAILABLE -> R.string.input_unavailable;
                    case INPUT_ERROR -> R.string.capture_error;
                    case DECODER_ERROR -> R.string.decoder_error;
                    default -> 0;
                };
                showFeedback(message, R.string.retry, this::startCapture);
                refreshTuning(false);
            }
        }
    }

    private void showFeedback(int message, int action, Runnable onClick) {
        feedback.setText(message);
        feedbackAction.setText(action);
        feedbackAction.setOnClickListener(view -> onClick.run());
        feedbackRow.setVisibility(View.VISIBLE);
    }

    private void refreshTuning(boolean switchChannel) {
        float hz = tuning.frequency();
        plot.setSelection(hz);
        boolean selectedFrequency = Float.isFinite(hz);
        setLabel(frequency, selectedFrequency ? getString(R.string.frequency, Math.round(hz))
                : getString(R.string.frequency_none));
        ChannelSnapshot channel = tuning.selected();
        if (channel == null) {
            setLabel(metrics, "");
        } else {
            String snr = getString(R.string.snr, Math.round(channel.snr()));
            setLabel(metrics, channel.wpm() > 0
                    ? getString(R.string.speed, Math.round(channel.wpm())) + "   " + snr : snr);
        }

        String hint = selectedFrequency ? getString(R.string.waiting_hint, Math.round(hz))
                : getString(R.string.scan_hint);
        if (!TextUtils.equals(transcript.getHint(), hint)) {
            transcript.setHint(hint);
        }
        DecodedText decoded = tuning.text();
        if ((switchChannel || !transcript.hasSelection()) && !decoded.sameContent(renderedText)) {
            boolean followBottom = switchChannel || !scroll.canScrollVertically(1);
            transcript.setText(highlightCallsigns(decoded));
            renderedText = decoded;
            if (followBottom) {
                scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
            }
        }
        clearText.setEnabled(transcript.length() > 0);
    }

    private static CharSequence highlightCallsigns(DecodedText decoded) {
        boolean[] callsigns = decoded.callsigns();
        SpannableString text = new SpannableString(decoded.value());
        int start = 0;
        while (start < callsigns.length) {
            if (!callsigns[start]) {
                start++;
                continue;
            }
            int end = start + 1;
            while (end < callsigns.length && callsigns[end]) {
                end++;
            }
            text.setSpan(new ForegroundColorSpan(0xff0056a6), start, end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            start = end;
        }
        return text;
    }

    private static void setLabel(TextView view, String value) {
        if (!TextUtils.equals(view.getText(), value)) {
            view.setText(value);
        }
    }
}
