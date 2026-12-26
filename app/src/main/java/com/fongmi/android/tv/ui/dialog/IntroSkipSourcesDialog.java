package com.fongmi.android.tv.ui.dialog;

import android.app.Activity;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.AdapterMetadataFieldSourceBinding;
import com.fongmi.android.tv.player.IntroSkipKinds;
import com.fongmi.android.tv.service.IntroSkipService.Segment.Kind;
import com.fongmi.android.tv.service.IntroSkipSourceRules;
import com.fongmi.android.tv.service.IntroSkipSourceRules.Provider;
import com.fongmi.android.tv.setting.IntroSkipSourcePreferences;
import com.fongmi.android.tv.theme.WebHtvAlertDialogBuilder;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Util;
import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.textview.MaterialTextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class IntroSkipSourcesDialog {
    private static final Kind[] KINDS = {Kind.RECAP, Kind.INTRO, Kind.OUTRO, Kind.PREVIEW,
            Kind.POST_CREDITS, Kind.ADVERTISEMENT, Kind.INTERMISSION};

    private final List<Section> sections = new ArrayList<>();
    private final Runnable onChanged;
    private final Context context;
    private final LinearLayout content;
    private final AlertDialog dialog;
    private IntroSkipSourceRules rules = IntroSkipSourcePreferences.get();

    public static String summary() {
        IntroSkipSourceRules rules = IntroSkipSourcePreferences.get();
        if (!rules.anyEnabled()) return ResUtil.getString(R.string.intro_skip_sources_off);
        int custom = 0;
        for (Kind kind : KINDS) if (!rules.inherits(kind)) custom++;
        return custom == 0 ? priority(rules.global()) : ResUtil.getString(R.string.intro_skip_sources_summary, custom, KINDS.length);
    }

    private static String priority(List<Provider> order) {
        if (order.isEmpty()) return ResUtil.getString(R.string.intro_skip_sources_off);
        List<String> labels = new ArrayList<>();
        for (Provider provider : order) labels.add(provider.label());
        return String.join(" → ", labels);
    }

    public static AlertDialog show(Activity activity, Runnable onChanged) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return null;
        return new IntroSkipSourcesDialog(activity, onChanged).dialog;
    }

    private IntroSkipSourcesDialog(Activity activity, Runnable onChanged) {
        this.onChanged = onChanged;
        var builder = new WebHtvAlertDialogBuilder(activity, R.style.Theme_WebHTV_Dialog);
        context = builder.getContext();
        ScrollView scroll = new ScrollView(context);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(8), dp(16), dp(8));
        scroll.addView(content);
        hint(R.string.intro_skip_sources_ids);
        sections.add(new Section(null));
        hint(R.string.intro_skip_sources_hint);
        for (Kind kind : KINDS) sections.add(new Section(kind));
        dialog = builder.setTitle(R.string.setting_intro_skip_sources)
                .setView(scroll)
                .setNeutralButton(R.string.intro_skip_sources_reset, null)
                .setPositiveButton(R.string.dialog_close, null)
                .create();
        dialog.show();
        LightDialog.apply(dialog);
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> save(IntroSkipSourceRules.defaults()));
        View first = refresh();
        if (Util.isLeanback()) first.requestFocus();
    }

    private int dp(int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private void hint(int text) {
        TextView hint = new MaterialTextView(context);
        hint.setText(text);
        hint.setTextSize(14);
        hint.setPadding(0, dp(8), 0, dp(8));
        content.addView(hint);
    }

    private void save(IntroSkipSourceRules next) {
        IntroSkipSourcePreferences.set(next);
        rules = next;
        refresh();
        if (onChanged != null) onChanged.run();
    }

    private final class Section {
        final Kind kind; // null is the global order
        final String title;
        final TextView header;
        final LinearLayout sources = new LinearLayout(context);
        final Map<Provider, AdapterMetadataFieldSourceBinding> rows = new EnumMap<>(Provider.class);

        Section(Kind kind) {
            this.kind = kind;
            title = kind == null ? context.getString(R.string.intro_skip_sources_global) : IntroSkipKinds.nameOf(kind);
            if (kind == null) {
                header = new MaterialTextView(context);
            } else {
                MaterialCheckBox custom = new MaterialCheckBox(context);
                custom.setId(View.generateViewId());
                custom.setBackgroundResource(R.drawable.selector_dialog_surface_row);
                custom.setMinHeight(dp(56));
                custom.setFocusable(true);
                custom.setOnClickListener(v -> save(rules.withOrder(kind, custom.isChecked() ? rules.order(kind) : null)));
                header = custom;
            }
            header.setPadding(dp(4), dp(8), dp(4), dp(8));
            header.setTextSize(15);
            content.addView(header);
            sources.setOrientation(LinearLayout.VERTICAL);
            content.addView(sources);
        }

        private List<Provider> active() {
            return kind == null ? rules.global() : rules.order(kind);
        }

        void refresh(List<View[]> focus) {
            List<Provider> active = active();
            String order = priority(active);
            if (header instanceof MaterialCheckBox custom) {
                boolean inherit = rules.inherits(kind);
                custom.setChecked(!inherit);
                custom.setText(context.getString(R.string.intro_skip_sources_customize, title) + "\n"
                        + (inherit ? context.getString(R.string.intro_skip_sources_inherit, order) : order));
                focus.add(new View[]{custom});
                sources.setVisibility(inherit ? View.GONE : View.VISIBLE);
                if (inherit) return;
            } else {
                header.setText(title + "\n" + order);
            }
            List<Provider> displayed = new ArrayList<>(active);
            for (Provider p : Provider.values()) {
                if (IntroSkipSourceRules.supports(kind, p) && !active.contains(p)) displayed.add(p);
            }
            for (int i = 0; i < displayed.size(); i++) {
                Provider p = displayed.get(i);
                var row = rows.computeIfAbsent(p, this::createRow);
                View root = row.getRoot();
                if (sources.indexOfChild(root) != i) {
                    sources.removeView(root);
                    sources.addView(root, i);
                }
                boolean allowed = kind == null || rules.global().contains(p);
                boolean checked = active.contains(p);
                String label = checked ? context.getString(R.string.metadata_fields_ordered, i + 1, p.label()) : p.label();
                row.sourceEnabled.setText(allowed ? label : context.getString(R.string.intro_skip_sources_blocked, label));
                row.sourceEnabled.setEnabled(allowed);
                row.sourceEnabled.setChecked(checked);
                row.moveUp.setEnabled(checked && i > 0);
                row.moveDown.setEnabled(checked && i + 1 < active.size());
                if (allowed) focus.add(new View[]{row.sourceEnabled, row.moveUp, row.moveDown});
            }
        }

        private AdapterMetadataFieldSourceBinding createRow(Provider p) {
            var row = AdapterMetadataFieldSourceBinding.inflate(LayoutInflater.from(context), sources, false);
            row.dragHandle.setVisibility(View.GONE);
            row.sourceEnabled.setId(View.generateViewId());
            row.moveUp.setId(View.generateViewId());
            row.moveDown.setId(View.generateViewId());
            row.sourceEnabled.setContentDescription(context.getString(R.string.metadata_fields_source_label, title, p.label()));
            row.moveUp.setContentDescription(context.getString(R.string.metadata_fields_move_label, title, p.label(), context.getString(R.string.intro_skip_sources_up)));
            row.moveDown.setContentDescription(context.getString(R.string.metadata_fields_move_label, title, p.label(), context.getString(R.string.intro_skip_sources_down)));
            row.sourceEnabled.setOnClickListener(v -> edit(p, 0, v));
            row.moveUp.setOnClickListener(v -> edit(p, -1, v));
            row.moveDown.setOnClickListener(v -> edit(p, 1, v));
            return row;
        }

        private void edit(Provider p, int delta, View control) {
            if (!control.isEnabled()) return;
            boolean focused = control.hasFocus();
            List<Provider> order = new ArrayList<>(kind == null ? rules.global() : rules.configured(kind));
            if (delta == 0) {
                if (!order.remove(p)) order.add(p);
            } else {
                // Swap the two visible priorities, leaving globally disabled entries in their saved slots.
                List<Provider> active = active();
                Provider target = active.get(active.indexOf(p) + delta);
                Collections.swap(order, order.indexOf(p), order.indexOf(target));
            }
            save(kind == null ? rules.withGlobal(order) : rules.withOrder(kind, order));
            if (focused) (control.isEnabled() ? control : rows.get(p).sourceEnabled).requestFocus();
        }
    }

    private View refresh() {
        List<View[]> rows = new ArrayList<>();
        for (Section section : sections) section.refresh(rows);
        rows.add(new View[]{dialog.getButton(AlertDialog.BUTTON_NEUTRAL), dialog.getButton(AlertDialog.BUTTON_POSITIVE)});
        for (int i = 0; i < rows.size(); i++) {
            View[] row = rows.get(i);
            View left = null;
            for (int j = 0; j < row.length; j++) {
                View view = row[j];
                if (!view.isEnabled()) continue;
                view.setNextFocusUpId(i == 0 ? view.getId() : target(rows.get(i - 1), j));
                view.setNextFocusDownId(i + 1 == rows.size() ? view.getId() : target(rows.get(i + 1), j));
                view.setNextFocusLeftId(left == null ? view.getId() : left.getId());
                view.setNextFocusRightId(view.getId());
                if (left != null) left.setNextFocusRightId(view.getId());
                left = view;
            }
        }
        return rows.get(0)[0];
    }

    private static int target(View[] row, int column) {
        return column < row.length && row[column].isEnabled() ? row[column].getId() : row[0].getId();
    }
}
