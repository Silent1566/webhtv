package com.fongmi.android.tv.ui.dialog;

import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;

import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.adapter.EpisodeGroupAdapter;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowLooper;

import java.util.List;
import java.util.Map;

import static android.view.View.MeasureSpec.EXACTLY;
import static android.view.View.MeasureSpec.makeMeasureSpec;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = ShortDramaEpisodeListDialogTest.TestApp.class, qualifiers = "w400dp-h850dp-port-mdpi")
public class ShortDramaEpisodeListDialogTest {

    public static class TestApp extends App {
        @Override
        public void onCreate() {
        }
    }

    public static class HostActivity extends FragmentActivity implements EpisodeAdapter.OnClickListener {
        private Episode clicked;

        @Override
        public void onItemClick(Episode item) {
            clicked = item;
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void attachedPanelFollowsActualWindowBeforeDisplayMetricsCatchUp() {
        withDialog(EpisodeListDialog.create().shortDrama(true).flags(List.of(episodes(62, 33, false))), (dialog, activity) -> {
            FrameLayout overlay = (FrameLayout) dialog.requireView();
            View panel = overlay.getChildAt(0);
            assertTrue(overlay.getHeight() > 0);
            assertBottomPanel(panel, overlay.getWidth(), overlay.getHeight());
            layout(dialog, 360, 700);
            assertBottomPanel(panel, 360, 700);
            ControlDialogLayoutTest.capture("short-drama-episodes-portrait", overlay);

            layout(dialog, 850, 400);
            assertEquals(850, panel.getRight());
            assertEquals(0, panel.getTop());
            assertEquals(400, panel.getBottom());
            assertTrue(panel.getLeft() > 0);
            ControlDialogLayoutTest.capture("short-drama-episodes-landscape", overlay);

            layout(dialog, 250, 190);
            assertEquals(250, panel.getRight());
            assertEquals(190, panel.getBottom());
            assertTrue(panel.getLeft() >= 0);

            overlay.setPadding(8, 10, 12, 20);
            layout(dialog, 360, 700);
            assertEquals(8, panel.getLeft());
            assertEquals(348, panel.getRight());
            assertEquals(680, panel.getBottom());
        });
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void compactPortraitKeepsOneEpisodeRowClickable() {
        checkCompactPanel(240, 245, false);
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void compactPortraitWithSeasonsKeepsOneEpisodeRowClickable() {
        checkCompactPanel(320, 330, true);
    }

    private static void checkCompactPanel(int width, int height, boolean seasons) {
        Flag flag = episodes(62, 1, false);
        var settings = EpisodeListDialog.create().shortDrama(true).flags(List.of(flag));
        if (seasons) settings.seasons(List.of(1, 2), Map.of(1, 31, 2, 31));
        withDialog(settings, (dialog, activity) -> {
            View panel = layout(dialog, width, height);
            ControlDialogLayoutTest.capture("short-drama-compact-" + width, dialog.requireView());
            assertEquals(height, panel.getBottom());
            assertTrue(panel.getTop() >= 0);
            RecyclerView grid = episodeView(dialog);
            int usable = grid.getHeight() - grid.getPaddingBottom();
            assertTrue("No room for a full episode row: " + usable, usable >= 40);
            assertEpisodeVisible(dialog, 0);
            View target = grid.getLayoutManager().findViewByPosition(1);
            assertTrue(target != null && target.getTop() >= 0 && target.getBottom() <= usable);
            View button = target.findViewById(R.id.text);
            assertTrue(button.isShown() && button.performClick());
            assertSame(flag.getEpisodes().get(1), activity.clicked);
        });
    }

    @Test
    public void outsideTapAndBackDismissDialogWithoutClosingHost() {
        withDialog(EpisodeListDialog.create().shortDrama(true), (dialog, activity) -> {
            View panel = layout(dialog, 360, 700);
            tap(dialog.requireView(), 2, panel.getTop() + 2);
            assertTrue(dialog.requireDialog().isShowing());
            tap(dialog.requireView(), 2, 2);
            activity.getSupportFragmentManager().executePendingTransactions();
            assertFalse(dialog.isAdded());
            assertFalse(activity.isFinishing());
        });
        withDialog(EpisodeListDialog.create().shortDrama(true), (dialog, activity) -> {
            layout(dialog, 360, 700);
            dialog.requireDialog().onBackPressed();
            ShadowLooper.idleMainLooper();
            activity.getSupportFragmentManager().executePendingTransactions();
            assertFalse(dialog.isAdded());
            assertFalse(activity.isFinishing());
        });
    }

    @Test
    public void forwardModeShowsOnlySelectedGroupAndTailClickPlaysOriginalEpisode() {
        Flag flag = episodes(61, 30, false);
        withDialog(EpisodeListDialog.create().flags(List.of(flag)).shortDrama(true), (dialog, activity) -> {
            layout(dialog, 360, 700);
            EpisodeGroupAdapter groups = groups(dialog);
            assertEquals(List.of("1-30", "31-60", "61"), labels(groups));
            assertTrue(groups.getItems().get(0).selected);
            assertEquals(30, episodes(dialog).getItemCount());
            assertSame(flag.getEpisodes().get(29), episodes(dialog).getActivated());
            assertEpisodeVisible(dialog, 29);

            groupView(dialog).getLayoutManager().findViewByPosition(2).performClick();
            layout(dialog, 360, 700);
            assertTrue(groups.getItems().get(2).selected);
            assertEquals(1, episodes(dialog).getItemCount());
            episodeView(dialog).getLayoutManager().findViewByPosition(0).findViewById(R.id.text).performClick();
            assertSame(flag.getEpisodes().get(60), activity.clicked);
        });
    }

    @Test
    public void reverseModeKeepsSameBoundariesAndHighlightsCurrentEpisodeInItsSlice() {
        Flag flag = episodes(61, 31, true);
        var dialog = EpisodeListDialog.create().flags(List.of(flag)).reverse(true).shortDrama(true);
        withDialog(dialog, (opened, activity) -> {
            layout(opened, 360, 700);
            EpisodeGroupAdapter groups = groups(opened);
            assertEquals(List.of("61", "60-31", "30-1"), labels(groups));
            assertTrue(groups.getItems().get(1).selected);
            assertEquals(30, episodes(opened).getItemCount());
            assertSame(flag.getEpisodes().get(30), episodes(opened).getActivated());
            assertEpisodeVisible(opened, 29);
            layout(opened, 320, 620);
            assertEpisodeVisible(opened, 29);
            assertTrue(groups.getItems().get(1).selected);
        });
    }

    @Test
    public void reversedShortDramaOpensTheCurrentSeasonAndUsesGlobalNumbers() {
        Flag flag = episodes(62, 59, true);
        var settings = EpisodeListDialog.create().shortDrama(true).flags(List.of(flag)).reverse(true)
                .seasons(List.of(1, 2), Map.of(1, 20, 2, 42));
        withDialog(settings, (dialog, activity) -> {
            layout(dialog, 360, 700);
            assertEquals(List.of("62-51", "50-21"), labels(groups(dialog)));
            assertSame(flag.getEpisodes().get(3), episodes(dialog).getActivated());
            assertEpisodeVisible(dialog, 3);
            RecyclerView seasons = dialog.requireView().findViewById(R.id.season);
            seasons.getLayoutManager().findViewByPosition(0).performClick();
            layout(dialog, 360, 700);
            assertEquals(List.of("20-1"), labels(groups(dialog)));
            assertSame(flag.getEpisodes().get(42), episodes(dialog).getItems().get(0));
        });
    }

    @Test
    public void ordinaryAndTmdbGroupingRemainContinuousByDefault() {
        Flag flag = episodes(38, 31, false);
        withDialog(EpisodeListDialog.create().flags(List.of(flag)), (dialog, activity) -> {
            View panel = layout(dialog, 400, 850);
            assertEquals(0, panel.getTop());
            assertTrue(panel.getLeft() > 0);
            assertEquals(List.of("1-20", "21-38"), labels(groups(dialog)));
            assertEquals(38, episodes(dialog).getItemCount());
        });
        Flag tmdb = episodes(503, 31, false);
        withDialog(EpisodeListDialog.create().flags(List.of(tmdb)).tmdbCard(true), (dialog, activity) -> {
            layout(dialog, 400, 850);
            assertEquals("1-50", labels(groups(dialog)).get(0));
            assertEquals("501-503", labels(groups(dialog)).get(10));
            assertEquals(503, episodes(dialog).getItemCount());
        });
    }

    private static List<String> labels(EpisodeGroupAdapter adapter) {
        return adapter.getItems().stream().map(group -> group.name).toList();
    }

    private static EpisodeGroupAdapter groups(EpisodeListDialog dialog) {
        return (EpisodeGroupAdapter) groupView(dialog).getAdapter();
    }

    private static EpisodeAdapter episodes(EpisodeListDialog dialog) {
        return (EpisodeAdapter) episodeView(dialog).getAdapter();
    }

    private static RecyclerView groupView(EpisodeListDialog dialog) {
        return dialog.requireView().findViewById(R.id.group);
    }

    private static RecyclerView episodeView(EpisodeListDialog dialog) {
        return dialog.requireView().findViewById(R.id.episode);
    }

    private static void assertEpisodeVisible(EpisodeListDialog dialog, int position) {
        View row = episodeView(dialog).getLayoutManager().findViewByPosition(position);
        assertTrue("Current episode must be laid out and highlighted", row != null && row.findViewById(R.id.text).isActivated());
    }

    private static Flag episodes(int count, int selectedEpisode, boolean reverse) {
        Flag flag = new Flag("Source");
        for (int index = 0; index < count; index++) {
            int number = reverse ? count - index : index + 1;
            Episode episode = new Episode();
            episode.setName(String.valueOf(number));
            episode.setSelected(number == selectedEpisode);
            flag.getEpisodes().add(episode);
        }
        return flag;
    }

    private static View layout(EpisodeListDialog dialog, int width, int height) {
        FrameLayout overlay = (FrameLayout) dialog.requireView();
        assertTrue(overlay.isAttachedToWindow());
        overlay.measure(makeMeasureSpec(width, EXACTLY), makeMeasureSpec(height, EXACTLY));
        overlay.layout(0, 0, width, height);
        return overlay.getChildAt(0);
    }

    private static void assertBottomPanel(View panel, int width, int height) {
        assertEquals(width, panel.getRight());
        assertEquals(0, panel.getLeft());
        assertEquals(height, panel.getBottom());
        assertTrue(panel.getHeight() >= height * 0.60f && panel.getHeight() <= height * 0.68f);
    }

    private static void tap(View surface, float x, float y) {
        MotionEvent down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, y, 0);
        MotionEvent up = MotionEvent.obtain(0, 10, MotionEvent.ACTION_UP, x, y, 0);
        surface.dispatchTouchEvent(down);
        surface.dispatchTouchEvent(up);
        down.recycle();
        up.recycle();
        ShadowLooper.idleMainLooper();
    }

    private static void withDialog(EpisodeListDialog dialog, Scenario scenario) {
        try (var host = Robolectric.buildActivity(HostActivity.class)) {
            HostActivity activity = host.get();
            activity.setTheme(R.style.Theme_App);
            host.setup();
            dialog.showNow(activity.getSupportFragmentManager(), "episodes");
            ShadowLooper.idleMainLooper();
            try {
                scenario.run(dialog, activity);
            } finally {
                if (dialog.isAdded()) dialog.dismissNow();
            }
        }
    }

    private interface Scenario {
        void run(EpisodeListDialog dialog, HostActivity activity);
    }
}
