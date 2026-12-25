package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.bean.TmdbVideo;
import java.util.Objects;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.LinkedHashMap;

public record DetailMetadata(String title, String overview, String poster, String backdrop, int year,
                             String genre, String region, String actors, String directors, Rating rating, List<Rating> ratings,
                             List<String> photos, Map<RatingSource, String> ratingLinks,
                             List<TmdbVideo> videos) {
    public static final DetailMetadata EMPTY = new DetailMetadata("", "", "", "", 0, "", "", "", "", null);

    public DetailMetadata {
        title = text(title);
        overview = text(overview);
        poster = text(poster);
        backdrop = text(backdrop);
        genre = text(genre);
        region = text(region);
        actors = text(actors);
        directors = text(directors);
        year = validYear(year);
        java.util.LinkedHashMap<RatingSource, Rating> bySource = new java.util.LinkedHashMap<>();
        if (ratings != null) for (Rating value : ratings) if (value != null) bySource.putIfAbsent(value.source(), value);
        if (bySource.isEmpty() && rating != null) bySource.put(rating.source(), rating);
        ratings = List.copyOf(bySource.values());
        rating = ratings.isEmpty() ? null : ratings.get(0);
        photos = normalizePhotos(photos);
        ratingLinks = normalizeRatingLinks(ratingLinks);
        videos = videos == null ? List.of() : List.copyOf(videos);
    }

    public DetailMetadata(String title, String overview, String poster, String backdrop, int year,
                          String genre, String region, String actors, String directors, Rating rating,
                          List<Rating> ratings, List<String> photos, Map<RatingSource, String> ratingLinks) {
        this(title, overview, poster, backdrop, year, genre, region, actors, directors, rating, ratings, photos, ratingLinks, List.of());
    }

    public DetailMetadata(String title, String overview, String poster, String backdrop, int year,
                          String genre, String region, String actors, String directors, Rating rating,
                          List<Rating> ratings, List<String> photos) {
        this(title, overview, poster, backdrop, year, genre, region, actors, directors, rating, ratings, photos, Map.of());
    }

    public DetailMetadata(String title, String overview, String poster, String backdrop, int year,
                          String genre, String region, String actors, String directors, Rating rating) {
        this(title, overview, poster, backdrop, year, genre, region, actors, directors, rating,
                rating == null ? List.of() : List.of(rating), List.of());
    }

    public DetailMetadata(String title, String overview, String poster, String backdrop, int year,
                          String genre, String region, String actors, String directors, Rating rating, List<Rating> ratings) {
        this(title, overview, poster, backdrop, year, genre, region, actors, directors, rating, ratings, List.of());
    }

    DetailMetadata fill(DetailMetadata fallback) {
        if (fallback == null) return this;
        return new DetailMetadata(first(title, fallback.title), first(overview, fallback.overview),
                first(poster, fallback.poster), first(backdrop, fallback.backdrop), year == 0 ? fallback.year : year,
                first(genre, fallback.genre), first(region, fallback.region), first(actors, fallback.actors),
                first(directors, fallback.directors), null, ratings.isEmpty() ? fallback.ratings : ratings,
                photos.isEmpty() ? fallback.photos : photos, ratingLinks.isEmpty() ? fallback.ratingLinks : ratingLinks,
                videos.isEmpty() ? fallback.videos : videos);
    }

    private static String first(String value, String fallback) {
        return value.isEmpty() ? fallback : value;
    }

    public enum Source { TMDB, DOUBAN, BANGUMI }
    public enum MediaType { MOVIE, TV, UNKNOWN }
    public enum Availability { AVAILABLE, DISABLED, NOT_CONFIGURED, SITE_DISABLED }

    public record Resource(String configKey, String siteKey, String vodId) {
        public boolean valid() {
            return !text(configKey).isEmpty() && !text(siteKey).isEmpty() && !text(vodId).isEmpty();
        }
    }

    public record Identity(Source source, MediaType type, String id) {
        public Identity {
            Objects.requireNonNull(source);
            Objects.requireNonNull(type);
            id = text(id);
            if (!id.matches("[1-9][0-9]{0,17}")) throw new IllegalArgumentException("Invalid metadata ID");
        }
    }

    public record Query(String title, int year, MediaType type, String language) {
        public Query {
            title = text(title);
            year = validYear(year);
            type = type == null ? MediaType.UNKNOWN : type;
            language = text(language);
        }
    }

    public record Candidate(Identity identity, String title, int year, String poster,
                            String subtitle, String overview, Rating rating) {
        public Candidate(Identity identity, String title, int year, String poster) {
            this(identity, title, year, poster, "", "", null);
        }

        public Candidate {
            Objects.requireNonNull(identity);
            title = text(title);
            year = validYear(year);
            poster = text(poster);
            subtitle = text(subtitle);
            overview = text(overview);
        }
    }

    public enum RatingSource {
        TMDB, DOUBAN, BANGUMI, IMDB, ROTTEN_TOMATOES, ROTTEN_TOMATOES_AUDIENCE,
        METACRITIC, TRAKT, LETTERBOXD, MY_ANIME_LIST, ROGER_EBERT, MDBLIST
    }

    public record Rating(RatingSource source, double value, int scale, long votes, String url) {
        public Rating(RatingSource source, double value, int scale) { this(source, value, scale, 0, ""); }
        public Rating(Source source, double value, int scale) { this(RatingSource.valueOf(source.name()), value, scale); }
        public Rating {
            Objects.requireNonNull(source);
            if (!Double.isFinite(value) || value < 0 || scale <= 0 || scale < value)
                throw new IllegalArgumentException("Invalid rating");
            votes = Math.max(0, votes);
            url = safeRatingUrl(url);
        }
    }

    /** A single aggregate lookup; links can exist even when a platform has no score. */
    public record RatingResult(List<Rating> ratings, Map<RatingSource, String> links) {
        public static final RatingResult EMPTY = new RatingResult(List.of(), Map.of());
        public RatingResult {
            LinkedHashMap<RatingSource, Rating> unique = new LinkedHashMap<>();
            if (ratings != null) for (Rating rating : ratings)
                if (rating != null && rating.value() > 0) unique.putIfAbsent(rating.source(), rating);
            ratings = List.copyOf(unique.values());
            LinkedHashMap<RatingSource, String> allLinks = new LinkedHashMap<>(normalizeRatingLinks(links));
            for (Rating rating : ratings) if (!rating.url().isEmpty()) allLinks.putIfAbsent(rating.source(), rating.url());
            links = Map.copyOf(allLinks);
        }

        public RatingResult filtered(Set<RatingSource> enabled) {
            return new RatingResult(ratings.stream().filter(rating -> enabled.contains(rating.source())).toList(), links);
        }

        public RatingResult mergeMissing(RatingResult fallback) {
            if (fallback == null) return this;
            java.util.ArrayList<Rating> merged = new java.util.ArrayList<>(ratings);
            merged.addAll(fallback.ratings);
            LinkedHashMap<RatingSource, String> mergedLinks = new LinkedHashMap<>(links);
            fallback.links.forEach(mergedLinks::putIfAbsent);
            return new RatingResult(merged, mergedLinks);
        }
    }

    public static String safeRatingUrl(String raw) {
        String url = text(raw);
        if (url.isEmpty() || url.length() > 4096) return "";
        try {
            java.net.URI parsed = java.net.URI.create(url);
            if (!("http".equalsIgnoreCase(parsed.getScheme()) || "https".equalsIgnoreCase(parsed.getScheme()))
                    || parsed.getHost() == null || parsed.getHost().isEmpty() || parsed.getUserInfo() != null)
                return "";
            String decoded = url;
            for (int i = 0; i < 3; i++) decoded = java.net.URLDecoder.decode(decoded, java.nio.charset.StandardCharsets.UTF_8);
            if (decoded.codePoints().anyMatch(value -> Character.isISOControl(value) || value == 92)) return "";
            String path = parsed.getRawPath();
            for (int i = 0; i < 3 && path != null; i++)
                path = java.net.URLDecoder.decode(path, java.nio.charset.StandardCharsets.UTF_8);
            if (path != null) for (String segment : path.split("/"))
                if (segment.equals(".") || segment.equals("..")) return "";
            return url;
        } catch (IllegalArgumentException ignored) { return ""; }
    }

    public static Map<RatingSource, String> normalizeRatingLinks(Map<RatingSource, String> links) {
        if (links == null || links.isEmpty()) return Map.of();
        LinkedHashMap<RatingSource, String> clean = new LinkedHashMap<>();
        links.forEach((source, raw) -> {
            String url = safeRatingUrl(raw);
            if (source != null && !url.isEmpty()) clean.put(source, url);
        });
        return Map.copyOf(clean);
    }

    public static String text(String value) {
        return value == null ? "" : value.trim();
    }

    public static List<String> normalizePhotos(List<String> values) {
        if (values == null || values.isEmpty()) return List.of();
        java.util.LinkedHashSet<String> clean = new java.util.LinkedHashSet<>();
        for (String raw : values) {
            String url = text(raw);
            try {
                java.net.URI parsed = java.net.URI.create(url);
                if (!("http".equalsIgnoreCase(parsed.getScheme()) || "https".equalsIgnoreCase(parsed.getScheme()))
                        || parsed.getHost() == null || parsed.getHost().isEmpty() || parsed.getUserInfo() != null) continue;
            } catch (IllegalArgumentException e) { continue; }
            clean.add(url);
            if (clean.size() >= 24) break;
        }
        return List.copyOf(clean);
    }

    private static int validYear(int year) {
        return year >= 1800 && year <= 2200 ? year : 0;
    }
}
