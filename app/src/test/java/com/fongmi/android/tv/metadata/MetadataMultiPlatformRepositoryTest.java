package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.metadata.DetailMetadata.*;
import com.fongmi.android.tv.metadata.MetadataFieldRules.*;
import org.junit.Test;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class MetadataMultiPlatformRepositoryTest {
    private final Resource resource = new Resource("cfg", "site", "1");
    private final Query query = new Query("Movie", 2023, MediaType.MOVIE, "en");
    private final Identity tmdb = new Identity(Source.TMDB, MediaType.MOVIE, "1");
    private final Identity douban = new Identity(Source.DOUBAN, MediaType.MOVIE, "2");
    private MetadataFieldRules rules = MetadataFieldRules.defaults();
    private final Map<Resource, Identity> pins = new HashMap<>();
    private final Set<Source> disabled = EnumSet.noneOf(Source.class);
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicInteger revision = new AtomicInteger();
    private Identity selectedIdentity;
    private String selectedHint;
    private Set<RatingSource> selectedSources;
    private Availability tmdbAvailability = Availability.AVAILABLE;
    private RatingResult platforms = RatingResult.EMPTY;
    private Runnable onLookup = () -> {};

    private MetadataProvider provider(Source source) {
        return new MetadataProvider() {
            public Source source() { return source; }
            public Availability availability(Resource resource) {
                return source == Source.TMDB ? tmdbAvailability : Availability.AVAILABLE;
            }
            public List<Candidate> search(Resource r, Query q) {
                return List.of(new Candidate(source == Source.TMDB ? tmdb : douban, q.title(), q.year(), ""));
            }
            public DetailMetadata detail(Resource r, Identity id, String language) { return metadata(new Rating(source, 7, 10)); }
        };
    }

    private MetadataRepository repository() throws Exception {
        var repo = new MetadataRepository(List.of(provider(Source.TMDB), provider(Source.DOUBAN)),
                new MetadataRepository.Bindings() {
                    public Identity get(Resource r) { return pins.get(r); }
                    public void put(Resource r, Identity i) { pins.put(r, i); }
                    public void clear(Resource r) { pins.remove(r); }
                }, source -> !disabled.contains(source), Clock.systemUTC(), () -> rules, revision::get);
        return repo.withPlatformRatings((id, language, hint, enabled) -> {
            calls.incrementAndGet(); selectedIdentity = id; selectedHint = hint;
            selectedSources = enabled; onLookup.run(); return platforms;
        });
    }

    private DetailMetadata metadata(Rating... ratings) {
        return new DetailMetadata("Movie", "", "", "", 2023, "", "", "", "", null, List.of(ratings));
    }
    private void ratingRule(Mode mode, Origin... origins) { rules = rules.withRule(Field.RATING, new Rule(mode, List.of(origins))); }
    private DetailMetadata resolve(MetadataRepository repo) {
        return repo.resolve(resource, query, DetailMetadata.EMPTY, metadata(new Rating(RatingSource.TMDB, 7, 10)), tmdb, "tt1234567");
    }

    @Test public void workFieldRequestsPlatformEvenWhenRatingsAreOff() throws Exception {
        ratingRule(Mode.AGGREGATE);
        rules = rules.withRule(Field.OVERVIEW, new Rule(Mode.PRIORITY, List.of(Origin.MDBLIST)));
        var repository = repository().withMdblistDetails((id, language, hint) -> {
            assertEquals(tmdb, id);
            return new DetailMetadata("", "MDBList synopsis", "", "", 0, "", "", "", "",
                    new Rating(RatingSource.MDBLIST, 8, 10));
        });
        DetailMetadata result = resolve(repository);
        assertEquals("MDBList synopsis", result.overview());
        assertEquals(0, calls.get());
        assertTrue(result.ratings().isEmpty());
    }

    @Test public void workResponseDoesNotSurvivePolicyChange() throws Exception {
        rules = rules.withRule(Field.OVERVIEW, new Rule(Mode.PRIORITY, List.of(Origin.MDBLIST)));
        var repository = repository().withMdblistDetails((id, language, hint) -> {
            revision.incrementAndGet();
            return new DetailMetadata("", "Stale synopsis", "", "", 0, "", "", "", "", null);
        });
        assertEquals("", resolve(repository).overview());
    }

    @Test public void workUsesTrustedTmdbIdWithoutTmdbCredentialsButRespectsDisabledSites() throws Exception {
        ratingRule(Mode.AGGREGATE);
        rules = rules.withRule(Field.OVERVIEW, new Rule(Mode.PRIORITY, List.of(Origin.MDBLIST)));
        var repository = repository().withMdblistDetails((id, language, hint) -> {
            assertEquals(tmdb, id);
            return new DetailMetadata("", "From MDBList", "", "", 0, "", "", "", "", null);
        });
        tmdbAvailability = Availability.NOT_CONFIGURED;
        assertEquals("From MDBList", resolve(repository).overview());
        tmdbAvailability = Availability.SITE_DISABLED;
        assertEquals("", resolve(repository).overview());
    }

    @Test public void aggregateUsesSingleLookupAndPreservesUserOrderAndLinks() throws Exception {
        ratingRule(Mode.AGGREGATE, Origin.LETTERBOXD, Origin.IMDB, Origin.TMDB, Origin.ROTTEN_TOMATOES);
        platforms = new RatingResult(List.of(new Rating(RatingSource.IMDB, 8.8, 10),
                new Rating(RatingSource.LETTERBOXD, 4.1, 5), new Rating(RatingSource.ROTTEN_TOMATOES, 91, 100)),
                Map.of(RatingSource.MY_ANIME_LIST, "https://myanimelist.net/anime/1/"));
        DetailMetadata result = resolve(repository());
        assertEquals(List.of(RatingSource.LETTERBOXD, RatingSource.IMDB, RatingSource.TMDB, RatingSource.ROTTEN_TOMATOES),
                result.ratings().stream().map(Rating::source).toList());
        assertEquals(1, calls.get()); assertEquals(tmdb, selectedIdentity); assertEquals("tt1234567", selectedHint);
        assertEquals(Set.of(RatingSource.LETTERBOXD, RatingSource.IMDB, RatingSource.TMDB, RatingSource.ROTTEN_TOMATOES), selectedSources);
        assertEquals(platforms.links(), result.ratingLinks());
    }

    @Test public void disabledPlatformNeverReappearsFromAggregateResponseOrExplicitPin() throws Exception {
        ratingRule(Mode.AGGREGATE, Origin.MY_ANIME_LIST, Origin.LETTERBOXD); pins.put(resource, tmdb);
        platforms = new RatingResult(List.of(new Rating(RatingSource.IMDB, 8.8, 10, 100L, ""),
                new Rating(RatingSource.MY_ANIME_LIST, 8.6, 10), new Rating(RatingSource.LETTERBOXD, 4.2, 5)), Map.of());
        var result = resolve(repository());
        assertEquals(List.of(RatingSource.MY_ANIME_LIST, RatingSource.LETTERBOXD), result.ratings().stream().map(Rating::source).toList());
        assertFalse(selectedSources.contains(RatingSource.IMDB)); assertEquals(1, calls.get());
    }

    @Test public void priorityPicksFirstEnabledAvailablePlatformWithoutDuplicates() throws Exception {
        ratingRule(Mode.PRIORITY, Origin.IMDB, Origin.MY_ANIME_LIST, Origin.LETTERBOXD);
        platforms = new RatingResult(List.of(new Rating(RatingSource.LETTERBOXD, 4.2, 5),
                new Rating(RatingSource.MY_ANIME_LIST, 8.6, 10)), Map.of());
        assertEquals(List.of(new Rating(RatingSource.MY_ANIME_LIST, 8.6, 10)), resolve(repository()).ratings());
        assertEquals(1, calls.get());
    }

    @Test public void explicitForeignIdentityDoesNotReuseOldTmdbImdbHint() throws Exception {
        ratingRule(Mode.AGGREGATE, Origin.MY_ANIME_LIST); pins.put(resource, douban);
        platforms = new RatingResult(List.of(new Rating(RatingSource.MY_ANIME_LIST, 8.6, 10)), Map.of());
        resolve(repository()); assertEquals(douban, selectedIdentity); assertEquals("", selectedHint);
    }

    @Test public void emptyRuleAndUnavailableProvidersDoNotCallAggregateResolver() throws Exception {
        // An unavailable explicit binding must not borrow a stale native TMDB identity.
        pins.put(resource, douban); disabled.add(Source.DOUBAN);
        ratingRule(Mode.AGGREGATE, Origin.MDBLIST);
        assertTrue(resolve(repository()).ratings().isEmpty()); assertEquals(0, calls.get());
        pins.clear(); disabled.clear();
        ratingRule(Mode.AGGREGATE); assertTrue(resolve(repository()).ratings().isEmpty()); assertEquals(0, calls.get());
        ratingRule(Mode.AGGREGATE, Origin.MDBLIST); disabled.addAll(List.of(Source.TMDB, Source.DOUBAN));
        assertTrue(resolve(repository()).ratings().isEmpty()); assertEquals(0, calls.get());
    }

    @Test public void policyChangeDuringLookupDropsScoresAndLinks() throws Exception {
        ratingRule(Mode.AGGREGATE, Origin.MDBLIST);
        platforms = new RatingResult(List.of(new Rating(RatingSource.MDBLIST, 8.8, 10)),
                Map.of(RatingSource.MDBLIST, "https://mdblist.com/movie/tt1234567"));
        onLookup = revision::incrementAndGet;
        DetailMetadata result = resolve(repository()); assertTrue(result.ratings().isEmpty()); assertTrue(result.ratingLinks().isEmpty());
    }
}
