package com.fongmi.android.tv.player;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AudioEnhancementPresetsTest {

    @Test
    public void presetsExposeOfficialEqualizationBandsAndNormalization() {
        assertEquals("dynaudnorm", AudioEnhancementPresets.OFF.audioFilter(true));
        assertEquals("", AudioEnhancementPresets.OFF.audioFilter(false));
        assertTrue(AudioEnhancementPresets.LIGHT.audioFilter(false).contains("highpass=f=76:p=2:r=f64"));
        assertTrue(AudioEnhancementPresets.STANDARD.audioFilter(true).endsWith(",dynaudnorm"));
        assertTrue(AudioEnhancementPresets.CINEMA_DIALOGUE.audioFilter(false).contains("f=2900:t=q:w=%3%0.9:g=%3%3.6"));
    }

    @Test
    public void passthroughFormatsSkipFilters() {
        assertEquals("", AudioEnhancementPresets.STANDARD.audioFilterForOutput(true, "spdif-ac3"));
        assertEquals("", AudioEnhancementPresets.LIGHT.audioFilterForOutput(true, "spdif_dts"));
        assertTrue(AudioEnhancementPresets.STANDARD.audioFilterForOutput(true, "pcm-s16").endsWith("dynaudnorm"));
        assertEquals(AudioEnhancementPresets.CINEMA_DIALOGUE, AudioEnhancementPresets.fromId("cinemaDialogue"));
        assertEquals(AudioEnhancementPresets.OFF, AudioEnhancementPresets.fromId("unknown"));
    }
}
