package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.metadata.DetailMetadata.Availability;
import com.fongmi.android.tv.metadata.DetailMetadata.Candidate;
import com.fongmi.android.tv.metadata.DetailMetadata.Identity;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.Query;
import com.fongmi.android.tv.metadata.DetailMetadata.Resource;
import com.fongmi.android.tv.metadata.DetailMetadata.Source;
import com.fongmi.android.tv.metadata.MetadataFieldRules.*;

import org.junit.Test;

import java.io.IOException;
import java.time.Clock;
import java.util.EnumSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class MetadataRepositoryTest {
    private static final Resource ONE = new Resource("config-a", "movie", "1001");
    private static final Resource TWO = new Resource("config-b", "movie", "1001");
    private static final Query QUERY = new Query("Shared title", 2022, MediaType.TV, "zh-CN");
    private static final DetailMetadata RAW = metadata("Raw title", "Raw summary", "");
    private static final DetailMetadata TMDB = metadata("TMDB title", "", "TMDB cast");
    private final Fixture douban = new Fixture(Source.DOUBAN);
    private final Fixture bangumi = new Fixture(Source.BANGUMI);
    private final Fixture tmdb = new Fixture(Source.TMDB);
    private final EnumSet<Source> enabled = EnumSet.allOf(Source.class);
    private final MetadataRepository repository = new MetadataRepository(List.of(tmdb, douban, bangumi), new Bindings(), enabled::contains, Clock.systemUTC());

    @Test public void pinIsConfigScopedAndOnlySuppliesAvailableFields() {
        Identity pin = new Identity(Source.BANGUMI, MediaType.TV, "19");
        assertTrue(repository.pin(ONE, pin));
        assertEquals(pin, repository.pinned(ONE));
        assertNull(repository.pinned(TWO));
        DetailMetadata result = repository.resolve(ONE, QUERY, RAW, TMDB);
        assertEquals("BANGUMI title", result.title());
        assertEquals("BANGUMI summary", result.overview());
        assertEquals("TMDB cast", result.actors());
        assertEquals("TMDB title", repository.resolve(TWO, QUERY, RAW, TMDB).title());
        repository.clear(ONE);
        assertNull(repository.pinned(ONE));
        assertEquals("TMDB title", repository.resolve(ONE, QUERY, RAW, TMDB).title());
    }

    @Test public void fieldFallbackKeepsLegacyTmdbBeforeExternalThenRaw() {
        DetailMetadata result = repository.resolve(ONE, QUERY, RAW, TMDB);
        assertEquals("TMDB title", result.title());
        assertEquals("DOUBAN summary", result.overview());
        assertEquals("TMDB cast", result.actors());
        assertEquals("Raw summary", RAW.overview());
        assertEquals(0, tmdb.searches);
    }

    @Test public void noKeyDoesNotPreventOtherProvidersFromBeingSearched() throws Exception {
        tmdb.availability = Availability.NOT_CONFIGURED;
        assertEquals(Availability.NOT_CONFIGURED, repository.availability(ONE, Source.TMDB));
        assertTrue(repository.search(ONE, Source.TMDB, QUERY).isEmpty());
        assertEquals(0, tmdb.searches);
        assertEquals(1, repository.search(ONE, Source.DOUBAN, QUERY).size());
        assertEquals(1, repository.search(ONE, Source.BANGUMI, QUERY).size());
    }

    @Test public void ambiguousWrongYearWrongTypeAndDifferentSeasonNeverAutoAttach() {
        douban.candidates = List.of(douban.candidate("11", "Shared title", 2022, MediaType.TV),
                douban.candidate("12", "Shared title", 2022, MediaType.TV));
        bangumi.candidates = List.of(bangumi.candidate("21", "Shared title", 2016, MediaType.TV),
                bangumi.candidate("22", "Shared title", 2022, MediaType.MOVIE),
                bangumi.candidate("23", "Shared title Season 2", 2022, MediaType.TV));
        assertEquals(RAW, repository.resolve(ONE, QUERY, RAW, null));
        assertEquals(0, douban.details + bangumi.details);
    }

    @Test public void failedPinnedSourceFallsBackButRetainsTheChoice() {
        var pin = new Identity(Source.DOUBAN, MediaType.TV, "88");
        assertTrue(repository.pin(ONE, pin));
        douban.fail = true;
        assertEquals("BANGUMI title", repository.resolve(ONE, QUERY, RAW, null).title());
        assertEquals(pin, repository.pinned(ONE));
        assertEquals(0, douban.searches);
    }

    @Test public void disabledSourcesNeverReadNetworkOrEraseExistingEmbeddedData() {
        enabled.clear();
        assertEquals("TMDB title", repository.resolve(ONE, QUERY, RAW, TMDB).title());
        assertEquals(Availability.DISABLED, repository.availability(ONE, Source.DOUBAN));
        assertEquals(0, douban.searches + bangumi.searches + tmdb.searches);
        assertFalse(repository.pin(new Resource("", "movie", "1001"), new Identity(Source.DOUBAN, MediaType.TV, "88")));
    }

    @Test public void positiveCacheIsSharedAcrossConfigurationsButPartitionedByLanguage() throws Exception {
        repository.search(ONE, Source.BANGUMI, QUERY);
        repository.search(TWO, Source.BANGUMI, QUERY);
        assertEquals(1, bangumi.searches);
        repository.search(TWO, Source.BANGUMI, new Query(QUERY.title(), QUERY.year(), QUERY.type(), "en"));
        assertEquals(2, bangumi.searches);
    }

    @Test public void emptySearchDoesNotMaskProviderRecovery() throws Exception {
        List<Candidate> available = douban.candidates;
        douban.candidates = List.of();
        assertTrue(repository.search(ONE, Source.DOUBAN, QUERY).isEmpty());
        douban.candidates = available;
        assertEquals(available, repository.search(TWO, Source.DOUBAN, QUERY));
        assertEquals(2, douban.searches);
    }

    @Test public void automaticMatchRetriesDoubanAndBangumiWithYearRemovedFromTitle() {
        for (Source source : List.of(Source.DOUBAN, Source.BANGUMI)) {
            enabled.retainAll(EnumSet.of(source));
            Fixture fixture = source == Source.DOUBAN ? douban : bangumi;
            Candidate expected = fixture.candidate(source == Source.DOUBAN ? "41" : "42", "Shared title", 2022, MediaType.TV);
            fixture.candidatesByTitle.put("Shared title 2022", List.of());
            fixture.candidatesByTitle.put("Shared title", List.of(expected));

            DetailMetadata result = repository.resolve(ONE, new Query("Shared title 2022", 0, MediaType.TV, "zh-CN"), RAW, null);

            assertEquals("must retry " + source, source + " summary", result.overview());
            assertEquals(expected.identity(), fixture.loaded);
            assertEquals(List.of(new Query("Shared title 2022", 0, MediaType.TV, "zh-CN"), QUERY), fixture.queries);
            fixture.queries.clear();
            fixture.candidatesByTitle.clear();
            enabled.addAll(EnumSet.allOf(Source.class));
        }
    }

    @Test public void metadataFallbackMatchesOnlyCompleteDoubanMovieAliases() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        String name = "克里夫·布斯的惊险再冒险";
        String english = "The Further Mis-Adventures of Cliff Booth";
        Identity id = new Identity(Source.DOUBAN, MediaType.MOVIE, "37296243");
        for (Candidate film : List.of(new Candidate(id, name, 2026, "", english, "", null),
                new Candidate(id, name + " " + english, 2026, ""))) {
            douban.candidates = List.of(film);
            for (String title : List.of(name, english, name + " " + english)) {
                repository.clearCache();
                Query query = new Query(title, 2026, MediaType.MOVIE, "zh-CN");
                assertEquals(title, "DOUBAN summary", repository.resolve(ONE, query, RAW, null).overview());
            }
        }
    }

    @Test public void metadataFallbackRejectsAliasAmbiguityPartialNamesConflictingYearsAndSeasons() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        Candidate a = douban.candidate("11", "同名电影 Shared Film", 2026, MediaType.MOVIE);
        Candidate b = douban.candidate("12", "另一部 Shared Film", 2026, MediaType.MOVIE);
        douban.candidates = List.of(a, b, douban.candidate("13", "牧神记 年番3", 2026, MediaType.TV),
                douban.candidate("14", "同名电视剧 Season 2", 2026, MediaType.TV));
        for (String bad : List.of("Shared Film", "同名电影 Other Film", "Shared", "牧神记", "同名电视剧"))
            assertEquals(RAW, repository.resolve(ONE, new Query(bad, 2026, MediaType.UNKNOWN, "zh-CN"), RAW, null));
        assertEquals(RAW, repository.resolve(ONE, new Query("同名电影", 2025, MediaType.MOVIE, "zh-CN"), RAW, null));
        assertEquals(RAW, repository.resolve(ONE, new Query("同名电影", 2026, MediaType.TV, "zh-CN"), RAW, null));
        assertEquals(0, douban.details);
    }

    @Test public void metadataFallbackUnderstandsCopiedDoubanYearWithoutTreatingTheDirectionMarkAsPartOfTheName() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        String combined = "克里夫·布斯的惊险再冒险 The Further Mis-Adventures of Cliff Booth";
        Query pasted = new Query(combined + "\u200e (2026)", 0, MediaType.MOVIE, "zh-CN");
        douban.candidates = List.of(douban.candidate("37296243", combined, 2026, MediaType.MOVIE));
        DetailMetadata result = repository.resolve(ONE, pasted, RAW, null);
        assertEquals("DOUBAN summary", result.overview());
        assertEquals(1, douban.searches);
    }

    @Test public void metadataFallbackNeverTreatsCardDescriptionsOrEditionMarkersAsMovieAliases() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        Identity id = new Identity(Source.DOUBAN, MediaType.MOVIE, "123");
        douban.candidates = List.of(new Candidate(id, "示例", 2026, "", "USA / Drama", "", null),
                douban.candidate("456", "示例电影 Season 2", 2026, MediaType.MOVIE));
        for (String title : List.of("USA / Drama", "示例电影", "Season 2")) {
            assertEquals(title, RAW, repository.resolve(ONE, new Query(title, 2026, MediaType.MOVIE, "zh-CN"), RAW, null));
        }
        assertEquals(0, douban.details);
    }

    @Test public void automaticMatchDoesNotSearchWithoutYear() {
        assertEquals(RAW, repository.resolve(ONE, new Query("Shared title", 0, MediaType.TV, "zh-CN"), RAW, null));
        assertEquals(0, douban.searches + bangumi.searches);
    }

    @Test public void automaticMatchNeverSelectsAmbiguousSplitMatches() {
        enabled.remove(Source.BANGUMI);
        Candidate first = douban.candidate("91", "Shared title", 2022, MediaType.TV);
        Candidate second = douban.candidate("92", "Shared title", 2022, MediaType.TV);
        douban.candidatesByTitle.put("Shared title 2022", List.of());
        douban.candidatesByTitle.put("Shared title", List.of(first, second));
        assertEquals(RAW, repository.resolve(ONE, new Query("Shared title 2022", 0, MediaType.TV, "zh-CN"), RAW, null));
        assertEquals(List.of(new Query("Shared title 2022", 0, MediaType.TV, "zh-CN"), QUERY), douban.queries);
        assertEquals(0, douban.details);
    }

    @Test public void bracketedYearRetryPreservesQueryAndUsesStrictEmbeddedYear() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        for (String title : List.of("Shared title (2022)", "Shared title（2022）", "Shared title[2022]", "Shared title【2022】")) {
            repository.clearCache();
            douban.queries.clear();
            douban.candidatesByTitle.put(title, List.of());
            assertEquals("DOUBAN summary", repository.resolve(ONE, new Query(title, 0, MediaType.TV, "zh-CN"), RAW, null).overview());
            assertEquals(List.of(new Query(title, 0, MediaType.TV, "zh-CN"), QUERY), douban.queries);
        }
    }

    @Test public void originalTitleSuccessOrAmbiguityDoesNotRetry() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        Query query = new Query("Shared title 2022", 2022, MediaType.TV, "zh-CN");
        Candidate first = douban.candidate("91", query.title(), 2022, MediaType.TV);
        douban.candidatesByTitle.put(query.title(), List.of(first, first));
        assertEquals("DOUBAN summary", repository.resolve(ONE, query, RAW, null).overview());
        assertEquals(List.of(query), douban.queries);
        assertEquals(first.identity(), douban.loaded);
        repository.clearCache();
        douban.queries.clear();
        douban.candidatesByTitle.put(query.title(), List.of(first, douban.candidate("92", query.title(), 2022, MediaType.TV)));
        assertEquals(RAW, repository.resolve(ONE, query, RAW, null));
        assertEquals(List.of(query), douban.queries);
        assertEquals(1, douban.details);
    }

    @Test public void numericConflictingAndMultipleYearsNeverExpandOrGuess() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        douban.candidates = List.of();
        for (Query query : List.of(new Query("2022", 0, MediaType.TV, "zh-CN"),
                new Query("1917", 2022, MediaType.TV, "zh-CN"),
                new Query("Shared title 2022", 2021, MediaType.TV, "zh-CN"),
                new Query("Shared title 2021 2022", 2022, MediaType.TV, "zh-CN"),
                new Query("Shared title (2021) [2022]", 0, MediaType.TV, "zh-CN"),
                new Query("Shared title2022", 0, MediaType.TV, "zh-CN"),
                new Query("Shared title (2022]", 0, MediaType.TV, "zh-CN"))) {
            repository.clearCache();
            douban.queries.clear();
            assertEquals(RAW, repository.resolve(ONE, query, RAW, null));
            assertTrue("never broaden " + query, douban.queries.size() <= 1);
            if (!douban.queries.isEmpty()) assertEquals(query, douban.queries.get(0));
        }
        assertEquals(0, douban.details);
    }

    @Test public void splitResultsKeepStrictSourceTypeTitleAndYear() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        Query query = new Query("Shared title 2022", 0, MediaType.MOVIE, "zh-CN");
        for (Candidate invalid : List.of(douban.candidate("91", "Shared title", 2021, MediaType.MOVIE),
                douban.candidate("91", "Shared title", 0, MediaType.MOVIE),
                douban.candidate("91", "Shared title Season 2", 2022, MediaType.MOVIE),
                douban.candidate("91", "Shared title", 2022, MediaType.TV),
                bangumi.candidate("91", "Shared title", 2022, MediaType.MOVIE))) {
            repository.clearCache();
            douban.queries.clear();
            douban.candidatesByTitle.put(query.title(), List.of());
            douban.candidatesByTitle.put("Shared title", List.of(invalid));
            assertEquals(RAW, repository.resolve(ONE, query, RAW, null));
            assertEquals(2, douban.queries.size());
        }
        assertEquals(0, douban.details);
    }

    @Test public void photoEntryRetriesButManualSearchRemainsSingleQuery() throws Exception {
        Query query = new Query("Shared title 2022", 0, MediaType.TV, "zh-CN");
        douban.candidatesByTitle.put(query.title(), List.of());
        assertTrue(repository.search(ONE, Source.DOUBAN, query).isEmpty());
        assertEquals(List.of(query), douban.queries);
        douban.queries.clear();
        assertEquals(List.of("https://img.example/douban.jpg"), repository.resolvePhotos(ONE, query, null));
        assertEquals(List.of(query, QUERY), douban.queries);
        assertEquals(douban.candidates.get(0).identity(), douban.photoIdentity);
        assertEquals(0, tmdb.searches + bangumi.searches + douban.details);
    }

    @Test public void originalFailureRetriesOnlyOnceAndStopsAfterInterrupt() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        Query query = new Query("Shared title 2022", 0, MediaType.TV, "zh-CN");
        douban.candidates = List.of();
        assertEquals(RAW, repository.resolve(ONE, query, RAW, null));
        assertEquals(List.of(query, QUERY), douban.queries);
        douban.queries.clear();
        douban.afterSearch = () -> Thread.currentThread().interrupt();
        try {
            assertEquals(RAW, repository.resolve(ONE, query, RAW, null));
            assertTrue(Thread.currentThread().isInterrupted());
            assertEquals(List.of(query), douban.queries);
        } finally { Thread.interrupted(); }
        douban.afterSearch = () -> {};
        douban.searchFailure = new InterruptedException("stop");
        douban.queries.clear();
        try {
            assertEquals(RAW, repository.resolve(ONE, query, RAW, null));
            assertTrue(Thread.currentThread().isInterrupted());
            assertEquals(List.of(query), douban.queries);
        } finally { Thread.interrupted(); }
    }

    @Test public void matchingRetryCannotBypassPinOrFieldPolicy() {
        enabled.retainAll(EnumSet.of(Source.DOUBAN));
        Query query = new Query("Shared title 2022", 0, MediaType.TV, "zh-CN");
        Identity pin = new Identity(Source.DOUBAN, MediaType.TV, "88");
        assertTrue(repository.pin(ONE, pin));
        assertEquals("DOUBAN summary", repository.resolve(ONE, query, RAW, null).overview());
        assertEquals(0, douban.searches);
        repository.clear(ONE);
        MetadataFieldRules sourceOnly = MetadataFieldRules.defaults();
        for (Field field : Field.values()) sourceOnly = sourceOnly.withRule(field, new Rule(Mode.PRIORITY, List.of(Origin.SOURCE)));
        final MetadataFieldRules policy = sourceOnly;
        MetadataRepository restricted = new MetadataRepository(List.of(douban), new Bindings(), enabled::contains, Clock.systemUTC(), () -> policy);
        assertEquals(RAW, restricted.resolve(ONE, query, RAW, null));
        assertEquals(0, douban.searches);
    }

    @Test public void photosUseOnlyCurrentPinnedTitleForEmbeddedYearRetry() {
        Identity pin = new Identity(Source.BANGUMI, MediaType.TV, "88");
        bangumi.metadata = new DetailMetadata("Chosen show【2022】", "", "", "", 0, "", "", "", "", null);
        assertTrue(repository.pin(ONE, pin));
        Query raw = new Query("Untrusted raw 2020", 0, MediaType.TV, "zh-CN");
        assertTrue(repository.resolvePhotos(ONE, raw, null).isEmpty());
        assertEquals(0, douban.searches);
        repository.resolve(ONE, raw, RAW, null);
        douban.queries.clear();
        douban.candidatesByTitle.put("Chosen show【2022】", List.of());
        douban.candidatesByTitle.put("Chosen show", List.of(douban.candidate("41", "Chosen show", 2022, MediaType.TV)));
        assertEquals(List.of("https://img.example/douban.jpg"), repository.resolvePhotos(ONE, raw, null));
        assertEquals(List.of(new Query("Chosen show【2022】", 0, MediaType.TV, "zh-CN"),
                new Query("Chosen show", 2022, MediaType.TV, "zh-CN")), douban.queries);
        assertEquals(pin, repository.pinned(ONE));
    }

    private static DetailMetadata metadata(String title, String overview, String actors) {
        return new DetailMetadata(title, overview, "", "", 0, "", "", actors, "", null);
    }

    private static final class Bindings implements MetadataRepository.Bindings {
        private final Map<Resource, Identity> values = new HashMap<>();
        @Override public Identity get(Resource resource) { return values.get(resource); }
        @Override public void put(Resource resource, Identity identity) { values.put(resource, identity); }
        @Override public void clear(Resource resource) { values.remove(resource); }
    }

    private static final class Fixture implements MetadataProvider {
        private final Source source;
        private List<Candidate> candidates;
        private Availability availability = Availability.AVAILABLE;
        private int searches;
        private int details;
        private boolean fail;
        private final Map<String, List<Candidate>> candidatesByTitle = new HashMap<>();
        private final List<Query> queries = new ArrayList<>();
        private Identity loaded, photoIdentity;
        private Runnable afterSearch = () -> {};
        private Exception searchFailure;
        private DetailMetadata metadata;

        Fixture(Source source) {
            this.source = source;
            candidates = List.of(candidate("1", QUERY.title(), QUERY.year(), QUERY.type()));
        }

        Candidate candidate(String id, String title, int year, MediaType type) {
            return new Candidate(new Identity(source, type, id), title, year, "");
        }
        @Override public Source source() { return source; }
        @Override public Availability availability(Resource resource) { return availability; }
        @Override public List<Candidate> search(Resource resource, Query query) throws Exception {
            searches++;
            queries.add(query);
            afterSearch.run();
            if (searchFailure != null) throw searchFailure;
            return candidatesByTitle.getOrDefault(query.title(), candidates);
        }
        @Override public DetailMetadata detail(Resource resource, Identity identity, String language) throws IOException {
            details++;
            loaded = identity;
            if (fail) throw new IOException();
            return metadata == null ? metadata(source + " title", source + " summary", "") : metadata;
        }
        @Override public List<String> photos(Resource resource, Identity identity, String language) {
            photoIdentity = identity;
            return List.of("https://img.example/" + source.name().toLowerCase() + ".jpg");
        }
    }
}
