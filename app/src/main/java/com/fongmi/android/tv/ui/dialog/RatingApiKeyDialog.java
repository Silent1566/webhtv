package com.fongmi.android.tv.ui.dialog;

import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.TmdbConfig;
import com.fongmi.android.tv.databinding.DialogRatingApiKeyBinding;
import com.fongmi.android.tv.service.TmdbConfigTestService;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.theme.WebHtvAlertDialogBuilder;
import com.fongmi.android.tv.utils.Task;

public enum RatingApiKeyDialog {
    OMDB(R.string.setting_omdb_api_key, R.string.dialog_omdb_api_key_label,
            R.string.dialog_omdb_api_key_hint, R.string.dialog_omdb_api_key_tip),
    MDBLIST(R.string.setting_mdblist_api_key, R.string.dialog_mdblist_api_key_label,
            R.string.dialog_mdblist_api_key_hint, R.string.dialog_mdblist_api_key_tip);

    private final int title, purpose, hint, link;

    RatingApiKeyDialog(int title, int purpose, int hint, int link) {
        this.title = title;
        this.purpose = purpose;
        this.hint = hint;
        this.link = link;
    }

    private String key(TmdbConfig config) {
        return this == OMDB ? config.getOmdbApiKey() : config.getMdblistApiKey();
    }

    @StringRes
    public int status(TmdbConfig config) {
        return key(config).isEmpty() ? R.string.setting_unconfigured : R.string.setting_configured;
    }

    public AlertDialog show(FragmentActivity activity, Runnable onSaved) {
        var builder = new WebHtvAlertDialogBuilder(activity, R.style.Theme_WebHTV_Dialog);
        var binding = DialogRatingApiKeyBinding.inflate(LayoutInflater.from(builder.getContext()));
        binding.purpose.setText(purpose);
        binding.keyLink.setText(link);
        binding.ratingKeyInput.setHint(hint);
        binding.ratingKeyInput.setText(key(TmdbConfig.objectFrom(Setting.getTmdbConfig())));
        builder.setTitle(title).setView(binding.getRoot())
                .setNegativeButton(R.string.dialog_negative, null)
                .setPositiveButton(R.string.dialog_positive, (d, which) -> {
                    TmdbConfig current = TmdbConfig.objectFrom(Setting.getTmdbConfig());
                    String value = binding.ratingKeyInput.getText().toString().trim();
                    if (this == OMDB) current.setOmdbApiKey(value);
                    else current.setMdblistApiKey(value);
                    Setting.putTmdbConfig(current.toJson());
                    onSaved.run();
                });
        if (this == OMDB) builder.setNeutralButton(R.string.dialog_tmdb_test_config, null);
        AlertDialog dialog = builder.show();
        if (this == OMDB) {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(button ->
                    testOmdb(activity, dialog, button, binding.ratingKeyInput.getText().toString().trim()));
        }
        LightDialog.apply(dialog);
        return dialog;
    }

    private static void testOmdb(FragmentActivity activity, AlertDialog dialog, View button, String key) {
        button.setEnabled(false);
        Task.execute(() -> {
            TmdbConfigTestService.Check result = TmdbConfigTestService.testOmdb(key);
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed() || !dialog.isShowing()) return;
                button.setEnabled(true);
                String message = result.success
                        ? activity.getString(R.string.dialog_tmdb_test_omdb_success, result.latencyMillis)
                        : activity.getString(R.string.dialog_tmdb_test_omdb_failed, result.message, result.latencyMillis);
                new WebHtvAlertDialogBuilder(activity, R.style.Theme_WebHTV_Dialog)
                        .setTitle(R.string.dialog_tmdb_test_result_title)
                        .setMessage(message)
                        .setPositiveButton(R.string.dialog_positive, null)
                        .show();
            });
        });
    }
}
