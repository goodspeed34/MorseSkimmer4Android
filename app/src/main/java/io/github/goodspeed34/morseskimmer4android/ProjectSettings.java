// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.goodspeed34.morseskimmer4android;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

final class ProjectSettings {
    private static final String SOURCE_ARCHIVE = "MorseSkimmer4Android-source.zip";

    private final Activity activity;
    private final int saveRequest;

    ProjectSettings(Activity activity, int saveRequest) {
        this.activity = activity;
        this.saveRequest = saveRequest;
    }

    void show() {
        CharSequence[] pages = {activity.getText(R.string.about),
                activity.getText(R.string.license), activity.getText(R.string.source_code)};
        new AlertDialog.Builder(activity)
                .setTitle(R.string.settings)
                .setItems(pages, (dialog, index) -> open(index))
                .setNegativeButton(R.string.close, null)
                .show();
    }

    private void open(int index) {
        AlertDialog.Builder page = new AlertDialog.Builder(activity)
                .setNegativeButton(R.string.back_to_settings, null);
        switch (index) {
            case 0 -> page.setTitle(R.string.about)
                    .setMessage(activity.getString(R.string.about_details, BuildConfig.VERSION_NAME));
            case 1 -> page.setTitle(R.string.license).setMessage(licenseText());
            case 2 -> page.setTitle(R.string.source_code).setMessage(R.string.source_details)
                    .setPositiveButton(R.string.save_source, (dialog, ignored) -> chooseDestination());
            default -> throw new IllegalArgumentException("Unknown settings page");
        }
        page.show().setOnDismissListener(dialog -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                show();
            }
        });
    }

    private String licenseText() {
        try (var reader = new InputStreamReader(
                activity.getAssets().open("COPYING"), StandardCharsets.UTF_8)) {
            StringBuilder text = new StringBuilder(activity.getString(R.string.license_heading));
            char[] buffer = new char[4096];
            int length;
            while ((length = reader.read(buffer)) != -1) {
                text.append(buffer, 0, length);
            }
            return text.toString();
        } catch (IOException error) {
            return activity.getString(R.string.license_unavailable);
        }
    }

    private void chooseDestination() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip")
                .putExtra(Intent.EXTRA_TITLE, SOURCE_ARCHIVE);
        try {
            activity.startActivityForResult(intent, saveRequest);
        } catch (ActivityNotFoundException error) {
            Toast.makeText(activity, R.string.source_save_failed, Toast.LENGTH_LONG).show();
        }
    }

    static void saveSource(Context context, Uri destination) {
        new Thread(() -> {
            int message = R.string.source_save_failed;
            try (var input = context.getAssets().open(SOURCE_ARCHIVE);
                 var output = context.getContentResolver().openOutputStream(destination, "w")) {
                if (output != null) {
                    byte[] buffer = new byte[16384];
                    int size;
                    while ((size = input.read(buffer)) != -1) {
                        output.write(buffer, 0, size);
                    }
                    output.flush();
                    message = R.string.source_saved;
                }
            } catch (IOException | SecurityException error) {
                message = R.string.source_save_failed;
            }
            int result = message;
            new Handler(Looper.getMainLooper()).post(
                    () -> Toast.makeText(context, result, Toast.LENGTH_LONG).show());
        }, "Save CW source").start();
    }
}
