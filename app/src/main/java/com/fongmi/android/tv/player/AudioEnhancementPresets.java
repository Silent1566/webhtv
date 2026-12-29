package com.fongmi.android.tv.player;

import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * 播放器人声增强与动态音量归一预设策略（借鉴 WebHTV-PC voice_enhancement.dart）。
 * 仅提供固定白名单裸滤镜串，禁止外部传入任意 lavfi 图；当音频直通（spdif-*）时自动跳过滤镜。
 */
public enum AudioEnhancementPresets {
    OFF("off", "关闭", ""),
    LIGHT("light", "轻度",
            "highpass=f=76:p=2:r=f64," +
            "equalizer=f=180:t=q:w=%3%0.8:g=%4%-0.8," +
            "equalizer=f=360:t=q:w=%3%1.0:g=%4%-0.9," +
            "equalizer=f=1300:t=q:w=%3%1.1:g=%3%1.2," +
            "equalizer=f=2400:t=q:w=%3%0.9:g=%3%1.8," +
            "equalizer=f=3500:t=q:w=%3%0.9:g=%3%1.4," +
            "equalizer=f=6600:t=q:w=%3%1.0:g=%4%-0.3"),
    STANDARD("standard", "标准",
            "highpass=f=82:p=2:r=f64," +
            "equalizer=f=172:t=q:w=%3%0.8:g=%4%-1.2," +
            "equalizer=f=360:t=q:w=%3%1.0:g=%4%-1.3," +
            "equalizer=f=1450:t=q:w=%3%1.1:g=%3%1.8," +
            "equalizer=f=2620:t=q:w=%3%0.9:g=%3%2.7," +
            "equalizer=f=3720:t=q:w=%3%0.9:g=%3%2.0," +
            "equalizer=f=6900:t=q:w=%3%1.0:g=%4%-0.4"),
    CINEMA_DIALOGUE("cinemaDialogue", "影院对白",
            "highpass=f=88:p=2:r=f64," +
            "equalizer=f=165:t=q:w=%3%0.8:g=%4%-1.8," +
            "equalizer=f=360:t=q:w=%3%1.0:g=%4%-1.9," +
            "equalizer=f=1600:t=q:w=%3%1.1:g=%3%2.4," +
            "equalizer=f=2900:t=q:w=%3%0.9:g=%3%3.6," +
            "equalizer=f=4000:t=q:w=%3%0.9:g=%3%2.6," +
            "equalizer=f=7200:t=q:w=%3%1.0:g=%4%-0.6");

    public static final String AUDIO_NORMALIZATION_AF = "dynaudnorm";

    private final String id;
    private final String label;
    private final String equalization;

    AudioEnhancementPresets(String id, String label, String equalization) {
        this.id = id;
        this.label = label;
        this.equalization = equalization;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public String equalization() {
        return equalization;
    }

    public static AudioEnhancementPresets fromId(@Nullable String raw) {
        if (raw == null) return OFF;
        String key = raw.trim().toLowerCase(Locale.ROOT);
        for (AudioEnhancementPresets p : values()) {
            if (p.id.toLowerCase(Locale.ROOT).equals(key)) return p;
        }
        return OFF;
    }

    public String audioFilter(boolean normalize) {
        if (!normalize) return equalization;
        if (this == OFF) return AUDIO_NORMALIZATION_AF;
        return equalization + "," + AUDIO_NORMALIZATION_AF;
    }

    /**
     * 直通格式（如 spdif-ac3 / spdif-dts）无法挂接解码后滤镜，应以空串跳过。
     */
    public String audioFilterForOutput(boolean normalize, @Nullable String audioOutFormat) {
        if (isPassthroughFormat(audioOutFormat)) return "";
        return audioFilter(normalize);
    }

    public static boolean isPassthroughFormat(@Nullable String audioOutFormat) {
        return audioOutFormat != null && audioOutFormat.trim().toLowerCase(Locale.ROOT).startsWith("spdif");
    }
}
