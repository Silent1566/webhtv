package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.player.IntroSkipKinds;
import com.fongmi.android.tv.player.IntroSkipSegmentColors;
import com.fongmi.android.tv.service.IntroSkipService.Segment.Kind;
import com.fongmi.android.tv.theme.ThemeColorPickerDialog;
import com.fongmi.android.tv.theme.WebHtvAlertDialogBuilder;

import java.util.Locale;

public final class IntroSkipColorDialog {
    private IntroSkipColorDialog() {}

    private static String hex(Kind kind) {
        return String.format(Locale.ROOT, "#%06X", IntroSkipSegmentColors.get(kind) & 0xFFFFFF);
    }

    public static void show(Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        int size = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        Kind[] kinds = {Kind.RECAP, Kind.INTRO, Kind.OUTRO, Kind.PREVIEW, Kind.POST_CREDITS,
                Kind.ADVERTISEMENT, Kind.INTERMISSION};
        ArrayAdapter<Kind> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_list_item_1, kinds) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView label = (TextView) super.getView(position, recycled, parent);
                Kind kind = getItem(position);
                label.setText(IntroSkipKinds.nameOf(kind) + "   " + hex(kind));
                GradientDrawable swatch = new GradientDrawable();
                swatch.setShape(GradientDrawable.OVAL);
                swatch.setColor(IntroSkipSegmentColors.get(kind));
                swatch.setStroke(Math.max(1, size / 20), label.getCurrentTextColor());
                swatch.setBounds(0, 0, size, size);
                label.setCompoundDrawablesRelative(swatch, null, null, null);
                label.setCompoundDrawablePadding(size / 2);
                return label;
            }
        };
        AlertDialog dialog = new WebHtvAlertDialogBuilder(activity, R.style.Theme_WebHTV_Dialog)
                .setTitle(R.string.setting_intro_skip_colors)
                .setAdapter(adapter, null)
                .setNeutralButton(R.string.intro_skip_reset_colors, null)
                .setPositiveButton(R.string.dialog_positive, null)
                .create();
        dialog.show();
        LightDialog.apply(dialog);
        // Keep the list and the selected TV row in place while editing several colors.
        dialog.getListView().setOnItemClickListener((parent, view, position, id) -> {
            Kind kind = adapter.getItem(position);
            ThemeColorPickerDialog.create(activity, IntroSkipKinds.nameOf(kind), hex(kind), value -> {
                IntroSkipSegmentColors.put(kind, Color.parseColor(value));
                adapter.notifyDataSetChanged();
            }).show();
        });
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            IntroSkipSegmentColors.reset();
            adapter.notifyDataSetChanged();
        });
    }
}
