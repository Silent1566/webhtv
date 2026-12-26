package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.bean.TmdbVideo;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingResult;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import okhttp3.HttpUrl;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** One display-only snapshot. Provider IDs are used for rating links, never for matching. */
public final class MdblistMetadataParser {
    private MdblistMetadataParser() {}

    public static DetailMetadata parse(JsonObject json, MediaType type) {
        if (json == null || json.isEmpty()) return DetailMetadata.EMPTY;
        RatingResult ratings = MetadataRatingParser.parseMdblist(json, type);
        String poster = DetailMetadata.safeRatingUrl(text(json.get("poster")));
        if (poster.isEmpty()) poster = DetailMetadata.safeRatingUrl(text(json.get("poster_en")));
        return new DetailMetadata(localized(json, "title"), localized(json, "description"), poster,
                DetailMetadata.safeRatingUrl(text(json.get("backdrop"))), year(json),
                names(json, "genres", "genre", false), names(json, "countries", "country", true),
                "", "", null, ratings.ratings(), List.of(), ratings.links(), trailer(json.get("trailer")));
    }

    private static String localized(JsonObject json, String key) {
        String value = text(json.get(key));
        return value.isEmpty() ? text(json.get(key + "_en")) : value;
    }

    private static String text(JsonElement value) {
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) return "";
        return clean(value.getAsString());
    }

    private static String clean(String raw) {
        String value = raw.trim();
        return "N/A".equalsIgnoreCase(value) || "null".equalsIgnoreCase(value) ? "" : value;
    }

    private static int year(JsonObject json) {
        String released = text(json.get("released"));
        if (released.matches("[0-9]{4}(?:-[0-9]{2}-[0-9]{2})?")) return Integer.parseInt(released.substring(0, 4));
        JsonElement year = json.get("year");
        String value = year != null && year.isJsonPrimitive() ? year.getAsString().trim() : "";
        return value.matches("[0-9]{4}") ? Integer.parseInt(value) : 0;
    }

    private static String names(JsonObject json, String plural, String singular, boolean countries) {
        JsonElement value = json.get(plural);
        if (value == null || value.isJsonNull()) value = json.get(singular);
        Set<String> names = new LinkedHashSet<>();
        if (value != null && value.isJsonArray()) {
            for (JsonElement item : value.getAsJsonArray()) {
                String name = text(item.isJsonObject() ? item.getAsJsonObject().get("name") : item);
                addName(names, name, countries);
            }
        } else {
            for (String part : text(value).split("[,|/]")) addName(names, clean(part), countries);
        }
        return String.join(" / ", names);
    }

    private static void addName(Set<String> names, String name, boolean countries) {
        if (!name.isEmpty()) names.add(countries && name.length() == 2 ? name.toUpperCase(Locale.ROOT) : name);
    }

    private static List<TmdbVideo> trailer(JsonElement value) {
        HttpUrl url = HttpUrl.parse(DetailMetadata.safeRatingUrl(text(value)));
        if (url == null) return List.of();
        String key = switch (url.host()) {
            case "youtube.com", "www.youtube.com", "m.youtube.com" ->
                    "/watch".equals(url.encodedPath()) ? url.queryParameter("v") : null;
            case "youtu.be" -> url.pathSize() == 1 ? url.pathSegments().get(0) : null;
            default -> null;
        };
        if (key == null || !key.equals(key.trim())) return List.of();
        JsonObject video = new JsonObject();
        video.addProperty("site", "YouTube");
        video.addProperty("id", key);
        video.addProperty("key", key);
        video.addProperty("name", "预告片");
        video.addProperty("type", "Trailer");
        TmdbVideo result = TmdbVideo.from(video, TmdbVideo.Scope.TITLE, 0, 0);
        return result == null ? List.of() : List.of(result);
    }
}
