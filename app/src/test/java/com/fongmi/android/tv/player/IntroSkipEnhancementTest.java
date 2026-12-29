package com.fongmi.android.tv.player;

import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.*;

public class IntroSkipEnhancementTest {
    @Test public void displayOnlyLookupDoesNotEnableAutomaticSkippingInAnyPlayer() throws Exception {
        Path root = Files.isDirectory(Path.of("src")) ? Path.of("src") : Path.of("app/src");
        for (String flavor : new String[]{"main", "mobile", "leanback"}) {
            String page = flavor.equals("main") ? "TmdbDetailActivity" : "VideoActivity";
            Path path = root.resolve(flavor + "/java/com/fongmi/android/tv/ui/activity/" + page + ".java");
            String source = Files.readString(path);
            int request = source.indexOf("private void requestIntroSkipPlan()");
            int callback = source.indexOf("private void onIntroSkipPlanLoaded()", request);
            assertTrue(flavor, source.substring(request, callback).contains("Setting.shouldLoadIntroSkipPlan()"));
            int apply = source.indexOf("private boolean applyAutoIntroSkip()");
            assertTrue(flavor, source.substring(apply, source.indexOf("\n    }", apply)).contains("!Setting.isIntroSkipEnabled()"));
            assertTrue(flavor, source.contains(".setIntroSkipTimeline("));
            assertTrue(flavor, source.contains(".setUndoListener("));
        }
    }
}
