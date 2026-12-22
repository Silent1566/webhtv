package com.fongmi.android.tv.ui.activity;

import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class KeepResumeSourceTest {
    private static String source(String flavor, String type) throws Exception {
        Path root = Files.isDirectory(Path.of("app/src")) ? Path.of("app/src") : Path.of("src");
        return Files.readString(root.resolve(flavor + "/java/com/fongmi/android/tv/ui/activity/" + type + ".java"));
    }

    @Test public void favoriteAndAggregateSearchAreSeparateRoutesInBothFlavors() throws Exception {
        for (String flavor : new String[]{"mobile", "leanback"}) {
            String keep = source(flavor, "KeepActivity");
            assertEquals(2, keep.split("VideoActivity\\.keep\\(", -1).length - 1);
            assertFalse(keep.contains("VideoActivity.collect("));
            String player = source(flavor, "VideoActivity");
            assertTrue(player.contains("getIntent().removeExtra(EXTRA_KEEP_KEY)"));
            assertTrue(player.contains("currentSourceSeasonNumber(item), getKeepKey()"));
            assertFalse(player.contains("FollowingPlaybackBridge.persist("));
            assertTrue(player.contains("keep.saveWithProgress(mHistory);"));
        }
    }

    @Test public void tmdbDetailForwardsTheRouteWithoutEncodingAnUnsavedHistory() throws Exception {
        String detail = source("main", "TmdbDetailActivity");
        assertTrue(detail.contains("sourceTitleSeasonNumber(), getKeepKey()"));
        assertTrue(detail.contains("VideoActivity.startDirectResolved(this, loadedVod, getKeepKey())"));
        assertTrue(detail.contains("isResumeFromHistory() ? getIntentResumeHistory() : null, getKeepKey()"));
        assertTrue(detail.contains("keep.saveWithProgress(history);"));
    }
}
