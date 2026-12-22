package com.fongmi.android.tv.player;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.Assert.assertTrue;

public class PcBorrowB4WiringTest {

    private static String readSource(String rel) throws Exception {
        Path path = Paths.get(rel);
        if (!Files.exists(path)) path = Paths.get("app/" + rel);
        return new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
    }

    @Test
    public void mpvEngineWiresAudioEnhancementAndAnime4kPolicies() throws Exception {
        String mpv = readSource("src/main/java/com/fongmi/android/tv/player/engine/MpvPlayerEngine.java");
        assertTrue(mpv.contains("audioFilterForOutput(normalize, outFormat)"));
        assertTrue(mpv.contains("MPVLib.setPropertyString(\"af\", af)"));
        assertTrue(mpv.contains("Anime4kPresetPolicy.buildShaderArgument(shaderPaths, false)"));
        assertTrue(mpv.contains("MPVLib.setPropertyString(\"glsl-shaders\", arg)"));
    }

    @Test
    public void detailActivityWiresRelatedVideoDedupAndMediaSpecBadges() throws Exception {
        String detail = readSource("src/main/java/com/fongmi/android/tv/ui/activity/TmdbDetailActivity.java");
        assertTrue(detail.contains("RelatedVideoPolicy.normalizeIdentity("));
        assertTrue(detail.contains("MediaSpecBadgePolicy.parseSourceMediaSpecs(sources)"));
        assertTrue(detail.contains("MediaSpecBadgePolicy.mediaSpecFilename("));
    }
}
