package com.fongmi.android.tv.ui.helper;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class MediaSpecBadgePolicyTest {

    @Test
    public void parseSourceMediaSpecsSelectsMostSpecificLabelPerGroup() {
        List<MediaSpecBadgePolicy.Badge> badges = MediaSpecBadgePolicy.parseSourceMediaSpecs(Arrays.asList(
                "线路1 4K HDR10+ HEVC DTS-HD 7.1 Atmos"));
        assertTrue(badges.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.RESOLUTION, "4K")));
        assertTrue(badges.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.DYNAMIC_RANGE, "HDR10+")));
        assertTrue(badges.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.VIDEO_CODEC, "HEVC")));
        assertTrue(badges.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.AUDIO_CODEC, "DTS-HD")));
        assertTrue(badges.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.CHANNELS, "7.1")));
        assertTrue(badges.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.AUDIO_FEATURE, "Atmos")));
    }

    @Test
    public void mediaSpecFilenameIgnoresHostAndQuery() {
        assertEquals("movie.2160p.HDR.mkv", MediaSpecBadgePolicy.mediaSpecFilename("https://4k.example.com/hdr1080p/movie.2160p.HDR.mkv?a=8k"));
        assertEquals("", MediaSpecBadgePolicy.mediaSpecFilename("https://example.com/"));
        assertEquals("", MediaSpecBadgePolicy.mediaSpecFilename("ftp://example.com/4k.mkv"));
    }

    @Test
    public void measuredOverrideSuppressesConflictingSourceDimensionOnly() {
        List<MediaSpecBadgePolicy.Badge> source = Arrays.asList(
                new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.RESOLUTION, "4K"),
                new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.DYNAMIC_RANGE, "HDR10+"));
        List<MediaSpecBadgePolicy.Badge> measured = MediaSpecBadgePolicy.measuredMediaSpecs(
                1920, 1080, "h264", "eac3", "5.1");
        List<MediaSpecBadgePolicy.Badge> merged = MediaSpecBadgePolicy.applyMeasuredOverride(source, measured);
        assertTrue(merged.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.RESOLUTION, "1920×1080")));
        assertTrue(merged.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.DYNAMIC_RANGE, "HDR10+")));
        assertTrue(merged.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.VIDEO_CODEC, "H.264")));
        assertEquals(false, merged.contains(new MediaSpecBadgePolicy.Badge(MediaSpecBadgePolicy.Kind.RESOLUTION, "4K")));
    }
}
