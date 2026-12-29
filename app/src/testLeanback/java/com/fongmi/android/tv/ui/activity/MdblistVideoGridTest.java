package com.fongmi.android.tv.ui.activity;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

public class MdblistVideoGridTest {
    private static String method(String name) throws Exception {
        String source = Files.readString(Path.of("src/leanback/java/com/fongmi/android/tv/ui/activity/VideoActivity.java"));
        int start = source.indexOf("private " + (name.equals("bindTmdbVideoGrid") ? "boolean" : "void") + " " + name + "(");
        assertTrue(name, start >= 0);
        return source.substring(start, source.indexOf("\n    }", start));
    }

    @Test public void lateAndClearedMetadataRebindTheVideoGridWithoutRequestingVideos() throws Exception {
        String overlay = method("applyDetailMetadataOverlay");
        int refresh = overlay.indexOf("refreshTmdbRelatedVideos();");
        assertTrue(refresh > overlay.indexOf("mDetailMetadataOverlay = metadata;"));
        assertTrue(refresh < overlay.indexOf("if (metadata == null)"));
        String row = method("refreshTmdbRelatedVideos");
        assertTrue(row.contains("bindTmdbVideoGrid("));
        assertTrue(row.contains("applyTmdbRowFocusChain();"));
        assertFalse(row.contains("loadRelatedVideosAsync("));
        assertFalse(row.contains("loadTmdbRelatedVideosForCurrentEpisode("));
    }

    @Test public void initialBindAndEpisodeUpdatesUseTheSameNativeAndOverlayProjection() throws Exception {
        String grid = method("bindTmdbVideoGrid");
        assertTrue(grid.contains("RelatedVideoPolicy.forDisplay("));
        assertTrue(grid.contains("mTmdbUIAdapter.getRelatedVideos()"));
        assertTrue(grid.contains("mDetailMetadataOverlay"));
        assertTrue(method("bindTmdbData").contains("bindTmdbVideoGrid("));
        String episode = method("loadTmdbRelatedVideosForCurrentEpisode");
        assertTrue(episode.contains("loadRelatedVideosAsync(seasonNumber, episodeNumber);"));
        assertTrue(episode.contains("refreshTmdbRelatedVideos();"));
    }
}
