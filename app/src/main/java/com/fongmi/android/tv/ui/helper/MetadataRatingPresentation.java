package com.fongmi.android.tv.ui.helper;

import android.content.Context;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.metadata.DetailMetadata;
import com.fongmi.android.tv.metadata.DetailMetadata.Rating;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.fongmi.android.tv.metadata.MetadataFieldRules;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Field;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Mode;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Origin;
import com.fongmi.android.tv.metadata.MetadataFieldRules.Rule;
import com.fongmi.android.tv.metadata.MetadataPreferences;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Shared UI presentation & rule adapter for the 12 detail rating platforms and their external links.
 * Keeps Mobile, TV (Leanback), Standalone TmdbDetailActivity, and MetadataFieldRulesDialog consistent.
 */
public final class MetadataRatingPresentation {
    private static final List<RatingSource> DEFAULT_ORDER = List.of(
            RatingSource.TMDB,
            RatingSource.DOUBAN,
            RatingSource.BANGUMI,
            RatingSource.IMDB,
            RatingSource.ROTTEN_TOMATOES,
            RatingSource.ROTTEN_TOMATOES_AUDIENCE,
            RatingSource.METACRITIC,
            RatingSource.TRAKT,
            RatingSource.LETTERBOXD,
            RatingSource.MY_ANIME_LIST,
            RatingSource.ROGER_EBERT,
            RatingSource.MDBLIST
    );

    public record ExternalLink(RatingSource source, String label, String url, String ratingText) {}

    private MetadataRatingPresentation() {}

    public static List<RatingSource> defaultOrder() {
        return DEFAULT_ORDER;
    }

    public static Origin originOf(RatingSource source) {
        if (source == null) return null;
        return switch (source) {
            case TMDB -> Origin.TMDB;
            case DOUBAN -> Origin.DOUBAN;
            case BANGUMI -> Origin.BANGUMI;
            case IMDB -> Origin.IMDB;
            case ROTTEN_TOMATOES -> Origin.ROTTEN_TOMATOES;
            case ROTTEN_TOMATOES_AUDIENCE -> Origin.ROTTEN_TOMATOES_AUDIENCE;
            case METACRITIC -> Origin.METACRITIC;
            case TRAKT -> Origin.TRAKT;
            case LETTERBOXD -> Origin.LETTERBOXD;
            case MY_ANIME_LIST -> Origin.MY_ANIME_LIST;
            case ROGER_EBERT -> Origin.ROGER_EBERT;
            case MDBLIST -> Origin.MDBLIST;
        };
    }

    public static RatingSource ratingSourceOf(Origin origin) {
        if (origin == null) return null;
        return switch (origin) {
            case TMDB -> RatingSource.TMDB;
            case DOUBAN -> RatingSource.DOUBAN;
            case BANGUMI -> RatingSource.BANGUMI;
            case IMDB -> RatingSource.IMDB;
            case ROTTEN_TOMATOES -> RatingSource.ROTTEN_TOMATOES;
            case ROTTEN_TOMATOES_AUDIENCE -> RatingSource.ROTTEN_TOMATOES_AUDIENCE;
            case METACRITIC -> RatingSource.METACRITIC;
            case TRAKT -> RatingSource.TRAKT;
            case LETTERBOXD -> RatingSource.LETTERBOXD;
            case MY_ANIME_LIST -> RatingSource.MY_ANIME_LIST;
            case ROGER_EBERT -> RatingSource.ROGER_EBERT;
            case MDBLIST -> RatingSource.MDBLIST;
            case SOURCE -> null;
        };
    }

    public static int labelRes(RatingSource source) {
        if (source == null) return R.string.metadata_rating_source_tmdb;
        return switch (source) {
            case TMDB -> R.string.metadata_rating_source_tmdb;
            case DOUBAN -> R.string.metadata_rating_source_douban;
            case BANGUMI -> R.string.metadata_rating_source_bangumi;
            case IMDB -> R.string.metadata_rating_source_imdb;
            case ROTTEN_TOMATOES -> R.string.metadata_rating_source_rotten_tomatoes;
            case ROTTEN_TOMATOES_AUDIENCE -> R.string.metadata_rating_source_rotten_tomatoes_audience;
            case METACRITIC -> R.string.metadata_rating_source_metacritic;
            case TRAKT -> R.string.metadata_rating_source_trakt;
            case LETTERBOXD -> R.string.metadata_rating_source_letterboxd;
            case MY_ANIME_LIST -> R.string.metadata_rating_source_my_anime_list;
            case ROGER_EBERT -> R.string.metadata_rating_source_roger_ebert;
            case MDBLIST -> R.string.metadata_rating_source_mdblist;
        };
    }

    public static int labelRes(Origin origin) {
        if (origin == null || origin == Origin.SOURCE) return R.string.metadata_fields_source;
        return labelRes(ratingSourceOf(origin));
    }

    /**
     * Canonical concise display label for rating chips & external links (consistent across locales).
     */
    public static String shortLabel(RatingSource source) {
        if (source == null) return "";
        return switch (source) {
            case TMDB -> "TMDB";
            case DOUBAN -> "豆瓣";
            case BANGUMI -> "Bangumi";
            case IMDB -> "IMDb";
            case ROTTEN_TOMATOES -> "烂番茄";
            case ROTTEN_TOMATOES_AUDIENCE -> "爆米花";
            case METACRITIC -> "Metacritic";
            case TRAKT -> "Trakt";
            case LETTERBOXD -> "Letterboxd";
            case MY_ANIME_LIST -> "MAL";
            case ROGER_EBERT -> "RogerEbert";
            case MDBLIST -> "MDBList";
        };
    }

    public static String label(Context context, RatingSource source) {
        if (source == null) return "";
        return context == null ? shortLabel(source) : context.getString(labelRes(source));
    }

    public static String label(Context context, Origin origin) {
        if (origin == null) return "";
        if (origin == Origin.SOURCE) {
            return context == null ? "Source" : context.getString(R.string.metadata_fields_source);
        }
        return label(context, ratingSourceOf(origin));
    }

    public static String colorHex(RatingSource source) {
        if (source == null) return "#21D07A";
        return switch (source) {
            case TMDB -> "#21D07A";
            case DOUBAN -> "#00B51D";
            case BANGUMI -> "#F09199";
            case IMDB -> "#F5C518";
            case ROTTEN_TOMATOES -> "#FA320A";
            case ROTTEN_TOMATOES_AUDIENCE -> "#F59E0B";
            case METACRITIC -> "#FFCC33";
            case TRAKT -> "#ED1C24";
            case LETTERBOXD -> "#00E054";
            case MY_ANIME_LIST -> "#2E51A2";
            case ROGER_EBERT -> "#E11D48";
            case MDBLIST -> "#38BDF8";
        };
    }

    public static int colorInt(RatingSource source) {
        if (source == null) return 0xFF21D07A;
        return switch (source) {
            case TMDB -> 0xFF21D07A;
            case DOUBAN -> 0xFF00B51D;
            case BANGUMI -> 0xFFF09199;
            case IMDB -> 0xFFF5C518;
            case ROTTEN_TOMATOES -> 0xFFFA320A;
            case ROTTEN_TOMATOES_AUDIENCE -> 0xFFF59E0B;
            case METACRITIC -> 0xFFFFCC33;
            case TRAKT -> 0xFFED1C24;
            case LETTERBOXD -> 0xFF00E054;
            case MY_ANIME_LIST -> 0xFF2E51A2;
            case ROGER_EBERT -> 0xFFE11D48;
            case MDBLIST -> 0xFF38BDF8;
        };
    }

    /**
     * Formats a rating value in its native platform scale:
     * - Rotten Tomatoes / Popcornmeter / Trakt: percent (e.g. 87%)
     * - Metacritic: /100 (e.g. 78/100)
     * - Letterboxd: /5 (e.g. 4.0/5)
     * - RogerEbert: /4 (e.g. 3.5/4)
     * - TMDB / Douban / Bangumi / IMDb / MAL / MDBList: /10 (e.g. 8.2/10, 7/10)
     */
    public static String formatValue(Rating rating) {
        if (rating == null) return "";
        return formatValue(rating.source(), rating.value(), rating.scale());
    }

    public static String formatValue(Rating rating, boolean includeVotes) {
        String base = formatValue(rating);
        if (base.isEmpty() || !includeVotes) return base;
        String votes = formatVotes(rating.votes());
        return votes.isEmpty() ? base : base + " (" + votes + ")";
    }

    public static String formatValue(RatingSource source, double value, int scale) {
        if (source == null || !Double.isFinite(value) || value <= 0 || scale <= 0) return "";
        return switch (source) {
            case ROTTEN_TOMATOES, ROTTEN_TOMATOES_AUDIENCE, TRAKT -> {
                long percent = scale == 100 ? Math.round(value) : Math.round((value / scale) * 100.0);
                yield percent + "%";
            }
            case METACRITIC -> {
                long score = scale == 100 ? Math.round(value) : Math.round((value / scale) * 100.0);
                yield score + "/100";
            }
            case LETTERBOXD -> {
                double outOfFive = scale == 5 ? value : (value / scale) * 5.0;
                yield String.format(Locale.US, "%.1f/5", outOfFive);
            }
            case ROGER_EBERT -> {
                double outOfFour = scale == 4 ? value : (value / scale) * 4.0;
                yield String.format(Locale.US, "%.1f/4", outOfFour);
            }
            case MDBLIST -> {
                double outOfTen = scale == 10 ? value : (value / scale) * 10.0;
                yield plainDecimal(outOfTen) + "/10";
            }
            case TMDB, DOUBAN, BANGUMI, IMDB, MY_ANIME_LIST ->
                    plainDecimal(value) + "/" + scale;
        };
    }

    public static String formatVotes(long votes) {
        if (votes <= 0) return "";
        if (votes >= 1_000_000L) {
            return String.format(Locale.US, "%.1fM", votes / 1_000_000.0);
        }
        if (votes >= 10_000L) {
            return String.format(Locale.US, "%.1fK", votes / 1_000.0);
        }
        return String.format(Locale.US, "%,d", votes);
    }

    public static String formatVotesIfEnabled(Rating rating, MetadataFieldRules rules, boolean metadataEnabled) {
        if (rating == null || rating.votes() <= 0) return "";
        if (!isRatingEnabled(rules, metadataEnabled, rating.source())) return "";
        return formatVotes(rating.votes());
    }

    public static boolean isRatingEnabled(MetadataFieldRules rules, boolean metadataEnabled, RatingSource source) {
        if (!metadataEnabled || rules == null || source == null) return false;
        Origin origin = originOf(source);
        return origin != null && rules.rule(Field.RATING).order().contains(origin);
    }

    public static boolean isRatingEnabled(RatingSource source) {
        return isRatingEnabled(MetadataPreferences.fieldRules(), MetadataPreferences.isEnabled(), source);
    }

    public static Set<RatingSource> enabledRatingSources(MetadataFieldRules rules, boolean metadataEnabled) {
        if (!metadataEnabled || rules == null) return Set.of();
        Set<RatingSource> enabled = new LinkedHashSet<>();
        for (Origin origin : rules.rule(Field.RATING).order()) {
            RatingSource source = ratingSourceOf(origin);
            if (source != null) enabled.add(source);
        }
        return Collections.unmodifiableSet(enabled);
    }

    public static Set<RatingSource> enabledRatingSources() {
        return enabledRatingSources(MetadataPreferences.fieldRules(), MetadataPreferences.isEnabled());
    }

    public static List<Origin> ratingOrder() {
        return MetadataPreferences.fieldRules().rule(Field.RATING).order();
    }

    /**
     * Filters and orders ratings according to the active Field.RATING rule (PRIORITY vs AGGREGATE).
     */
    public static List<Rating> applyRule(List<Rating> ratings, MetadataFieldRules rules, boolean metadataEnabled) {
        if (!metadataEnabled || rules == null || ratings == null || ratings.isEmpty()) return List.of();
        Rule rule = rules.rule(Field.RATING);
        if (rule.order().isEmpty()) return List.of();
        Map<RatingSource, Rating> bySource = new EnumMap<>(RatingSource.class);
        for (Rating rating : ratings) {
            if (rating != null && rating.value() > 0 && rating.scale() > 0) {
                bySource.putIfAbsent(rating.source(), rating);
            }
        }
        List<Rating> result = new ArrayList<>();
        for (Origin origin : rule.order()) {
            RatingSource source = ratingSourceOf(origin);
            if (source == null) continue;
            Rating rating = bySource.get(source);
            if (rating == null) continue;
            result.add(rating);
            if (rule.mode() == Mode.PRIORITY) break;
        }
        return List.copyOf(result);
    }

    public static RatingSource parseLegacyPlatform(String label) {
        if (label == null) return null;
        String text = label.trim();
        if (text.isEmpty()) return null;
        int star = text.indexOf(" ★ ");
        if (star > 0) text = text.substring(0, star).trim();
        String upper = text.toUpperCase(Locale.ROOT);
        if (upper.startsWith("METADATA:")) {
            try {
                return RatingSource.valueOf(upper.substring("METADATA:".length()));
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return switch (upper) {
            case "TMDB" -> RatingSource.TMDB;
            case "豆瓣", "DOUBAN" -> RatingSource.DOUBAN;
            case "BANGUMI" -> RatingSource.BANGUMI;
            case "IMDB", "IMDB（经 OMDB）", "IMDB (VIA OMDB)" -> RatingSource.IMDB;
            case "烂番茄", "ROTTEN TOMATOES", "ROTTEN_TOMATOES" -> RatingSource.ROTTEN_TOMATOES;
            case "爆米花", "POPCORNMETER", "ROTTEN TOMATOES AUDIENCE", "ROTTEN_TOMATOES_AUDIENCE" -> RatingSource.ROTTEN_TOMATOES_AUDIENCE;
            case "METACRITIC", "METASCORE" -> RatingSource.METACRITIC;
            case "TRAKT" -> RatingSource.TRAKT;
            case "LETTERBOXD" -> RatingSource.LETTERBOXD;
            case "MAL", "MYANIMELIST", "MY_ANIME_LIST" -> RatingSource.MY_ANIME_LIST;
            case "ROGEREBERT", "ROGER EBERT", "ROGER_EBERT" -> RatingSource.ROGER_EBERT;
            case "MDBLIST" -> RatingSource.MDBLIST;
            default -> null;
        };
    }

    public static boolean isManagedLegacyLabel(String label) {
        return parseLegacyPlatform(label) != null;
    }

    public static boolean matchesLegacyLabel(String label, RatingSource source) {
        return source != null && parseLegacyPlatform(label) == source;
    }

    /**
     * Checks whether a legacy OMDb platform (IMDb / Rotten Tomatoes / Metacritic) should be shown
     * in no-session mode. Returns false whenever a metadata session owns ratings or the platform is disabled.
     */
    public static boolean allowLegacyOmdbSource(RatingSource source, boolean sessionOwned, MetadataFieldRules rules, boolean metadataEnabled) {
        if (source == null || sessionOwned) return false;
        return isRatingEnabled(rules, metadataEnabled, source);
    }

    public static boolean allowLegacyOmdbSource(RatingSource source, boolean sessionOwned) {
        return allowLegacyOmdbSource(source, sessionOwned, MetadataPreferences.fieldRules(), MetadataPreferences.isEnabled());
    }

    public static boolean allowAnyLegacyOmdb(boolean sessionOwned, MetadataFieldRules rules, boolean metadataEnabled) {
        if (sessionOwned) return false;
        return allowLegacyOmdbSource(RatingSource.IMDB, false, rules, metadataEnabled)
                || allowLegacyOmdbSource(RatingSource.ROTTEN_TOMATOES, false, rules, metadataEnabled)
                || allowLegacyOmdbSource(RatingSource.METACRITIC, false, rules, metadataEnabled);
    }

    public static boolean allowAnyLegacyOmdb(boolean sessionOwned) {
        return allowAnyLegacyOmdb(sessionOwned, MetadataPreferences.fieldRules(), MetadataPreferences.isEnabled());
    }

    public static boolean allowLegacyChip(String platform, boolean hasSessionOverlay, boolean sessionOwned, MetadataFieldRules rules, boolean metadataEnabled) {
        RatingSource source = parseLegacyPlatform(platform);
        if (source == null) return true; // Non-managed chip (e.g. Box Office) stays visible
        if (hasSessionOverlay) return false; // Session output (including empty / PRIORITY) is authoritative
        if (sessionOwned) return false; // Bound session suppresses every managed legacy source before its display callback
        Origin origin = originOf(source);
        if (origin == Origin.MDBLIST || (origin != null && origin.isRatingOnly())) {
            return allowLegacyOmdbSource(source, sessionOwned, rules, metadataEnabled);
        }
        return true;
    }

    public static boolean allowLegacyChip(String platform, boolean hasSessionOverlay, boolean sessionOwned) {
        RatingSource source = parseLegacyPlatform(platform);
        if (source == null) return true;
        if (hasSessionOverlay || sessionOwned) return false;
        return allowLegacyChip(platform, hasSessionOverlay, sessionOwned, MetadataPreferences.fieldRules(), MetadataPreferences.isEnabled());
    }

    public static String safeHttpUrl(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return "";
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c <= 0x1F || c == 0x7F || Character.isWhitespace(c)) return "";
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null || (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme))) return "";
            if (uri.getHost() == null || uri.getHost().isBlank()) return "";
            if (uri.getRawUserInfo() != null) return "";
            String path = uri.getRawPath();
            if (path != null && (path.contains("/../") || path.endsWith("/..") || path.equals("..")
                    || path.contains("\\") || path.toLowerCase(Locale.ROOT).contains("%2e%2e"))) {
                return "";
            }
            return trimmed;
        } catch (IllegalArgumentException ignored) {
            return "";
        }
    }

    public static boolean isTrustedImdbId(String imdbId) {
        return imdbId != null && imdbId.trim().matches("tt[0-9]{7,10}");
    }

    public static String resolveRatingUrl(Rating rating, Map<RatingSource, String> ratingLinks) {
        if (rating == null) return "";
        String direct = safeHttpUrl(rating.url());
        if (!direct.isEmpty()) return direct;
        if (ratingLinks != null) {
            String linked = safeHttpUrl(ratingLinks.get(rating.source()));
            if (!linked.isEmpty()) return linked;
            if (rating.source() == RatingSource.ROTTEN_TOMATOES_AUDIENCE) {
                String rt = safeHttpUrl(ratingLinks.get(RatingSource.ROTTEN_TOMATOES));
                if (!rt.isEmpty()) return rt;
            }
        }
        return "";
    }

    public static List<ExternalLink> buildExternalLinks(int tmdbId, String mediaType, String imdbId,
                                                        String title, String westernQuery,
                                                        DetailMetadata metadata, List<Origin> ratingOrder,
                                                        Map<RatingSource, String> legacyRatingTexts) {
        String normalizedType = "tv".equalsIgnoreCase(mediaType) ? "tv" : "movie";
        String trimmedImdb = isTrustedImdbId(imdbId) ? imdbId.trim() : "";
        String trimmedTitle = title == null ? "" : title.trim();
        String trimmedWestern = westernQuery == null ? "" : westernQuery.trim();

        Map<RatingSource, String> urls = new EnumMap<>(RatingSource.class);
        if (tmdbId > 0) {
            urls.put(RatingSource.TMDB, "https://www.themoviedb.org/" + normalizedType + "/" + tmdbId);
        }
        if (!trimmedTitle.isEmpty()) {
            urls.put(RatingSource.DOUBAN, "https://search.douban.com/movie/subject_search?search_text=" + encodeQuery(trimmedTitle));
        }
        if (!trimmedImdb.isEmpty()) {
            urls.put(RatingSource.IMDB, "https://www.imdb.com/title/" + trimmedImdb);
        }
        if (!trimmedWestern.isEmpty()) {
            urls.put(RatingSource.ROTTEN_TOMATOES, "https://www.rottentomatoes.com/search?search=" + encodeQuery(trimmedWestern));
            urls.put(RatingSource.METACRITIC, "https://www.metacritic.com/search/" + encodeQuery(trimmedWestern) + "/");
        }
        if (!trimmedImdb.isEmpty()) {
            String mdbType = "tv".equals(normalizedType) ? "show" : "movie";
            urls.put(RatingSource.MDBLIST, "https://mdblist.com/" + mdbType + "/" + trimmedImdb);
        }

        Map<RatingSource, String> directUrls = new EnumMap<>(RatingSource.class);
        Map<RatingSource, String> ratingTexts = new EnumMap<>(RatingSource.class);
        if (legacyRatingTexts != null) {
            for (Map.Entry<RatingSource, String> entry : legacyRatingTexts.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().trim().isEmpty()) {
                    ratingTexts.put(entry.getKey(), entry.getValue().trim());
                }
            }
        }

        if (metadata != null) {
            Map<RatingSource, String> links = metadata.ratingLinks();
            if (links != null) {
                for (Map.Entry<RatingSource, String> entry : links.entrySet()) {
                    applyDirectLink(directUrls, entry.getKey(), entry.getValue());
                }
            }
            for (Rating rating : metadata.ratings()) {
                if (rating == null) continue;
                applyDirectLink(directUrls, rating.source(), rating.url());
                String formatted = formatValue(rating);
                if (!formatted.isEmpty()) {
                    ratingTexts.put(rating.source(), formatted);
                }
            }
        }
        urls.putAll(directUrls);
        urls.remove(RatingSource.ROTTEN_TOMATOES_AUDIENCE);

        LinkedHashSet<RatingSource> ordered = new LinkedHashSet<>();
        if (ratingOrder != null) {
            for (Origin origin : ratingOrder) {
                RatingSource source = ratingSourceOf(origin);
                if (source != null && source != RatingSource.ROTTEN_TOMATOES_AUDIENCE && urls.containsKey(source)) {
                    ordered.add(source);
                }
            }
        }
        for (RatingSource source : DEFAULT_ORDER) {
            if (source != RatingSource.ROTTEN_TOMATOES_AUDIENCE && urls.containsKey(source)) {
                ordered.add(source);
            }
        }

        List<ExternalLink> result = new ArrayList<>(ordered.size());
        for (RatingSource source : ordered) {
            String url = safeHttpUrl(urls.get(source));
            if (url.isEmpty()) continue;
            String score = ratingTexts.getOrDefault(source, "");
            result.add(new ExternalLink(source, shortLabel(source), url, score));
        }
        return List.copyOf(result);
    }

    private static void applyDirectLink(Map<RatingSource, String> directUrls, RatingSource source, String rawUrl) {
        if (source == null) return;
        String safe = safeHttpUrl(rawUrl);
        if (safe.isEmpty()) return;
        if (source == RatingSource.ROTTEN_TOMATOES_AUDIENCE) {
            directUrls.putIfAbsent(RatingSource.ROTTEN_TOMATOES, safe);
            return;
        }
        directUrls.put(source, safe);
    }

    private static String encodeQuery(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String plainDecimal(double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }
}
