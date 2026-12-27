package com.fongmi.android.tv.api.loader;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.theme.WebHtvAlertDialogBuilder;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/** Asks the user before loading an otherwise valid JAR whose digest disagrees with the config. */
final class JarTrustDialog {

    private static final long WAIT_TIMEOUT_MS = TimeUnit.SECONDS.toMillis(120);
    private static final long UI_RETRY_MS = 250L;

    private JarTrustDialog() {
    }

    static boolean confirm(String expectedMd5, String actualMd5) {
        return confirm(expectedMd5, actualMd5, WAIT_TIMEOUT_MS);
    }

    static boolean confirm(String expectedMd5, String actualMd5, long waitTimeoutMs) {
        if (Looper.myLooper() == Looper.getMainLooper() || App.get() == null) return false;
        CountDownLatch done = new CountDownLatch(1);
        AtomicBoolean accepted = new AtomicBoolean();
        AtomicBoolean decided = new AtomicBoolean();
        AtomicReference<AlertDialog> current = new AtomicReference<>();
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable show = new Runnable() {
            @Override
            public void run() {
                if (done.getCount() == 0) return;
                Activity activity = App.activity();
                if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
                    handler.postDelayed(this, UI_RETRY_MS);
                    return;
                }
                try {
                    AlertDialog dialog = build(activity, expectedMd5, actualMd5, value -> {
                        if (!decided.compareAndSet(false, true)) return;
                        accepted.set(Boolean.TRUE.equals(value));
                        done.countDown();
                    });
                    if (!current.compareAndSet(null, dialog)) {
                        dialog.dismiss();
                        return;
                    }
                    dialog.setOnDismissListener(ignored -> {
                        current.compareAndSet(dialog, null);
                        if (decided.compareAndSet(false, true)) accepted.set(false);
                        done.countDown();
                    });
                    dialog.show();
                } catch (RuntimeException unavailable) {
                    handler.postDelayed(this, UI_RETRY_MS);
                }
            }
        };
        handler.post(show);
        try {
            if (!done.await(waitTimeoutMs, TimeUnit.MILLISECONDS)) {
                accepted.set(false);
                App.post(() -> {
                    AlertDialog dialog = current.getAndSet(null);
                    if (dialog != null) dialog.dismiss();
                });
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            accepted.set(false);
            App.post(() -> {
                AlertDialog dialog = current.getAndSet(null);
                if (dialog != null) dialog.dismiss();
            });
        }
        return accepted.get() && done.getCount() == 0;
    }

    static AlertDialog build(Activity activity, String expectedMd5, String actualMd5,
                             Consumer<Boolean> onChoice) {
        AlertDialog dialog = new WebHtvAlertDialogBuilder(activity, R.style.Theme_WebHTV_Dialog)
                .setTitle(R.string.jar_md5_mismatch_title)
                .setMessage(activity.getString(R.string.jar_md5_mismatch_message, expectedMd5, actualMd5))
                .setNegativeButton(R.string.dialog_cancel, (ignored, which) -> onChoice.accept(Boolean.FALSE))
                .setPositiveButton(R.string.jar_md5_mismatch_load, (ignored, which) -> onChoice.accept(Boolean.TRUE))
                .setCancelable(true)
                .create();
        return dialog;
    }
}
