package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.Rating;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingResult;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.net.URI;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure parser for MDBList and OMDb multi-platform ratings and safe direct links. */
public final class MetadataRatingParser {
    private static final Pattern STRICT_DECIMAL = Pattern.compile("^[+-]?(?:[0-9]+(?:\\.[0-9]+)?|\\.[0-9]+)$");
    private static final Pattern COMMA_DIGITS = Pattern.compile("^[0-9]+(?:,[0-9]+)*$");
    private static final Pattern IMDB_ID = Pattern.compile("^tt[0-9]{7,10}$");
    private static final Pattern POSITIVE_INT = Pattern.compile("^[1-9][0-9]{0,17}$");
    private static final Pattern SAFE_SEGMENT = Pattern.compile("^[A-Za-z0-9._-]+$");
    private static final Pattern SAFE_REL_PATH = Pattern.compile("^/[A-Za-z0-9._/-]+$");
    private static final Pattern OMDB_PERCENT = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)%$");
    private static final Pattern OMDB_FRACTION_10 = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)/10$");
    private static final Pattern OMDB_FRACTION_100 = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)/100$");
    private static final BigDecimal MAX_LONG_DECIMAL = BigDecimal.valueOf(Long.MAX_VALUE);
    private static final BigInteger MAX_LONG_INT = BigInteger.valueOf(Long.MAX_VALUE);

    private static final Set<String> HOSTS_TMDB = Set.of("themoviedb.org", "www.themoviedb.org");
    private static final Set<String> HOSTS_DOUBAN = Set.of("douban.com", "www.douban.com", "movie.douban.com");
    private static final Set<String> HOSTS_BANGUMI = Set.of("bgm.tv", "bangumi.tv", "chii.in");
    private static final Set<String> HOSTS_IMDB = Set.of("imdb.com", "www.imdb.com", "m.imdb.com");
    private static final Set<String> HOSTS_ROTTEN = Set.of("rottentomatoes.com", "www.rottentomatoes.com");
    private static final Set<String> HOSTS_METACRITIC = Set.of("metacritic.com", "www.metacritic.com");
    private static final Set<String> HOSTS_TRAKT = Set.of("trakt.tv", "www.trakt.tv");
    private static final Set<String> HOSTS_LETTERBOXD = Set.of("letterboxd.com", "www.letterboxd.com", "boxd.it");
    private static final Set<String> HOSTS_MAL = Set.of("myanimelist.net", "www.myanimelist.net");
    private static final Set<String> HOSTS_ROGER_EBERT = Set.of("rogerebert.com", "www.rogerebert.com");
    private static final Set<String> HOSTS_MDBLIST = Set.of("mdblist.com", "www.mdblist.com");

    private record ParsedScore(double value, int scale, long votes) {}

    private MetadataRatingParser() {}

    public static RatingResult parseMdblist(JsonObject json, MediaType mediaType) {
        if (json == null || json.isEmpty()) return RatingResult.EMPTY;
        MediaType effectiveType = resolveMediaType(mediaType, json);
        Map<RatingSource, ParsedScore> scores = new LinkedHashMap<>();
        Map<RatingSource, String> links = new EnumMap<>(RatingSource.class);

        JsonElement rawRatings = json.get("ratings");
        if (rawRatings != null && rawRatings.isJsonArray()) {
            JsonArray array = rawRatings.getAsJsonArray();
            for (JsonElement element : array) {
                if (element == null || !element.isJsonObject()) continue;
                JsonObject entry = element.getAsJsonObject();
                RatingSource source = mapMdblistSource(cleanText(entry.get("source")));
                if (source == null) continue;

                String itemLink = resolvePlatformUrl(source, cleanText(entry.get("url")), effectiveType);
                if (!itemLink.isEmpty()) {
                    links.putIfAbsent(source, itemLink);
                    if (source == RatingSource.ROTTEN_TOMATOES_AUDIENCE) {
                        links.putIfAbsent(RatingSource.ROTTEN_TOMATOES, itemLink);
                    }
                }

                double value = parseFiniteDouble(entry.get("value"));
                double score = parseFiniteDouble(entry.get("score"));
                long votes = parseVotes(entry.get("votes"));
                ParsedScore parsed = normalizeMdblistScore(source, value, score, votes);
                if (parsed != null) scores.putIfAbsent(source, parsed);
            }
        }

        if (!scores.containsKey(RatingSource.MDBLIST)) {
            double topMdblist = normalizeMdblistTopValue(
                    parseFiniteDouble(json.get("score")),
                    parseFiniteDouble(json.get("score_average")));
            if (isValidRange(topMdblist, 10)) {
                scores.put(RatingSource.MDBLIST, new ParsedScore(topMdblist, 10, 0L));
            }
        }

        JsonElement rawUrls = json.get("urls");
        if (rawUrls != null && rawUrls.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : rawUrls.getAsJsonObject().entrySet()) {
                RatingSource source = mapMdblistSource(entry.getKey());
                if (source == null) continue;
                String url = resolvePlatformUrl(source, cleanText(entry.getValue()), effectiveType);
                if (!url.isEmpty()) links.putIfAbsent(source, url);
            }
        }

        JsonObject ids = json.get("ids") != null && json.get("ids").isJsonObject()
                ? json.getAsJsonObject("ids") : null;
        fillLinksFromIds(json, ids, effectiveType, links);

        if (scores.containsKey(RatingSource.ROTTEN_TOMATOES_AUDIENCE)
                && links.containsKey(RatingSource.ROTTEN_TOMATOES)) {
            links.putIfAbsent(RatingSource.ROTTEN_TOMATOES_AUDIENCE, links.get(RatingSource.ROTTEN_TOMATOES));
        }

        List<Rating> ratings = new ArrayList<>(scores.size());
        for (Map.Entry<RatingSource, ParsedScore> entry : scores.entrySet()) {
            RatingSource source = entry.getKey();
            ParsedScore ps = entry.getValue();
            String url = links.getOrDefault(source, "");
            ratings.add(new Rating(source, ps.value(), ps.scale(), ps.votes(), url));
        }
        return ratings.isEmpty() && links.isEmpty() ? RatingResult.EMPTY : new RatingResult(ratings, links);
    }

    public static RatingResult parseOmdb(JsonObject json) {
        if (json == null || json.isEmpty()) return RatingResult.EMPTY;
        JsonElement responseElem = json.get("Response");
        if (responseElem != null && responseElem.isJsonPrimitive()) {
            JsonPrimitive p = responseElem.getAsJsonPrimitive();
            if (p.isBoolean() && !p.getAsBoolean()) return RatingResult.EMPTY;
            if (p.isString() && "false".equalsIgnoreCase(p.getAsString().trim())) return RatingResult.EMPTY;
        }

        Map<RatingSource, String> links = new EnumMap<>(RatingSource.class);
        String imdbId = cleanText(json.get("imdbID"));
        String imdbUrl = "";
        if (IMDB_ID.matcher(imdbId).matches()) {
            imdbUrl = DetailMetadata.safeRatingUrl("https://www.imdb.com/title/" + imdbId);
            if (!imdbUrl.isEmpty()) links.put(RatingSource.IMDB, imdbUrl);
        }

        double imdbValue = parseFiniteDouble(json.get("imdbRating"));
        if (!isValidRange(imdbValue, 10)) imdbValue = Double.NaN;
        long imdbVotes = parseVotes(json.get("imdbVotes"));

        double rtValue = Double.NaN;
        double mcValue = Double.NaN;

        JsonElement rawRatings = json.get("Ratings");
        if (rawRatings != null && rawRatings.isJsonArray()) {
            for (JsonElement element : rawRatings.getAsJsonArray()) {
                if (element == null || !element.isJsonObject()) continue;
                JsonObject item = element.getAsJsonObject();
                String source = cleanText(item.get("Source")).toLowerCase(Locale.ROOT);
                String valText = cleanText(item.get("Value"));
                if (source.isEmpty() || valText.isEmpty() || "n/a".equalsIgnoreCase(valText)) continue;
                if (("internet movie database".equals(source) || "imdb".equals(source)) && Double.isNaN(imdbValue)) {
                    double parsed = parsePatternDouble(OMDB_FRACTION_10, valText);
                    if (isValidRange(parsed, 10)) imdbValue = parsed;
                } else if ("rotten tomatoes".equals(source) && Double.isNaN(rtValue)) {
                    double parsed = parsePatternDouble(OMDB_PERCENT, valText);
                    if (isValidRange(parsed, 100)) rtValue = parsed;
                } else if ("metacritic".equals(source) && Double.isNaN(mcValue)) {
                    double parsed = parsePatternDouble(OMDB_FRACTION_100, valText);
                    if (isValidRange(parsed, 100)) mcValue = parsed;
                }
            }
        }

        if (Double.isNaN(mcValue)) {
            double metascore = parseFiniteDouble(json.get("Metascore"));
            if (isValidRange(metascore, 100)) mcValue = metascore;
        }

        List<Rating> ratings = new ArrayList<>(3);
        if (isValidRange(imdbValue, 10)) {
            ratings.add(new Rating(RatingSource.IMDB, imdbValue, 10, imdbVotes, imdbUrl));
        }
        if (isValidRange(rtValue, 100)) {
            ratings.add(new Rating(RatingSource.ROTTEN_TOMATOES, rtValue, 100, 0L, ""));
        }
        if (isValidRange(mcValue, 100)) {
            ratings.add(new Rating(RatingSource.METACRITIC, mcValue, 100, 0L, ""));
        }
        return ratings.isEmpty() && links.isEmpty() ? RatingResult.EMPTY : new RatingResult(ratings, links);
    }

    private static MediaType resolveMediaType(MediaType mediaType, JsonObject json) {
        if (mediaType == MediaType.MOVIE || mediaType == MediaType.TV) return mediaType;
        String rawType = cleanText(json.get("type")).toLowerCase(Locale.ROOT);
        if ("show".equals(rawType) || "tv".equals(rawType)) return MediaType.TV;
        if ("movie".equals(rawType)) return MediaType.MOVIE;
        return MediaType.UNKNOWN;
    }

    private static RatingSource mapMdblistSource(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "tmdb" -> RatingSource.TMDB;
            case "douban" -> RatingSource.DOUBAN;
            case "bangumi", "bgm" -> RatingSource.BANGUMI;
            case "imdb" -> RatingSource.IMDB;
            case "tomatoes", "rottentomatoes", "rotten_tomatoes" -> RatingSource.ROTTEN_TOMATOES;
            case "popcorn", "rotten_tomatoes_audience", "tomatoesaudience", "audience", "rtaudience" ->
                    RatingSource.ROTTEN_TOMATOES_AUDIENCE;
            case "metacritic" -> RatingSource.METACRITIC;
            case "trakt" -> RatingSource.TRAKT;
            case "letterboxd" -> RatingSource.LETTERBOXD;
            case "myanimelist", "mal" -> RatingSource.MY_ANIME_LIST;
            case "rogerebert", "roger_ebert" -> RatingSource.ROGER_EBERT;
            case "mdblist" -> RatingSource.MDBLIST;
            default -> null;
        };
    }

    private static ParsedScore normalizeMdblistScore(RatingSource source, double value, double score, long votes) {
        return switch (source) {
            case TMDB, DOUBAN, BANGUMI, IMDB, MY_ANIME_LIST -> {
                double out = isValidRange(value, 10) ? value : (isValidRange(score, 100) ? score / 10.0 : Double.NaN);
                yield isValidRange(out, 10) ? new ParsedScore(out, 10, votes) : null;
            }
            case ROTTEN_TOMATOES, ROTTEN_TOMATOES_AUDIENCE, METACRITIC, TRAKT -> {
                double out = isValidRange(value, 100) ? value : (isValidRange(score, 100) ? score : Double.NaN);
                yield isValidRange(out, 100) ? new ParsedScore(out, 100, votes) : null;
            }
            case LETTERBOXD -> {
                double out;
                if (isValidRange(value, 5)) out = value;
                else if (Double.isFinite(value) && value > 5 && value <= 10) out = value / 2.0;
                else if (isValidRange(score, 100)) out = score / 20.0;
                else out = Double.NaN;
                yield isValidRange(out, 5) ? new ParsedScore(out, 5, votes) : null;
            }
            case ROGER_EBERT -> {
                double out = isValidRange(value, 4) ? value : (isValidRange(score, 100) ? score / 25.0 : Double.NaN);
                yield isValidRange(out, 4) ? new ParsedScore(out, 4, votes) : null;
            }
            case MDBLIST -> {
                double out = normalizeMdblistTopValue(value, score);
                yield isValidRange(out, 10) ? new ParsedScore(out, 10, votes) : null;
            }
        };
    }

    private static double normalizeMdblistTopValue(double primary, double fallback) {
        double raw = isValidRange(primary, 100) ? primary : (isValidRange(fallback, 100) ? fallback : Double.NaN);
        if (!isValidRange(raw, 100)) return Double.NaN;
        return raw <= 10 ? raw : raw / 10.0;
    }

    private static void fillLinksFromIds(JsonObject json, JsonObject ids, MediaType mediaType, Map<RatingSource, String> links) {
        String imdbId = firstValidImdbId(ids != null ? cleanId(ids.get("imdb")) : "", cleanId(json.get("imdb_id")));
        if (!imdbId.isEmpty()) {
            String imdbUrl = DetailMetadata.safeRatingUrl("https://www.imdb.com/title/" + imdbId);
            if (!imdbUrl.isEmpty()) links.putIfAbsent(RatingSource.IMDB, imdbUrl);
            if (mediaType != MediaType.UNKNOWN) {
                String mdbUrl = DetailMetadata.safeRatingUrl(
                        "https://mdblist.com/" + (mediaType == MediaType.TV ? "show/" : "movie/") + imdbId);
                if (!mdbUrl.isEmpty()) links.putIfAbsent(RatingSource.MDBLIST, mdbUrl);
            }
        }
        if (ids == null) return;

        String tmdbId = cleanId(ids.get("tmdb"));
        if (mediaType != MediaType.UNKNOWN && POSITIVE_INT.matcher(tmdbId).matches()) {
            String tmdbUrl = DetailMetadata.safeRatingUrl(
                    "https://www.themoviedb.org/" + (mediaType == MediaType.TV ? "tv/" : "movie/") + tmdbId);
            if (!tmdbUrl.isEmpty()) links.putIfAbsent(RatingSource.TMDB, tmdbUrl);
        }

        String traktId = cleanId(ids.get("trakt"));
        if (mediaType != MediaType.UNKNOWN && POSITIVE_INT.matcher(traktId).matches()) {
            String traktUrl = DetailMetadata.safeRatingUrl(
                    "https://trakt.tv/" + (mediaType == MediaType.TV ? "shows/" : "movies/") + traktId);
            if (!traktUrl.isEmpty()) links.putIfAbsent(RatingSource.TRAKT, traktUrl);
        }

        String malId = cleanId(ids.get("mal"));
        if (POSITIVE_INT.matcher(malId).matches()) {
            String malUrl = DetailMetadata.safeRatingUrl("https://myanimelist.net/anime/" + malId);
            if (!malUrl.isEmpty()) links.putIfAbsent(RatingSource.MY_ANIME_LIST, malUrl);
        }

        String mdblistSlug = cleanId(ids.get("mdblist"));
        if (mediaType != MediaType.UNKNOWN && SAFE_SEGMENT.matcher(mdblistSlug).matches()
                && !".".equals(mdblistSlug) && !"..".equals(mdblistSlug)) {
            String mdbUrl = DetailMetadata.safeRatingUrl(
                    "https://mdblist.com/" + (mediaType == MediaType.TV ? "show/" : "movie/") + mdblistSlug);
            if (!mdbUrl.isEmpty()) links.putIfAbsent(RatingSource.MDBLIST, mdbUrl);
        }
    }

    private static String resolvePlatformUrl(RatingSource source, String raw, MediaType mediaType) {
        if (source == null || raw == null) return "";
        String text = raw.trim();
        if (text.isEmpty() || "null".equalsIgnoreCase(text)) return "";
        return switch (source) {
            case TMDB -> resolveWithPrefix(text, "https://www.themoviedb.org", HOSTS_TMDB, List.of("/movie/", "/tv/"));
            case DOUBAN -> resolveWithPrefix(text, "https://movie.douban.com", HOSTS_DOUBAN, List.of("/subject/"));
            case BANGUMI -> resolveWithPrefix(text, "https://bgm.tv", HOSTS_BANGUMI, List.of("/subject/"));
            case IMDB -> resolveImdbUrl(text);
            case ROTTEN_TOMATOES, ROTTEN_TOMATOES_AUDIENCE ->
                    resolveWithPrefix(text, "https://www.rottentomatoes.com", HOSTS_ROTTEN, List.of("/m/", "/tv/"));
            case METACRITIC -> resolveMediaSlugUrl(text, "https://www.metacritic.com", HOSTS_METACRITIC,
                    List.of("/movie/", "/tv/"), mediaType, "movie", "tv", true);
            case TRAKT -> resolveMediaSlugUrl(text, "https://trakt.tv", HOSTS_TRAKT,
                    List.of("/movies/", "/shows/"), mediaType, "movies", "shows", false);
            case LETTERBOXD -> resolveWithPrefix(text, "https://letterboxd.com", HOSTS_LETTERBOXD, List.of("/film/"));
            case MY_ANIME_LIST -> resolveMalUrl(text);
            case ROGER_EBERT -> resolveRogerEbertUrl(text);
            case MDBLIST -> resolveMediaSlugUrl(text, "https://mdblist.com", HOSTS_MDBLIST,
                    List.of("/movie/", "/show/"), mediaType, "movie", "show", false);
        };
    }

    private static String resolveImdbUrl(String text) {
        if (isHttpScheme(text)) return safeAbsoluteBrandUrl(text, HOSTS_IMDB);
        if (IMDB_ID.matcher(text).matches()) {
            return DetailMetadata.safeRatingUrl("https://www.imdb.com/title/" + text);
        }
        return resolveSafeRelativePath(text, "https://www.imdb.com", List.of("/title/"));
    }

    private static String resolveMalUrl(String text) {
        if (isHttpScheme(text)) return safeAbsoluteBrandUrl(text, HOSTS_MAL);
        if (POSITIVE_INT.matcher(text).matches()) {
            return DetailMetadata.safeRatingUrl("https://myanimelist.net/anime/" + text);
        }
        return resolveSafeRelativePath(text, "https://myanimelist.net", List.of("/anime/"));
    }

    private static String resolveRogerEbertUrl(String text) {
        if (isHttpScheme(text)) return safeAbsoluteBrandUrl(text, HOSTS_ROGER_EBERT);
        String rel = resolveSafeRelativePath(text, "https://www.rogerebert.com", List.of("/reviews/"));
        if (!rel.isEmpty()) return rel;
        String slug = stripLeadingSlash(text);
        if (isSafeSlug(slug)) return DetailMetadata.safeRatingUrl("https://www.rogerebert.com/reviews/" + slug);
        return "";
    }

    private static String resolveWithPrefix(String text, String origin, Set<String> hosts, List<String> allowedPrefixes) {
        if (isHttpScheme(text)) return safeAbsoluteBrandUrl(text, hosts);
        return resolveSafeRelativePath(text, origin, allowedPrefixes);
    }

    private static String resolveMediaSlugUrl(String text, String origin, Set<String> hosts,
                                              List<String> allowedPrefixes, MediaType mediaType,
                                              String movieSeg, String tvSeg, boolean trailingSlash) {
        if (isHttpScheme(text)) return safeAbsoluteBrandUrl(text, hosts);
        String rel = resolveSafeRelativePath(text, origin, allowedPrefixes);
        if (!rel.isEmpty()) return rel;
        if (mediaType == MediaType.UNKNOWN) return "";
        String slug = stripLeadingSlash(text);
        if (!isSafeSlug(slug)) return "";
        String seg = mediaType == MediaType.TV ? tvSeg : movieSeg;
        return DetailMetadata.safeRatingUrl(origin + "/" + seg + "/" + slug + (trailingSlash ? "/" : ""));
    }

    private static String resolveSafeRelativePath(String text, String origin, List<String> allowedPrefixes) {
        if (text.startsWith("//") || text.contains(":") || text.contains("..") || text.contains("\\") || text.contains(" ")) {
            return "";
        }
        String normalized = text.startsWith("/") ? text : "/" + text;
        if (!SAFE_REL_PATH.matcher(normalized).matches()) return "";
        boolean prefixOk = false;
        for (String prefix : allowedPrefixes) {
            if (normalized.startsWith(prefix) && normalized.length() > prefix.length()) {
                prefixOk = true;
                break;
            }
        }
        if (!prefixOk) return "";
        return DetailMetadata.safeRatingUrl(origin + normalized);
    }

    private static String safeAbsoluteBrandUrl(String raw, Set<String> allowedHosts) {
        String safe = DetailMetadata.safeRatingUrl(raw);
        if (safe.isEmpty()) return "";
        try {
            URI uri = URI.create(safe);
            String host = uri.getHost();
            if (host == null || !allowedHosts.contains(host.toLowerCase(Locale.ROOT))) return "";
            if (uri.getPort() != -1) return "";
            String upgraded = "http".equalsIgnoreCase(uri.getScheme()) ? "https" + safe.substring(4) : safe;
            return DetailMetadata.safeRatingUrl(upgraded);
        } catch (IllegalArgumentException ignored) {
            return "";
        }
    }

    private static boolean isHttpScheme(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        return lower.startsWith("https://") || lower.startsWith("http://");
    }

    private static String stripLeadingSlash(String text) {
        return text.startsWith("/") ? text.substring(1) : text;
    }

    private static boolean isSafeSlug(String slug) {
        return !slug.isEmpty() && !".".equals(slug) && !"..".equals(slug) && SAFE_SEGMENT.matcher(slug).matches();
    }

    private static String firstValidImdbId(String first, String second) {
        if (IMDB_ID.matcher(first).matches()) return first;
        if (IMDB_ID.matcher(second).matches()) return second;
        return "";
    }

    private static String cleanText(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) return "";
        JsonPrimitive p = element.getAsJsonPrimitive();
        if (!p.isString()) return "";
        return p.getAsString().trim();
    }

    private static String cleanId(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) return "";
        JsonPrimitive p = element.getAsJsonPrimitive();
        if (p.isBoolean()) return "";
        if (p.isString()) return p.getAsString().trim();
        if (p.isNumber()) return p.getAsString().trim();
        return "";
    }

    private static double parseFiniteDouble(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) return Double.NaN;
        JsonPrimitive p = element.getAsJsonPrimitive();
        if (p.isBoolean()) return Double.NaN;
        if (p.isNumber()) {
            try {
                double v = p.getAsDouble();
                return Double.isFinite(v) ? v : Double.NaN;
            } catch (RuntimeException ignored) {
                return Double.NaN;
            }
        }
        if (p.isString()) {
            String s = p.getAsString().trim();
            if (s.isEmpty() || s.length() > 64 || !STRICT_DECIMAL.matcher(s).matches()) return Double.NaN;
            try {
                double v = Double.parseDouble(s);
                return Double.isFinite(v) ? v : Double.NaN;
            } catch (NumberFormatException ignored) {
                return Double.NaN;
            }
        }
        return Double.NaN;
    }

    private static double parsePatternDouble(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        if (!m.matches()) return Double.NaN;
        try {
            double v = Double.parseDouble(m.group(1));
            return Double.isFinite(v) ? v : Double.NaN;
        } catch (NumberFormatException ignored) {
            return Double.NaN;
        }
    }

    private static long parseVotes(JsonElement element) {
        if (element == null || !element.isJsonPrimitive()) return 0L;
        JsonPrimitive p = element.getAsJsonPrimitive();
        if (p.isBoolean()) return 0L;
        if (p.isNumber()) {
            String raw = p.getAsString().trim();
            if (raw.isEmpty() || raw.length() > 64) return 0L;
            try {
                BigDecimal bd = new BigDecimal(raw);
                if (bd.signum() <= 0 || bd.compareTo(MAX_LONG_DECIMAL) > 0) return 0L;
                BigInteger rounded = bd.setScale(0, RoundingMode.HALF_UP).toBigInteger();
                if (rounded.signum() <= 0 || rounded.compareTo(MAX_LONG_INT) > 0) return 0L;
                // Range checked above; longValueExact() is unavailable on older Android versions.
                return rounded.longValue();
            } catch (RuntimeException ignored) {
                return 0L;
            }
        }
        if (p.isString()) {
            String raw = p.getAsString().trim();
            if (raw.isEmpty() || raw.length() > 64 || !COMMA_DIGITS.matcher(raw).matches()) return 0L;
            try {
                long value = Long.parseLong(raw.replace(",", ""));
                return value > 0 ? value : 0L;
            } catch (NumberFormatException ignored) {
                return 0L;
            }
        }
        return 0L;
    }

    private static boolean isValidRange(double value, double max) {
        return Double.isFinite(value) && value > 0 && value <= max;
    }
}
