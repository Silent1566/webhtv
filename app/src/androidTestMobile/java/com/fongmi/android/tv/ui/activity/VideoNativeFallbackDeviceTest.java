package com.fongmi.android.tv.ui.activity;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.setting.TmdbSitePolicy;
import com.fongmi.android.tv.utils.VodDetailCache;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(AndroidJUnit4.class)
public class VideoNativeFallbackDeviceTest {

    @Test
    public void excludedSiteWithoutEmbeddedDetailUsesNativeWallpaperAndLightControls() throws Exception {
        String config = Setting.getTmdbConfig();
        int mode = Setting.getDetailOpenMode();
        int style = Setting.getTmdbDetailStyle();
        try {
            Setting.putDetailOpenMode(Setting.DETAIL_OPEN_PLAYER);
            Setting.putTmdbDetailStyle(Setting.DETAIL_STYLE_PROFILE);
            Setting.putTmdbConfig("{\"apiKey\":\"fixture\",\"disabledSites\":[\"excluded-site\"]}");
            assertFalse(TmdbSitePolicy.isEnabled("excluded-site", "685"));

            Vod vod = new Vod();
            vod.setId("685");
            vod.setName("测试剧集");
            vod.setContent("来自站源的简介");
            vod.setPlayFrom("测试线路");
            vod.setPlayUrl("01$file:///test-01.mp4#02$file:///test-02.mp4");
            Intent intent = new Intent(InstrumentationRegistry.getInstrumentation().getTargetContext(), VideoActivity.class)
                    .putExtra("key", "excluded-site").putExtra("id", vod.getId())
                    .putExtra("tmdb_vod_cache_key", VodDetailCache.put(vod.setFlags()));
            try (ActivityScenario<VideoActivity> scenario = ActivityScenario.launch(intent)) {
                CountDownLatch rendered = new CountDownLatch(1);
                scenario.onActivity(activity -> {
                    TextView content = activity.findViewById(R.id.content);
                    content.getViewTreeObserver().addOnPreDrawListener(() -> {
                        if (content.isShown() && vod.getContent().contentEquals(content.getText())) rendered.countDown();
                        return true;
                    });
                    content.invalidate();
                });
                assertTrue("Native source details not displayed", rendered.await(10, TimeUnit.SECONDS));
                scenario.onActivity(activity -> {
                    View scroll = activity.findViewById(R.id.scroll);
                    assertTrue("TMDB surface must not cover the wallpaper", scroll.getBackground() == null
                            || scroll.getBackground() instanceof ColorDrawable color && Color.alpha(color.getColor()) == 0);
                    assertTrue(activity.findViewById(R.id.videoContextScrim).isShown());
                    assertEquals(Color.WHITE, activity.<TextView>findViewById(R.id.name).getCurrentTextColor());
                    assertEquals(Color.WHITE, activity.<TextView>findViewById(R.id.flagText).getCurrentTextColor());
                });
            }
        } finally {
            Setting.putTmdbConfig(config);
            Setting.putDetailOpenMode(mode);
            Setting.putTmdbDetailStyle(style);
        }
    }
}
