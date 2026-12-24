package com.fongmi.android.tv.setting;

import com.fongmi.android.tv.service.IntroSkipSourceRules;
import com.github.catvod.utils.Prefers;

/** The immutable rules instance is also the revision token for in-flight work. */
public final class IntroSkipSourcePreferences {
    private static final String KEY = "intro_skip_source_rules_v1";
    private static String cachedJson;
    private static IntroSkipSourceRules cachedRules;
    private static long revision;

    private IntroSkipSourcePreferences() {}

    public static synchronized IntroSkipSourceRules get() {
        String json = Prefers.getString(KEY);
        if (!json.equals(cachedJson)) {
            cachedRules = IntroSkipSourceRules.fromJson(json);
            cachedJson = json;
            revision++;
        }
        return cachedRules;
    }

    public static synchronized long revision() {
        get();
        return revision;
    }

    public static synchronized void set(IntroSkipSourceRules rules) {
        String json = rules.toJson();
        Prefers.put(KEY, json);
        if (!json.equals(cachedJson)) {
            cachedJson = json;
            cachedRules = rules;
            revision++;
        }
    }
}
