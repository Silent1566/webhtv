package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.metadata.DetailMetadata.*;
import org.junit.Test;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class MetadataExternalRatingsTest {
    private Identity identity = new Identity(Source.TMDB, MediaType.MOVIE, "1");
    private String hint = "tt1234567", mdblistKey = "mdb-key", omdbKey = "omdbkey";
    private Set<RatingSource> enabled = Set.of(RatingSource.IMDB, RatingSource.ROTTEN_TOMATOES, RatingSource.METACRITIC);
    private RatingResult mdb = RatingResult.EMPTY, omdb = RatingResult.EMPTY;
    private final AtomicInteger mdbCalls = new AtomicInteger(), omdbCalls = new AtomicInteger(), bridgeCalls = new AtomicInteger();
    private final AtomicInteger revision = new AtomicInteger();
    private int requestedTmdbId;
    private String requestedImdbId;
    private String bridgedId = "tt7654321";
    private boolean changePolicy, failMdblist, wikidata = true;

    private RatingResult lookup() throws Exception {
        return MetadataExternalRatings.resolve(identity, "en", hint, enabled, mdblistKey, omdbKey, wikidata, revision::get,
                (id, language) -> { bridgeCalls.incrementAndGet(); return bridgedId; },
                (tmdbId, imdbId, mediaType, key) -> {
                    mdbCalls.incrementAndGet(); requestedTmdbId = tmdbId; requestedImdbId = imdbId;
                    if (changePolicy) revision.incrementAndGet();
                    if (failMdblist) throw new java.io.IOException("fixture");
                    return mdb;
                },
                (imdbId, key) -> { omdbCalls.incrementAndGet(); requestedImdbId = imdbId; return omdb; });
    }
    private Rating rating(RatingSource source, double value) {
        return new Rating(source, value, source == RatingSource.ROTTEN_TOMATOES || source == RatingSource.METACRITIC ? 100 : 10);
    }

    @Test public void mdblistWinsAndCompleteEnabledScoresAvoidOmdbAndBridge() throws Exception {
        mdb = new RatingResult(List.of(rating(RatingSource.IMDB, 8.8), rating(RatingSource.ROTTEN_TOMATOES, 91),
                rating(RatingSource.METACRITIC, 80)), Map.of());
        assertEquals(mdb, lookup()); assertEquals(1, mdbCalls.get()); assertEquals(0, omdbCalls.get());
        assertEquals(0, bridgeCalls.get()); assertEquals(1, requestedTmdbId);
    }
    @Test public void omdbOnlyFillsMissingEnabledSourcesWithoutOverwritingMdblist() throws Exception {
        mdb = new RatingResult(List.of(rating(RatingSource.IMDB, 8.8)), Map.of());
        omdb = new RatingResult(List.of(rating(RatingSource.IMDB, 8.1), rating(RatingSource.ROTTEN_TOMATOES, 91),
                rating(RatingSource.METACRITIC, 80)), Map.of());
        var result = lookup(); assertEquals(3, result.ratings().size());
        assertEquals(8.8, result.ratings().stream().filter(r -> r.source() == RatingSource.IMDB).findFirst().orElseThrow().value(), 0);
        assertEquals(1, mdbCalls.get()); assertEquals(1, omdbCalls.get()); assertEquals(0, bridgeCalls.get());
    }
    @Test public void disabledOmdbPlatformsDoNotTriggerFallbackOrLeakVotes() throws Exception {
        enabled = Set.of(RatingSource.MY_ANIME_LIST); hint = "";
        mdb = new RatingResult(List.of(rating(RatingSource.MY_ANIME_LIST, 8.6), new Rating(RatingSource.IMDB, 8.8, 10, 123, "")), Map.of());
        var result = lookup(); assertEquals(List.of(rating(RatingSource.MY_ANIME_LIST, 8.6)), result.ratings());
        assertEquals(1, mdbCalls.get()); assertEquals(0, omdbCalls.get()); assertEquals(0, bridgeCalls.get());
    }
    @Test public void noMdblistKeyKeepsExistingOmdbFallback() throws Exception {
        mdblistKey = ""; omdb = new RatingResult(List.of(rating(RatingSource.IMDB, 8.8)), Map.of());
        assertEquals(omdb, lookup()); assertEquals(0, mdbCalls.get()); assertEquals(1, omdbCalls.get());
    }
    @Test public void responseImdbLinkAllowsFallbackWithoutExtraIdentityBridge() throws Exception {
        hint = ""; mdb = new RatingResult(List.of(), Map.of(RatingSource.IMDB, "https://www.imdb.com/title/tt1234567/"));
        omdb = new RatingResult(List.of(rating(RatingSource.IMDB, 8.8)), Map.of());
        assertEquals(1, lookup().ratings().size()); assertEquals("tt1234567", requestedImdbId); assertEquals(0, bridgeCalls.get());
    }
    @Test public void noCredentialsOrNoEnabledSourcesMakeZeroRequests() throws Exception {
        mdblistKey = ""; omdbKey = ""; assertEquals(RatingResult.EMPTY, lookup());
        assertEquals(0, mdbCalls.get()); assertEquals(0, omdbCalls.get()); assertEquals(0, bridgeCalls.get());
        mdblistKey = "mdb-key"; omdbKey = "omdbkey"; enabled = Set.of();
        assertEquals(RatingResult.EMPTY, lookup()); assertEquals(0, mdbCalls.get()); assertEquals(0, omdbCalls.get());
    }
    @Test public void nonTmdbIdentityWithoutBridgeOrTrustedIdMakesZeroRequests() throws Exception {
        identity = new Identity(Source.DOUBAN, MediaType.MOVIE, "2"); hint = ""; wikidata = false;
        assertEquals(RatingResult.EMPTY, lookup()); assertEquals(0, mdbCalls.get()); assertEquals(0, omdbCalls.get());
    }
    @Test public void policyChangeDuringMdblistDropsResultAndDoesNotRunFallback() throws Exception {
        changePolicy = true; mdb = new RatingResult(List.of(rating(RatingSource.IMDB, 8.8)), Map.of());
        assertEquals(RatingResult.EMPTY, lookup()); assertEquals(1, mdbCalls.get()); assertEquals(0, omdbCalls.get());
    }
    @Test public void failedMdblistIsNonFatalAndStillAllowsOmdbFallback() throws Exception {
        failMdblist = true; omdb = new RatingResult(List.of(rating(RatingSource.IMDB, 8.8)), Map.of());
        assertEquals(omdb, lookup()); assertEquals(1, mdbCalls.get()); assertEquals(1, omdbCalls.get());
    }
    @Test public void missingForeignImdbIdentityDoesNotRepeatFailedBridge() throws Exception {
        identity = new Identity(Source.DOUBAN, MediaType.MOVIE, "2"); hint = ""; bridgedId = "";
        assertEquals(RatingResult.EMPTY, lookup()); assertEquals(1, bridgeCalls.get());
        assertEquals(0, mdbCalls.get()); assertEquals(0, omdbCalls.get());
    }
}
