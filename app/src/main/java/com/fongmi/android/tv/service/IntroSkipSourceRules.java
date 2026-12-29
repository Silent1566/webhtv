package com.fongmi.android.tv.service;

import com.fongmi.android.tv.service.IntroSkipService.Segment.Kind;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Missing kind = inherit global order; an explicit empty list disables just that kind. */
public final class IntroSkipSourceRules {
    public enum Provider {
        INTRO_DB("IntroDB"), THE_INTRO_DB("TheIntroDB"), TODB("TODB");

        private final String label;
        Provider(String label) { this.label = label; }
        public String label() { return label; }

        static Provider forLabel(String name) {
            for (Provider p : ALL) if (p.label.equals(name)) return p;
            return null;
        }
    }

    private static final List<Provider> ALL = List.of(Provider.INTRO_DB, Provider.THE_INTRO_DB, Provider.TODB);
    private static final IntroSkipSourceRules DEFAULT = new IntroSkipSourceRules(ALL, Map.of());
    private final List<Provider> global;
    private final Map<Kind, List<Provider>> overrides;
    private final Map<Kind, List<Provider>> effective = new EnumMap<>(Kind.class);

    private IntroSkipSourceRules(List<Provider> order, Map<Kind, List<Provider>> overrides) {
        global = normalize(null, order);
        this.overrides = Map.copyOf(overrides);
        for (Kind kind : Kind.values()) {
            List<Provider> enabled = new ArrayList<>(configured(kind));
            enabled.retainAll(global);
            effective.put(kind, List.copyOf(enabled));
        }
    }

    public static IntroSkipSourceRules defaults() { return DEFAULT; }
    public List<Provider> global() { return global; }
    public boolean inherits(Kind kind) { return !overrides.containsKey(kind); }
    public List<Provider> order(Kind kind) { return effective.get(kind); }

    /** Keep temporarily disabled global providers in an existing override. */
    public List<Provider> configured(Kind kind) {
        return inherits(kind) ? normalize(kind, global) : overrides.get(kind);
    }

    public boolean uses(Provider provider) {
        for (List<Provider> order : effective.values()) if (order.contains(provider)) return true;
        return false;
    }

    public boolean anyEnabled() {
        for (List<Provider> order : effective.values()) if (!order.isEmpty()) return true;
        return false;
    }

    public static boolean supports(Kind kind, Provider provider) {
        if (kind == null) return true;
        return switch (kind) {
            case ADVERTISEMENT, INTERMISSION -> provider == Provider.TODB;
            case PREVIEW -> provider != Provider.INTRO_DB;
            default -> true;
        };
    }

    public IntroSkipSourceRules withGlobal(List<Provider> order) {
        return new IntroSkipSourceRules(order, overrides);
    }

    public IntroSkipSourceRules withOrder(Kind kind, List<Provider> order) {
        Map<Kind, List<Provider>> next = new EnumMap<>(Kind.class);
        next.putAll(overrides);
        if (order == null) next.remove(kind);
        else next.put(kind, normalize(kind, order));
        return new IntroSkipSourceRules(global, next);
    }

    private static List<Provider> normalize(Kind kind, List<Provider> order) {
        List<Provider> result = new ArrayList<>();
        for (Provider p : order) if (p != null && supports(kind, p) && !result.contains(p)) result.add(p);
        return List.copyOf(result);
    }

    public static IntroSkipSourceRules fromJson(String json) {
        if (json == null || json.isEmpty() || json.length() > 32 * 1024) return DEFAULT;
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (root.get("version").getAsInt() != 1) return DEFAULT;
            List<Provider> order = parseOrder(null, root.get("global"));
            Map<Kind, List<Provider>> overrides = new EnumMap<>(Kind.class);
            if (root.has("rules") && root.get("rules").isJsonObject()) {
                JsonObject rules = root.getAsJsonObject("rules");
                for (Kind kind : Kind.values()) {
                    List<Provider> value = parseOrder(kind, rules.get(kind.name()));
                    if (value != null) overrides.put(kind, value);
                }
            }
            return new IntroSkipSourceRules(order == null ? ALL : order, overrides);
        } catch (RuntimeException invalid) {
            return DEFAULT;
        }
    }

    private static List<Provider> parseOrder(Kind kind, JsonElement value) {
        if (value == null || !value.isJsonArray()) return null;
        List<Provider> found = new ArrayList<>();
        for (JsonElement entry : value.getAsJsonArray()) {
            if (!entry.isJsonPrimitive()) continue;
            for (Provider p : ALL) if (p.name().equals(entry.getAsString()) && supports(kind, p) && !found.contains(p)) found.add(p);
        }
        return found.isEmpty() && value.getAsJsonArray().size() > 0 ? null : List.copyOf(found);
    }

    private static JsonArray encode(List<Provider> order) {
        JsonArray array = new JsonArray();
        for (Provider p : order) array.add(p.name());
        return array;
    }

    public String toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        root.add("global", encode(global));
        JsonObject rules = new JsonObject();
        for (Kind kind : Kind.values()) if (!inherits(kind)) rules.add(kind.name(), encode(configured(kind)));
        root.add("rules", rules);
        return root.toString();
    }
}
