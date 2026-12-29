package com.fongmi.android.tv.player;

import com.fongmi.android.tv.service.IntroSkipService.Segment.Kind;
import com.github.catvod.utils.Prefers;

/** Use stable kind names rather than declaration order: PC and Android order intro and recap differently. */
public final class IntroSkipSegmentColors {
    private static final String PREFIX = "intro_skip_color_";

    private IntroSkipSegmentColors() {}

    public static int get(Kind kind) {
        int fallback = switch (kind) {
            case RECAP -> 0xFF22B8CF;
            case INTRO -> 0xFF38D9A9;
            case OUTRO -> 0xFFA78BFA;
            case PREVIEW -> 0xFF4DABF7;
            case POST_CREDITS -> 0xFFF783AC;
            case ADVERTISEMENT -> 0xFFFF6B6B;
            case INTERMISSION -> 0xFFFFD43B;
        };
        int stored = Prefers.getInt(PREFIX + kind.name(), fallback);
        return (stored >>> 24) == 255 ? stored : fallback;
    }

    public static void put(Kind kind, int argb) {
        Prefers.put(PREFIX + kind.name(), argb | 0xFF000000);
    }

    public static void reset() {
        var editor = Prefers.getPrefers().edit();
        for (Kind kind : Kind.values()) editor.remove(PREFIX + kind.name());
        editor.apply();
    }
}
