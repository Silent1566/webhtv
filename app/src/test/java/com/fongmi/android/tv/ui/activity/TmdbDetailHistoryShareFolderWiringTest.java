package com.fongmi.android.tv.ui.activity;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertTrue;

public class TmdbDetailHistoryShareFolderWiringTest {

    private static String readDetailActivity() throws Exception {
        Path path = Paths.get("src/main/java/com/fongmi/android/tv/ui/activity/TmdbDetailActivity.java");
        if (!Files.exists(path)) {
            path = Paths.get("app/src/main/java/com/fongmi/android/tv/ui/activity/TmdbDetailActivity.java");
        }
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    @Test
    public void detailLoadValidatesHistoryWorkAndClearsResumeOnRecovery() throws Exception {
        String src = readDetailActivity();
        assertTrue(src.contains("HistoryShareDetailPolicy.matchesWork(loadedVod, title, \"\", initialTmdbItem)"));
        assertTrue(src.contains("recoverMismatchedHistoryVod(key, title, initialTmdbItem)"));
        assertTrue(src.contains("getIntent().removeExtra(EXTRA_RESUME_FROM_HISTORY)"));
    }

    @Test
    public void inlineSearchRoutesFolderItemsToFolderOrVodActivity() throws Exception {
        String src = readDetailActivity();
        assertTrue(src.contains("if (item.isFolder()) {"));
        assertTrue(src.contains("openInlineSearchFolder(item);"));
        assertTrue(src.contains("com.fongmi.android.tv.ui.activity.FolderActivity"));
        assertTrue(src.contains("com.fongmi.android.tv.ui.activity.VodActivity"));
    }

    @Test
    public void detailLoadSortsMultiChapterFlags() throws Exception {
        String src = readDetailActivity();
        assertTrue(src.contains("ShareChapterPolicy.isMultiChapterFlags(loadedVod.getFlags(), false)"));
        assertTrue(src.contains("ShareChapterPolicy.sortDisplayChapters(loadedVod.getFlags())"));
    }
}
