package com.fongmi.android.tv.player;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class Anime4kPresetPolicyTest {

    @Test
    public void presetShadersAndDigestsMatchFixedAllowlist() {
        assertEquals(6, Anime4kPresetPolicy.SHA256_DIGESTS.size());
        assertEquals(Anime4kPresetPolicy.Preset.HIGH_QUALITY, Anime4kPresetPolicy.Preset.fromId("highQuality"));
        assertEquals(Anime4kPresetPolicy.Preset.OFF, Anime4kPresetPolicy.Preset.fromId("arbitrary"));
        assertTrue(Anime4kPresetPolicy.isAllowedBasename("Anime4K_Clamp_Highlights.glsl"));
        assertFalse(Anime4kPresetPolicy.isAllowedBasename("evil.glsl"));
    }

    @Test
    public void buildShaderArgumentValidatesAbsolutePathsAndEscapesSeparator() {
        List<String> paths = Arrays.asList(
                "/data/user/0/app/anime4k-v4.0.1/Anime4K_Clamp_Highlights.glsl",
                "/data/user/0/app/anime4k-v4.0.1/Anime4K_Restore_CNN_S.glsl");
        String arg = Anime4kPresetPolicy.buildShaderArgument(paths, false);
        assertEquals(paths.get(0) + ":" + paths.get(1), arg);

        assertThrows(IllegalArgumentException.class, () ->
                Anime4kPresetPolicy.buildShaderArgument(Arrays.asList("/tmp/evil.glsl"), false));
        assertThrows(IllegalArgumentException.class, () ->
                Anime4kPresetPolicy.buildShaderArgument(Arrays.asList("relative/file.glsl"), false));
    }

    @Test
    public void isShaderErrorMatchesAnime4kAndGpuFailures() {
        assertTrue(Anime4kPresetPolicy.isShaderError("Anime4K shader error: failed creating uniform buffer!"));
        assertTrue(Anime4kPresetPolicy.isShaderError("hook tried changing size of unscalable texture"));
        assertFalse(Anime4kPresetPolicy.isShaderError("normal playback ok"));
    }
}
