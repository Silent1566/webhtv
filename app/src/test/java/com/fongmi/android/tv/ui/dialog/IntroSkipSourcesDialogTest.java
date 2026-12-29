package com.fongmi.android.tv.ui.dialog;

import android.view.View;
import android.widget.CheckBox;

import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.FragmentActivity;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.player.IntroSkipKinds;
import com.fongmi.android.tv.service.IntroSkipService.Segment.Kind;
import com.fongmi.android.tv.service.IntroSkipSourceRules.Provider;
import com.fongmi.android.tv.setting.IntroSkipSourcePreferences;
import com.fongmi.android.tv.setting.Setting;
import com.github.catvod.Init;
import com.github.catvod.utils.Prefers;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowLooper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import static com.fongmi.android.tv.service.IntroSkipSourceRules.Provider.INTRO_DB;
import static com.fongmi.android.tv.service.IntroSkipSourceRules.Provider.THE_INTRO_DB;
import static com.fongmi.android.tv.service.IntroSkipSourceRules.Provider.TODB;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
@Config(sdk = 28, application = IntroSkipSourcesDialogTest.TestApp.class)
public class IntroSkipSourcesDialogTest {
    public static class TestApp extends App {
        @Override public void onCreate() { Init.set(this); }
    }

    private ActivityController<FragmentActivity> controller;
    private FragmentActivity activity;
    private AlertDialog dialog;
    private String summary;

    @Before public void setUp() {
        controller = Robolectric.buildActivity(FragmentActivity.class).setup();
        activity = controller.get();
        Prefers.getPrefers().edit().clear().commit();
    }

    private void open() {
        if (dialog != null) dialog.dismiss();
        dialog = IntroSkipSourcesDialog.show(activity, () -> summary = IntroSkipSourcesDialog.summary());
        ShadowLooper.idleMainLooper();
    }

    @After public void tearDown() {
        if (dialog != null) dialog.dismiss();
        controller.pause().stop().destroy();
    }

    @Test public void globalReorderAndAllOffPersistAndResetLeavesPlaybackOptionsUntouched() {
        Setting.putIntroSkipHighlights(true);
        Setting.putIntroSkipUndo(true);
        Setting.putIntroSkipKinds(Setting.INTRO_SKIP_KIND_OUTRO);
        var before = new HashMap<>(Prefers.getPrefers().getAll());
        open();
        assertEquals(before, Prefers.getPrefers().getAll());
        move(null, INTRO_DB, R.string.intro_skip_sources_down).performClick();
        assertEquals(List.of(THE_INTRO_DB, INTRO_DB, TODB), IntroSkipSourcePreferences.get().global());
        assertTrue(summary.startsWith("TheIntroDB"));
        customize(Kind.INTRO).performClick();
        for (Provider p : Provider.values()) source(null, p).performClick();
        assertEquals(activity.getString(R.string.intro_skip_sources_off), summary);
        open();
        assertTrue(IntroSkipSourcePreferences.get().global().isEmpty());
        assertFalse(source(null, INTRO_DB).isChecked());
        assertFalse(source(Kind.INTRO, TODB).isEnabled());
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
        assertTrue(dialog.isShowing());
        assertEquals(List.of(INTRO_DB, THE_INTRO_DB, TODB), IntroSkipSourcePreferences.get().global());
        assertTrue(IntroSkipSourcePreferences.get().inherits(Kind.INTRO));
        assertFalse(customize(Kind.INTRO).isChecked());
        assertTrue(source(null, INTRO_DB).isChecked());
        assertFalse(Setting.isIntroSkipEnabled());
        assertTrue(Setting.isIntroSkipHighlights());
        assertTrue(Setting.isIntroSkipUndo());
        assertEquals(Setting.INTRO_SKIP_KIND_OUTRO, Setting.getIntroSkipKinds());
    }

    @Test public void customOrderSurvivesGlobalDisableAndMovesPastBlockedSources() {
        open();
        customize(Kind.INTRO).performClick();
        move(Kind.INTRO, TODB, R.string.intro_skip_sources_up).performClick();
        source(null, TODB).performClick();
        assertFalse(source(Kind.INTRO, TODB).isEnabled());
        assertFalse(customize(Kind.INTRO).getText().toString().contains("TODB"));
        assertEquals(List.of(INTRO_DB, TODB, THE_INTRO_DB), IntroSkipSourcePreferences.get().configured(Kind.INTRO));
        move(Kind.INTRO, THE_INTRO_DB, R.string.intro_skip_sources_up).performClick();
        assertEquals(List.of(THE_INTRO_DB, INTRO_DB), IntroSkipSourcePreferences.get().order(Kind.INTRO));
        source(null, TODB).performClick();
        open();
        assertEquals(List.of(THE_INTRO_DB, TODB, INTRO_DB), IntroSkipSourcePreferences.get().order(Kind.INTRO));
        assertEquals(List.of(INTRO_DB, THE_INTRO_DB, TODB), IntroSkipSourcePreferences.get().order(Kind.OUTRO));
        assertTrue(source(Kind.INTRO, TODB).isChecked());
        customize(Kind.INTRO).performClick();
        assertTrue(IntroSkipSourcePreferences.get().inherits(Kind.INTRO));
        assertEquals(List.of(INTRO_DB, THE_INTRO_DB, TODB), IntroSkipSourcePreferences.get().order(Kind.INTRO));
    }

    @Test public void everyKindCanBeExplicitlyOffAndReturnToInheritance() {
        open();
        for (Kind kind : Kind.values()) {
            assertFalse(customize(kind).isChecked());
            customize(kind).performClick();
            List<Provider> supported = switch (kind) {
                case ADVERTISEMENT, INTERMISSION -> List.of(TODB);
                case PREVIEW -> List.of(THE_INTRO_DB, TODB);
                default -> List.of(INTRO_DB, THE_INTRO_DB, TODB);
            };
            for (Provider p : Provider.values()) {
                if (supported.contains(p)) source(kind, p).performClick();
                else assertNull(find(sourceLabel(kind, p)));
            }
            assertTrue(customize(kind).getText().toString().contains(activity.getString(R.string.intro_skip_sources_off)));
        }
        open();
        for (Kind kind : Kind.values()) {
            assertTrue(customize(kind).isChecked());
            assertFalse(IntroSkipSourcePreferences.get().inherits(kind));
            assertTrue(IntroSkipSourcePreferences.get().order(kind).isEmpty());
            customize(kind).performClick();
            assertTrue(IntroSkipSourcePreferences.get().inherits(kind));
            assertFalse(IntroSkipSourcePreferences.get().order(kind).isEmpty());
        }
    }

    @Test public void dpadSkipsDisabledArrowsAndFocusTracksTheMovedSource() {
        open();
        CheckBox first = source(null, INTRO_DB);
        assertTrue(first.requestFocus());
        assertSame(move(null, INTRO_DB, R.string.intro_skip_sources_down), first.focusSearch(View.FOCUS_RIGHT));
        View up = move(null, TODB, R.string.intro_skip_sources_up);
        assertTrue(up.requestFocus());
        up.performClick();
        ShadowLooper.idleMainLooper();
        assertTrue(move(null, TODB, R.string.intro_skip_sources_up).hasFocus());
        move(null, TODB, R.string.intro_skip_sources_up).performClick();
        ShadowLooper.idleMainLooper();
        assertFalse(move(null, TODB, R.string.intro_skip_sources_up).isEnabled());
        assertTrue(source(null, TODB).hasFocus());
        assertSame(source(null, INTRO_DB), source(null, TODB).focusSearch(View.FOCUS_DOWN));
        CheckBox intro = customize(Kind.INTRO);
        assertTrue(intro.requestFocus());
        intro.performClick();
        ShadowLooper.idleMainLooper();
        assertSame(source(Kind.INTRO, TODB), intro.focusSearch(View.FOCUS_DOWN));
        assertSame(dialog.getButton(AlertDialog.BUTTON_NEUTRAL), customize(Kind.INTERMISSION).focusSearch(View.FOCUS_DOWN));
    }

    private CheckBox customize(Kind kind) {
        String label = activity.getString(R.string.intro_skip_sources_customize, IntroSkipKinds.nameOf(kind));
        ArrayList<View> matches = new ArrayList<>();
        dialog.getWindow().getDecorView().findViewsWithText(matches, label, View.FIND_VIEWS_WITH_TEXT);
        assertEquals(label, 1, matches.size());
        return (CheckBox) matches.get(0);
    }

    private String section(Kind kind) {
        return kind == null ? activity.getString(R.string.intro_skip_sources_global) : IntroSkipKinds.nameOf(kind);
    }

    private String sourceLabel(Kind kind, Provider p) {
        return activity.getString(R.string.metadata_fields_source_label, section(kind), p.label());
    }

    private CheckBox source(Kind kind, Provider p) {
        String label = sourceLabel(kind, p);
        View view = find(label);
        assertNotNull(label, view);
        return (CheckBox) view;
    }

    private View move(Kind kind, Provider p, int direction) {
        String label = activity.getString(R.string.metadata_fields_move_label, section(kind), p.label(), activity.getString(direction));
        View view = find(label);
        assertNotNull(label, view);
        return view;
    }

    private View find(String description) {
        ArrayList<View> matches = new ArrayList<>();
        dialog.getWindow().getDecorView().findViewsWithText(matches, description, View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        for (View view : matches) if (description.contentEquals(view.getContentDescription())) return view;
        return null;
    }
}
