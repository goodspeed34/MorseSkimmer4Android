// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.net.Uri;
import android.os.Bundle;
import android.preference.ListPreference;
import android.preference.Preference;
import android.preference.PreferenceFragment;
import android.preference.PreferenceManager;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

@SuppressWarnings("deprecation")
public final class SettingsFragment extends PreferenceFragment {
    private static final Uri SOURCE_CODE =
            Uri.parse("https://github.com/goodspeed34/MorseSkimmer4Android");
    private static final Uri WEBSITE = Uri.parse("https://morse.rad1o.cn");
    private static final String DISPLAY_KEY = "plot_display";
    private static final String ORIENTATION_KEY = "screen_orientation";
    private static final String LANDSCAPE = "landscape";
    private static final String PORTRAIT = "portrait";
    private static final String FOLLOW_DEVICE = "device";

    static SpectrumView.DisplayMode displayMode(Context context) {
        String value = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(DISPLAY_KEY, SpectrumView.DisplayMode.BOTH.name());
        return SpectrumView.DisplayMode.fromPreference(value);
    }

    static int requestedOrientation(Context context) {
        String value = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(ORIENTATION_KEY, FOLLOW_DEVICE);
        return switch (value) {
            case LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
            case PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
            default -> ActivityInfo.SCREEN_ORIENTATION_USER;
        };
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Activity activity = requireSettingsActivity();
        var screen = getPreferenceManager().createPreferenceScreen(activity);
        setPreferenceScreen(screen);

        ListPreference display = new ListPreference(activity);
        display.setKey(DISPLAY_KEY);
        display.setTitle(R.string.plot_display);
        display.setDialogTitle(R.string.plot_display);
        SpectrumView.DisplayMode[] modes = SpectrumView.DisplayMode.values();
        CharSequence[] labels = new CharSequence[modes.length];
        CharSequence[] values = new CharSequence[modes.length];
        for (int i = 0; i < modes.length; i++) {
            labels[i] = getText(modes[i].label);
            values[i] = modes[i].name();
        }
        display.setEntries(labels);
        display.setEntryValues(values);
        display.setDefaultValue(SpectrumView.DisplayMode.BOTH.name());
        display.setSummary("%s");
        display.setOnPreferenceChangeListener((preference, value) -> {
            requireSettingsActivity().setPlotMode(
                    SpectrumView.DisplayMode.fromPreference((String) value));
            return true;
        });
        screen.addPreference(display);

        ListPreference orientation = new ListPreference(activity);
        orientation.setKey(ORIENTATION_KEY);
        orientation.setTitle(R.string.screen_orientation);
        orientation.setDialogTitle(R.string.screen_orientation);
        orientation.setEntries(new CharSequence[]{getText(R.string.landscape),
                getText(R.string.portrait), getText(R.string.follow_device)});
        orientation.setEntryValues(new CharSequence[]{LANDSCAPE, PORTRAIT, FOLLOW_DEVICE});
        orientation.setDefaultValue(FOLLOW_DEVICE);
        orientation.setSummary("%s");
        orientation.setOnPreferenceChangeListener((preference, value) -> {
            MainActivity host = requireSettingsActivity();
            // Apply after ListPreference has saved the new selection.
            host.getWindow().getDecorView().post(host::applyOrientationPreference);
            return true;
        });
        screen.addPreference(orientation);

        screen.addPreference(link(R.string.about, () -> page(R.string.about)
                .setMessage(getString(R.string.about_details, BuildConfig.VERSION_NAME,
                        getString(R.string.copyright_attribution))).show()));
        screen.addPreference(link(R.string.license, () -> page(R.string.license)
                .setMessage(licenseText()).show()));
        screen.addPreference(link(R.string.source_code, () -> openLink(SOURCE_CODE)));
        screen.addPreference(link(R.string.website, () -> openLink(WEBSITE)));
    }

    private MainActivity requireSettingsActivity() {
        return (MainActivity) getActivity();
    }

    private Preference link(int title, Runnable action) {
        Preference preference = new Preference(getActivity());
        preference.setTitle(title);
        preference.setOnPreferenceClickListener(clicked -> {
            action.run();
            return true;
        });
        return preference;
    }

    private AlertDialog.Builder page(int title) {
        return new AlertDialog.Builder(getActivity()).setTitle(title)
                .setNegativeButton(R.string.close, null);
    }

    private String licenseText() {
        try (var reader = new InputStreamReader(
                getActivity().getAssets().open("COPYING"), StandardCharsets.UTF_8)) {
            StringBuilder text = new StringBuilder(getString(R.string.license_heading));
            char[] buffer = new char[4096];
            int length;
            while ((length = reader.read(buffer)) != -1) {
                text.append(buffer, 0, length);
            }
            return text.toString();
        } catch (IOException error) {
            return getString(R.string.license_unavailable);
        }
    }

    private void openLink(Uri uri) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri)
                    .addCategory(Intent.CATEGORY_BROWSABLE));
        } catch (ActivityNotFoundException error) {
            Toast.makeText(getActivity(), R.string.browser_unavailable, Toast.LENGTH_LONG).show();
        }
    }
}
