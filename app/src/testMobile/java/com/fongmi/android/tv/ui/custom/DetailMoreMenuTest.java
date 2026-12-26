package com.fongmi.android.tv.ui.custom;

import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.view.View;
import android.view.ViewGroup;
import android.widget.PopupWindow;
import android.widget.TextView;

import com.fongmi.android.tv.R;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = Application.class, qualifiers = "zh-rCN")
public class DetailMoreMenuTest {

    @Test
    public void allThreeMoreButtonsUseOneMenu() throws Exception {
        String detail = Files.readString(Path.of("src/main/java/com/fongmi/android/tv/ui/activity/TmdbDetailActivity.java"));
        String playback = Files.readString(Path.of("src/mobile/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"));
        assertTrue(detail.contains("binding.detailMore.setOnClickListener(this::showDetailMore)"));
        assertTrue(detail.contains("binding.fusionMore.setOnClickListener(this::showDetailMore)"));
        assertTrue(playback.contains("findViewById(R.id.tmdbMore).setOnClickListener(this::showPlaybackMore)"));
        assertTrue("detail shares the themed popup", detail.contains("DetailMoreMenu.show(anchor"));
        assertTrue("playback shares the themed popup", playback.contains("DetailMoreMenu.show(anchor"));
    }

    @Test
    public void themeSeparatorDoesNotStretchTheMenuToScreenWidth() {
        Context context = RuntimeEnvironment.getApplication();
        PopupWindow menu = DetailMoreMenu.create(context, false, DetailMoreMenu.match(true, () -> {}),
                DetailMoreMenu.season(() -> {}), DetailMoreMenu.theme(false, () -> {}));
        View content = menu.getContentView();
        assertFalse("the scroll container must not highlight the entire popup", content.isFocusable());
        int widthLimit = Math.round(320 * context.getResources().getDisplayMetrics().density);
        content.measure(View.MeasureSpec.makeMeasureSpec(widthLimit, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        assertTrue("compact menu should wrap its labels", content.getMeasuredWidth() < widthLimit);
        ViewGroup rows = (ViewGroup) ((ViewGroup) content).getChildAt(0);
        TextView theme = (TextView) rows.getChildAt(rows.getChildCount() - 1);
        assertEquals(context.getString(R.string.metadata_switch_light), theme.getText().toString());
        assertNotNull(theme.getCompoundDrawablesRelative()[0]);
        assertTrue(theme.isFocusable());
        assertTrue(theme.getMeasuredHeight() >= 48 * context.getResources().getDisplayMetrics().density);
    }

    @Test
    public void unavailableActionsStayDisabledOrHiddenAndOnlyTheChosenActionRuns() {
        Context context = RuntimeEnvironment.getApplication();
        assertNull(DetailMoreMenu.create(context, true, null, null, null));
        AtomicInteger calls = new AtomicInteger();
        PopupWindow menu = DetailMoreMenu.create(context, true,
                DetailMoreMenu.match(false, () -> fail("disabled match")), null,
                DetailMoreMenu.theme(true, calls::incrementAndGet));
        ViewGroup rows = (ViewGroup) ((ViewGroup) menu.getContentView()).getChildAt(0);
        assertTrue(menu.isFocusable());
        assertTrue(menu.isOutsideTouchable());
        assertFalse(rows.getChildAt(0).isEnabled());
        assertFalse(rows.getChildAt(0).performClick());
        TextView theme = (TextView) rows.getChildAt(rows.getChildCount() - 1);
        assertEquals(context.getString(R.string.metadata_switch_dark), theme.getText().toString());
        assertTrue(theme.performClick());
        assertEquals(1, calls.get());
    }

    @Test
    @Config(qualifiers = "en-rUS")
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    public void longLabelsWrapInsteadOfClippingAtLargeTextSizes() {
        Context context = RuntimeEnvironment.getApplication();
        Configuration config = new Configuration(context.getResources().getConfiguration());
        config.fontScale = 2f;
        Context large = context.createConfigurationContext(config);
        PopupWindow popup = DetailMoreMenu.create(large, true, DetailMoreMenu.season(() -> {}));
        ViewGroup content = (ViewGroup) popup.getContentView();
        int width = Math.round(220 * large.getResources().getDisplayMetrics().density);
        content.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        content.layout(0, 0, content.getMeasuredWidth(), content.getMeasuredHeight());
        TextView season = (TextView) ((ViewGroup) content.getChildAt(0)).getChildAt(0);
        assertTrue(season.getLineCount() > 1);
        assertEquals(0, season.getLayout().getEllipsisCount(season.getLineCount() - 1));
        assertTrue(content.getWidth() <= width);
    }
}
