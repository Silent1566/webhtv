package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.bean.TmdbConfig;
import com.fongmi.android.tv.service.MdblistService;
import com.fongmi.android.tv.service.OmdbService;
import com.fongmi.android.tv.service.WikidataService;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.Query;
import com.fongmi.android.tv.metadata.DetailMetadata.Resource;
import com.fongmi.android.tv.metadata.provider.BangumiMetadataProvider;
import com.fongmi.android.tv.metadata.provider.DoubanMetadataProvider;
import com.fongmi.android.tv.metadata.provider.TmdbMetadataProvider;

import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class MetadataAccess {
    private static final MdblistService MDBLIST = new MdblistService();
    private static final MetadataExternalRatings.Bridge IMDB_BRIDGE = (id, lang) -> {
        var entity = WikidataService.resolve(id, lang);
        return entity == null ? "" : entity.imdbId();
    };
    private static final Pattern YEAR = Pattern.compile("(?<![0-9])(18[0-9]{2}|19[0-9]{2}|20[0-9]{2}|21[0-9]{2}|2200)(?![0-9])");
    private static final MetadataRepository REPOSITORY = new MetadataRepository(
            List.of(new TmdbMetadataProvider(), new DoubanMetadataProvider(), new BangumiMetadataProvider()),
            new MetadataPreferences(),
            source -> MetadataPreferences.isEnabled() && MetadataPreferences.isSourceEnabled(source),
            Clock.systemUTC(), MetadataPreferences::fieldRules, MetadataPreferences::policyRevision)
            .withPlatformRatings(MetadataAccess::resolveRatings)
            .withMdblistDetails(MetadataAccess::resolveMdblistDetails);

    private MetadataAccess() {}

    private static DetailMetadata.RatingResult resolveRatings(DetailMetadata.Identity identity, String language,
                                                              String trustedImdbId, java.util.Set<DetailMetadata.RatingSource> requested) {
        TmdbConfig config = TmdbConfig.effectiveCurrent();
        String mdblistKey = config.getMdblistApiKey(), omdbKey = config.getOmdbApiKey();
        java.util.Set<DetailMetadata.RatingSource> enabled = new java.util.HashSet<>(requested);
        enabled.retainAll(MetadataPreferences.enabledRatingSources());
        long revision = MetadataPreferences.policyRevision();
        java.util.function.LongSupplier current = () -> {
            TmdbConfig latest = TmdbConfig.effectiveCurrent();
            return java.util.Objects.equals(mdblistKey, latest.getMdblistApiKey())
                    && java.util.Objects.equals(config.getLanguage(), latest.getLanguage())
                    && java.util.Objects.equals(omdbKey, latest.getOmdbApiKey())
                    ? MetadataPreferences.policyRevision() : Long.MIN_VALUE;
        };
        if (current.getAsLong() != revision) return DetailMetadata.RatingResult.EMPTY;
        return MetadataExternalRatings.resolve(identity, language, trustedImdbId, enabled, mdblistKey, omdbKey,
                MetadataPreferences.isWikidataEnabled(), current,
                IMDB_BRIDGE,
                (id, imdb, type, key) -> {
                    DetailMetadata data = MDBLIST.fetchDetails(id, imdb, type, key, config.getLanguage());
                    return data == null ? DetailMetadata.RatingResult.EMPTY : new DetailMetadata.RatingResult(data.ratings(), data.ratingLinks());
                }, (id, key) -> OmdbService.ratings(OmdbService.fetch(id, key)));
    }

    private static DetailMetadata resolveMdblistDetails(DetailMetadata.Identity identity, String language, String imdbId) {
        TmdbConfig config = TmdbConfig.effectiveCurrent();
        String key = config.getMdblistApiKey();
        if (!MetadataPreferences.isEnabled() || !MetadataExternalRatings.validMdblistKey(key)) return null;
        long revision = MetadataPreferences.policyRevision();
        int tmdbId = MetadataExternalRatings.tmdbId(identity);
        String imdb = DetailMetadata.text(imdbId);
        if (tmdbId <= 0 && !MetadataExternalRatings.validImdbId(imdb) && identity != null && MetadataPreferences.isWikidataEnabled())
            imdb = MetadataExternalRatings.bridgeId(identity, language, IMDB_BRIDGE);
        if (Thread.currentThread().isInterrupted() || revision != MetadataPreferences.policyRevision()) return null;
        DetailMetadata result = MDBLIST.fetchDetails(tmdbId, imdb, identity == null ? MediaType.UNKNOWN : identity.type(),
                key, config.getLanguage());
        TmdbConfig latest = TmdbConfig.effectiveCurrent();
        return revision == MetadataPreferences.policyRevision() && MetadataPreferences.isEnabled()
                && java.util.Objects.equals(key, latest.getMdblistApiKey())
                && java.util.Objects.equals(config.getLanguage(), latest.getLanguage()) ? result : null;
    }

    public static MetadataRepository repository() { return REPOSITORY; }

    public static Resource currentResource(String siteKey, String vodId) {
        Config config = VodConfig.get().getConfig();
        return new Resource(config == null ? "" : config.getInterfaceKey(), siteKey, vodId);
    }

    public static DetailMetadata fromVod(Vod vod) {
        if (vod == null) return DetailMetadata.EMPTY;
        return new DetailMetadata(vod.getName(), vod.getContent(), vod.getPic(), "", year(vod.getYear()),
                vod.getTypeName(), vod.getArea(), vod.getActor(), vod.getDirector(), null);
    }

    public static Query query(Vod vod) {
        return new Query(vod.getName(), year(vod.getYear()), mediaType(vod.getTypeName()), Locale.getDefault().toLanguageTag());
    }

    public static int year(String value) {
        Matcher match = YEAR.matcher(DetailMetadata.text(value));
        return match.find() ? Integer.parseInt(match.group()) : 0;
    }

    private static MediaType mediaType(String label) {
        String value = label.toLowerCase(Locale.ROOT);
        if (value.contains("电影") || value.contains("電影") || value.equals("movie")) return MediaType.MOVIE;
        if (value.contains("电视剧") || value.contains("電視劇") || value.contains("剧集") || value.contains("劇集")
                || value.contains("国产剧") || value.contains("欧美剧") || value.contains("日剧") || value.contains("韩剧")
                || value.contains("台剧") || value.contains("港剧") || value.equals("tv")) return MediaType.TV;
        return MediaType.UNKNOWN;
    }
}
