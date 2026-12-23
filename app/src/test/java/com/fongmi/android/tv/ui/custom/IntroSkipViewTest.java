package com.fongmi.android.tv.ui.custom;

import android.app.Activity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.player.IntroSkipPlayback;
import com.fongmi.android.tv.player.PlayerManager;
import com.fongmi.android.tv.ui.dialog.IntroSkipColorDialog;

import com.fongmi.android.tv.player.IntroSkipSegmentColors;
import com.fongmi.android.tv.service.IntroSkipService;
import com.fongmi.android.tv.service.IntroSkipService.Segment.Kind;
import com.fongmi.android.tv.setting.Setting;
import com.github.catvod.Init;
import com.github.catvod.utils.Prefers;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;
import org.robolectric.shadows.ShadowLooper;

import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = android.app.Application.class)
public class IntroSkipViewTest {
    @Before public void setup() {
        Init.set(RuntimeEnvironment.getApplication());
        Prefers.getPrefers().edit().clear().commit();
    }

    @Test public void displayingSegmentsDoesNotOptIntoAutomaticSkipping() {
        assertFalse(Setting.shouldLoadIntroSkipPlan());
        assertFalse(Setting.isIntroSkipUndo());
        Setting.putIntroSkipHighlights(true);
        assertTrue(Setting.shouldLoadIntroSkipPlan());
        assertFalse(Setting.isIntroSkipEnabled());
        Setting.putIntroSkipMode(Setting.INTRO_SKIP_AUTO);
        Setting.putIntroSkipHighlights(false);
        assertTrue(Setting.shouldLoadIntroSkipPlan());
        assertTrue(Setting.isAutoSkipIntroOutro());
        assertFalse(Setting.isIntroSkipUndo());
    }

    @Test public void allSevenOpaquePcColorsRoundTripAndResetIndependently() {
        Kind[] kinds = {Kind.RECAP, Kind.INTRO, Kind.OUTRO, Kind.PREVIEW, Kind.POST_CREDITS,
                Kind.ADVERTISEMENT, Kind.INTERMISSION};
        int[] pc = {0xFF22B8CF, 0xFF38D9A9, 0xFFA78BFA, 0xFF4DABF7, 0xFFF783AC, 0xFFFF6B6B, 0xFFFFD43B};
        for (int i = 0; i < kinds.length; i++) {
            assertEquals(pc[i], IntroSkipSegmentColors.get(kinds[i]));
            IntroSkipSegmentColors.put(kinds[i], 0xFFABCDEF - i);
        }
        for (int i = 0; i < kinds.length; i++) assertEquals(0xFFABCDEF - i, IntroSkipSegmentColors.get(kinds[i]));
        IntroSkipSegmentColors.reset();
        for (int i = 0; i < kinds.length; i++) assertEquals(pc[i], IntroSkipSegmentColors.get(kinds[i]));
    }

    @Test public void manualOverridesAreTimeBasedAndUnknownDurationNeverPaints() {
        var plan = IntroSkipService.parseTheIntroDb(
                "{\"intro\":[{\"start_ms\":0,\"end_ms\":45000}]}", 2_700_000);
        var rail = new IntroSkipTimeline();
        rail.update(plan, 0, 0);
        assertNull(rail.kindAt(15_000, 0));
        assertEquals(Kind.INTRO, rail.kindAt(44_999, 2_700_000));
        assertNull(rail.kindAt(45_000, 2_700_000));
        rail.update(plan, 20_000, 60_000);
        assertEquals(Kind.INTRO, rail.kindAt(0, 2_700_000));
        assertNull(rail.kindAt(20_000, 2_700_000));
        assertNull(rail.kindAt(60_000, 2_700_000));
        assertEquals(Kind.OUTRO, rail.kindAt(2_640_000, 2_700_000));
        assertNull(rail.kindAt(2_640_000, 2_800_000));
        rail.update(IntroSkipService.IntroSkipPlan.empty(), 0, 0);
        assertNull(rail.kindAt(1_000, 2_700_000));
    }

    @Test @Config(application = App.class)
    public void colorDialogEditsOnlySelectedRowAndResetsAll() {
        var host = Robolectric.buildActivity(AppCompatActivity.class);
        host.get().setTheme(R.style.Theme_App);
        host.setup();
        try {
            IntroSkipColorDialog.show(host.get());
            ShadowLooper.idleMainLooper();
            AlertDialog list = (AlertDialog) ShadowDialog.getLatestDialog();
            assertEquals(7, list.getListView().getCount());
            list.getListView().performItemClick(list.getListView().getChildAt(1), 1, 1);
            ShadowLooper.idleMainLooper();
            AlertDialog picker = (AlertDialog) ShadowDialog.getLatestDialog();
            assertNotSame(list, picker);
            EditText input = findInput(picker.getWindow().getDecorView());
            assertNotNull(input);
            assertEquals("#38D9A9", input.getText().toString());
            input.setText("#123456");
            picker.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            assertEquals(0xFF123456, IntroSkipSegmentColors.get(Kind.INTRO));
            assertEquals(0xFF22B8CF, IntroSkipSegmentColors.get(Kind.RECAP));
            assertTrue(list.isShowing());
            list.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
            assertEquals(0xFF38D9A9, IntroSkipSegmentColors.get(Kind.INTRO));
            list.dismiss();
        } finally {
            host.pause().stop().destroy();
        }
    }

    private static EditText findInput(View view) {
        if (view instanceof EditText input) return input;
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                EditText input = findInput(group.getChildAt(i));
                if (input != null) return input;
            }
        }
        return null;
    }

    @Test @Config(application = App.class)
    public void automaticSeekCanBeUndoneByTouchOnceAndNeverAcrossEpisodes() {
        var host = Robolectric.buildActivity(Activity.class).setup();
        Activity activity = host.get();
        ViewGroup parent = activity.findViewById(android.R.id.content);
        IntroSkipUndo undo = new IntroSkipUndo(activity);
        var player = new PlayerManager(null) {
            long position = 12_345;
            @Override public boolean isReleased() { return false; }
            @Override public long getPosition() { return position; }
            @Override public long getDuration() { return 2_700_000; }
            @Override public void seekTo(long target) { position = target; }
        };
        try {
            var plan = IntroSkipService.parseTheIntroDb(
                "{\"intro\":[{\"start_ms\":0,\"end_ms\":45000}]}", 2_700_000);
            IntroSkipPlayback playback = new IntroSkipPlayback();
            playback.setUndoListener((segment, action) -> undo.show("Intro", action));
            playback.setResetListener(undo::dismiss);
            Setting.putIntroSkipMode(Setting.INTRO_SKIP_AUTO);
            Setting.putIntroSkipUndo(true);
            ReflectionHelpers.setField(playback, "plan", plan);
            int count = parent.getChildCount();
            assertTrue(playback.apply(player, () -> false));
            assertEquals(45_000, player.getPosition());
            assertEquals(count + 1, parent.getChildCount());
            View prompt = parent.getChildAt(count);
            prompt.performClick();
            assertEquals(12_345, player.getPosition());
            assertEquals(count, parent.getChildCount());
            assertFalse(playback.apply(player, () -> false));
            playback.reset();
            ReflectionHelpers.setField(playback, "plan", plan);
            assertTrue(playback.apply(player, () -> false));
            View stale = parent.getChildAt(count);
            playback.reset();
            player.seekTo(7_000);
            stale.performClick();
            assertEquals(7_000, player.getPosition());
            Setting.putIntroSkipUndo(false);
            ReflectionHelpers.setField(playback, "plan", plan);
            assertTrue(playback.apply(player, () -> false));
            assertEquals(45_000, player.getPosition());
            assertEquals(count, parent.getChildCount());
        } finally {
            player.release();
            host.pause().stop().destroy();
        }
    }

    @Test public void remoteUndoConsumesOnlyOneKeyPairAndExpiresAtFiveSeconds() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        IntroSkipUndo undo = new IntroSkipUndo(activity);
        int[] calls = {0};
        KeyEvent down = new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER);
        KeyEvent up = new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER);
        undo.show("Intro", () -> calls[0]++);
        assertTrue(undo.dispatchKeyEvent(down));
        assertTrue(undo.dispatchKeyEvent(up));
        assertFalse(undo.dispatchKeyEvent(down));
        assertEquals(1, calls[0]);
        undo.show("Intro", () -> calls[0]++);
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS);
        assertFalse(undo.dispatchKeyEvent(down));
        assertEquals(1, calls[0]);
        undo.show("Intro", () -> calls[0]++);
        undo.dismiss();
        assertFalse(undo.dispatchKeyEvent(down));
    }
}
