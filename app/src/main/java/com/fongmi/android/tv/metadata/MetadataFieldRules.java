package com.fongmi.android.tv.metadata;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class MetadataFieldRules {
    public enum Field { TITLE, OVERVIEW, POSTER, BACKDROP, YEAR, GENRE, REGION, ACTORS, DIRECTORS, RATING, PHOTOS, VIDEOS, COMMENTS, PEOPLE }
    public enum Origin {
        TMDB, DOUBAN, BANGUMI, IMDB, SOURCE, ROTTEN_TOMATOES, ROTTEN_TOMATOES_AUDIENCE,
        METACRITIC, TRAKT, LETTERBOXD, MY_ANIME_LIST, ROGER_EBERT, MDBLIST;

        public boolean isRatingOnly() { return this == IMDB || (this != MDBLIST && MULTI_PLATFORM_RATING_SOURCES.contains(this)); }
    }
    public enum Mode { PRIORITY, AGGREGATE }
    public record Rule(Mode mode, List<Origin> order) {
        public Rule {
            mode = mode == null ? Mode.PRIORITY : mode;
            order = order == null ? List.of() : List.copyOf(order);
        }
    }

    private static final Set<Field> MDBLIST_WORK_FIELDS = Set.of(Field.TITLE, Field.OVERVIEW, Field.POSTER,
            Field.BACKDROP, Field.YEAR, Field.GENRE, Field.REGION);
    private static final Rule WORK_DEFAULT = new Rule(Mode.PRIORITY,
            List.of(Origin.TMDB, Origin.DOUBAN, Origin.BANGUMI, Origin.MDBLIST, Origin.SOURCE));
    private static final Rule TEXT_DEFAULT = new Rule(Mode.PRIORITY,
            List.of(Origin.TMDB, Origin.DOUBAN, Origin.BANGUMI, Origin.SOURCE));
    public static final List<Origin> MULTI_PLATFORM_RATING_SOURCES = List.of(Origin.ROTTEN_TOMATOES,
            Origin.ROTTEN_TOMATOES_AUDIENCE, Origin.METACRITIC, Origin.TRAKT, Origin.LETTERBOXD,
            Origin.MY_ANIME_LIST, Origin.ROGER_EBERT, Origin.MDBLIST);
    private static final Rule RATING_DEFAULT = new Rule(Mode.AGGREGATE,
            List.of(Origin.TMDB, Origin.DOUBAN, Origin.BANGUMI, Origin.IMDB, Origin.ROTTEN_TOMATOES,
                    Origin.ROTTEN_TOMATOES_AUDIENCE, Origin.METACRITIC, Origin.TRAKT, Origin.LETTERBOXD,
                    Origin.MY_ANIME_LIST, Origin.ROGER_EBERT, Origin.MDBLIST));
    private static final Rule PHOTOS_DEFAULT = new Rule(Mode.AGGREGATE,
            List.of(Origin.TMDB, Origin.DOUBAN));
    private static final Rule VIDEOS_DEFAULT = new Rule(Mode.AGGREGATE, List.of(Origin.TMDB));
    private static final Rule PEOPLE_DEFAULT = new Rule(Mode.PRIORITY, List.of(Origin.TMDB, Origin.DOUBAN, Origin.BANGUMI));
    private static final Rule COMMENTS_DEFAULT = new Rule(Mode.AGGREGATE, List.of(Origin.DOUBAN));
    private final Map<Field, Rule> rules;

    private MetadataFieldRules(Map<Field, Rule> rules) { this.rules = Map.copyOf(rules); }

    public static MetadataFieldRules defaults() { return new MetadataFieldRules(Map.of()); }
    public Rule rule(Field field) { return rules.getOrDefault(field, defaultRule(field)); }

    boolean uses(Origin origin) {
        for (Field field : Field.values()) if (rule(field).order().contains(origin)) return true;
        return false;
    }

    MetadataFieldRules without(Set<Origin> origins) {
        MetadataFieldRules result = this;
        for (Field field : Field.values()) {
            Rule rule = rule(field);
            List<Origin> order = new ArrayList<>(rule.order());
            if (order.removeAll(origins)) result = result.withRule(field, new Rule(rule.mode(), order));
        }
        return result;
    }

    public MetadataFieldRules withRule(Field field, Rule rule) {
        Objects.requireNonNull(field);
        Objects.requireNonNull(rule);
        List<Origin> order = new ArrayList<>();
        for (Origin origin : rule.order()) if (supports(field, origin) && !order.contains(origin)) order.add(origin);
        Rule clean = new Rule(supportsAggregate(field) ? rule.mode() : Mode.PRIORITY, order);
        Map<Field, Rule> changed = new EnumMap<>(Field.class);
        changed.putAll(rules);
        Rule fallback = defaultRule(field);
        if (clean.equals(fallback)) changed.remove(field); else changed.put(field, clean);
        return new MetadataFieldRules(changed);
    }

    public static MetadataFieldRules fromJson(String json) {
        MetadataFieldRules result = defaults();
        if (json == null || json.isBlank() || json.length() > 32768) return result;
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (!root.has("version") || root.get("version").getAsInt() != 1 || !root.has("rules")) return result;
            JsonObject stored = root.getAsJsonObject("rules");
            for (Field field : Field.values()) {
                try {
                    if (!stored.has(field.name())) continue;
                    JsonObject value = stored.getAsJsonObject(field.name());
                    if (!value.has("order") || !value.get("order").isJsonArray()) continue;
                    List<Origin> order = new ArrayList<>();
                    JsonArray rawOrder = value.getAsJsonArray("order");
                    for (JsonElement item : rawOrder) {
                        try { order.add(Origin.valueOf(item.getAsString())); } catch (RuntimeException ignored) {}
                    }
                    if (!rawOrder.isEmpty() && order.isEmpty()) continue;
                    Mode mode = result.rule(field).mode();
                    try { mode = Mode.valueOf(value.get("mode").getAsString()); } catch (RuntimeException ignored) {}
                    result = result.withRule(field, new Rule(mode, order));
                } catch (RuntimeException ignored) {}
            }
        } catch (RuntimeException ignored) {}
        return result;
    }

    public String toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        JsonObject stored = new JsonObject();
        for (Field field : Field.values()) {
            Rule rule = rule(field);
            JsonObject item = new JsonObject();
            item.addProperty("mode", rule.mode().name());
            JsonArray order = new JsonArray();
            for (Origin origin : rule.order()) order.add(origin.name());
            item.add("order", order);
            stored.add(field.name(), item);
        }
        root.add("rules", stored);
        return root.toString();
    }

    public static boolean supports(Field field, Origin origin) {
        if (field == null || origin == null) return false;
        if (field == Field.VIDEOS) return origin == Origin.TMDB || origin == Origin.MDBLIST;
        if (origin == Origin.MDBLIST) return field == Field.RATING || MDBLIST_WORK_FIELDS.contains(field);
        if (origin.isRatingOnly()) return field == Field.RATING;
        if (field == Field.PEOPLE) return origin != Origin.SOURCE;
        if (field == Field.COMMENTS) return origin == Origin.DOUBAN;
        if (field == Field.RATING) return origin != Origin.SOURCE;
        if (field == Field.PHOTOS) return origin == Origin.TMDB || origin == Origin.DOUBAN;
        return true;
    }

    public static boolean supportsAggregate(Field field) {
        return field == Field.RATING || field == Field.PHOTOS || field == Field.VIDEOS || field == Field.COMMENTS;
    }

    private static Rule defaultRule(Field field) {
        if (MDBLIST_WORK_FIELDS.contains(field)) return WORK_DEFAULT;
        if (field == Field.PEOPLE) return PEOPLE_DEFAULT;
        if (field == Field.COMMENTS) return COMMENTS_DEFAULT;
        if (field == Field.RATING) return RATING_DEFAULT;
        if (field == Field.PHOTOS) return PHOTOS_DEFAULT;
        if (field == Field.VIDEOS) return VIDEOS_DEFAULT;
        return TEXT_DEFAULT;
    }
    @Override public boolean equals(Object other) { return other instanceof MetadataFieldRules policy && rules.equals(policy.rules); }
    @Override public int hashCode() { return rules.hashCode(); }
}
