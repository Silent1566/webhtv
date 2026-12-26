package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.metadata.DetailMetadata.Identity;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingResult;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.fongmi.android.tv.metadata.DetailMetadata.Source;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.LongSupplier;

/** One optional, identity-aware MDBList lookup followed by an OMDb fill-only fallback. */
public final class MetadataExternalRatings {
    private static final Set<RatingSource> OMDB_SOURCES = Set.of(RatingSource.IMDB,
            RatingSource.ROTTEN_TOMATOES, RatingSource.METACRITIC);
    interface Bridge { String resolve(Identity identity, String language) throws Exception; }
    interface MdblistFetch { RatingResult fetch(int tmdbId, String imdbId, MediaType type, String key) throws Exception; }
    interface OmdbFetch { RatingResult fetch(String imdbId, String key) throws Exception; }

    private MetadataExternalRatings() {}

    static RatingResult resolve(Identity identity, String language, String trustedImdbId, Set<RatingSource> enabled,
                                String mdblistKey, String omdbKey, boolean wikidataEnabled, LongSupplier policyRevision,
                                Bridge bridge, MdblistFetch mdblist, OmdbFetch omdb) {
        if (enabled == null || enabled.isEmpty() || Thread.currentThread().isInterrupted()) return RatingResult.EMPTY;
        boolean useMdblist = validMdblistKey(mdblistKey) && enabled.stream().anyMatch(source ->
                source != RatingSource.DOUBAN && source != RatingSource.BANGUMI);
        boolean useOmdb = validOmdbKey(omdbKey) && enabled.stream().anyMatch(OMDB_SOURCES::contains);
        if (!useMdblist && !useOmdb) return RatingResult.EMPTY;
        long revision = policyRevision.getAsLong();
        int tmdbId = tmdbId(identity);
        MediaType mediaType = identity == null ? MediaType.UNKNOWN : identity.type();
        String imdbId = validImdbId(trustedImdbId) ? trustedImdbId : "";
        boolean bridgeAttempted = tmdbId == 0 && imdbId.isEmpty() && wikidataEnabled && identity != null;
        if (bridgeAttempted)
            imdbId = bridgeId(identity, language, bridge);
        if (!current(revision, policyRevision)) return RatingResult.EMPTY;

        RatingResult result = RatingResult.EMPTY;
        if (useMdblist && (tmdbId > 0 || validImdbId(imdbId))) {
            try {
                RatingResult loaded = mdblist.fetch(tmdbId, imdbId, mediaType, DetailMetadata.text(mdblistKey));
                if (loaded != null) result = loaded.filtered(enabled);
            } catch (CancellationException e) { throw e; }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return RatingResult.EMPTY; }
            catch (Exception ignored) { /* Optional enhancement; allow the independent fallback. */ }
            if (!current(revision, policyRevision)) return RatingResult.EMPTY;
        }
        Set<RatingSource> present = new java.util.HashSet<>();
        result.ratings().forEach(rating -> present.add(rating.source()));
        boolean missingOmdbSource = enabled.stream().anyMatch(source -> OMDB_SOURCES.contains(source) && !present.contains(source));
        if (useOmdb && missingOmdbSource) {
            if (!validImdbId(imdbId)) imdbId = imdbIdFrom(result);
            if (!validImdbId(imdbId) && !bridgeAttempted && wikidataEnabled && identity != null)
                imdbId = bridgeId(identity, language, bridge);
            if (!current(revision, policyRevision)) return RatingResult.EMPTY;
            if (validImdbId(imdbId)) {
                try {
                    RatingResult loaded = omdb.fetch(imdbId, DetailMetadata.text(omdbKey));
                    if (loaded != null) result = result.mergeMissing(loaded.filtered(enabled));
                } catch (CancellationException e) { throw e; }
                catch (InterruptedException e) { Thread.currentThread().interrupt(); return RatingResult.EMPTY; }
                catch (Exception ignored) { /* Keep the preceding MDBList scores. */ }
            }
        }
        return current(revision, policyRevision) ? result.filtered(enabled) : RatingResult.EMPTY;
    }

    private static int tmdbId(Identity identity) {
        if (identity == null || identity.source() != Source.TMDB || identity.type() == MediaType.UNKNOWN) return 0;
        try { return Integer.parseInt(identity.id()); } catch (NumberFormatException ignored) { return 0; }
    }
    private static String bridgeId(Identity identity, String language, Bridge bridge) {
        try {
            String id = bridge.resolve(identity, language);
            return validImdbId(id) ? id : "";
        } catch (CancellationException e) { throw e; }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return ""; }
        catch (Exception ignored) { return ""; }
    }
    private static String imdbIdFrom(RatingResult result) {
        String url = result.links().getOrDefault(RatingSource.IMDB, "");
        try {
            String path = java.net.URI.create(url).getPath();
            if (path == null) return "";
            java.util.regex.Matcher match = java.util.regex.Pattern.compile("^/title/(tt[0-9]{7,10})(?:/.*)?$").matcher(path);
            return match.matches() ? match.group(1) : "";
        } catch (IllegalArgumentException ignored) { return ""; }
    }
    private static boolean validImdbId(String id) { return id != null && id.matches("tt[0-9]{7,10}"); }
    private static boolean validMdblistKey(String key) { return DetailMetadata.text(key).matches("[A-Za-z0-9_-]{1,128}"); }
    private static boolean validOmdbKey(String key) { return DetailMetadata.text(key).matches("[A-Za-z0-9]{1,64}"); }
    private static boolean current(long revision, LongSupplier policyRevision) {
        return !Thread.currentThread().isInterrupted() && revision == policyRevision.getAsLong();
    }
}
