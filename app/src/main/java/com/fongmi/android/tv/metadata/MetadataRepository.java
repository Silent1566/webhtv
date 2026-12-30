package com.fongmi.android.tv.metadata;

import com.fongmi.android.tv.metadata.DetailMetadata.Availability;
import com.fongmi.android.tv.metadata.DetailMetadata.Candidate;
import com.fongmi.android.tv.metadata.DetailMetadata.Identity;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.Query;
import com.fongmi.android.tv.metadata.DetailMetadata.Resource;
import com.fongmi.android.tv.metadata.DetailMetadata.Source;
import com.fongmi.android.tv.metadata.DetailMetadata.Rating;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingResult;
import com.fongmi.android.tv.metadata.MetadataFieldRules.*;
import com.fongmi.android.tv.metadata.provider.DoubanMetadataProvider;
import java.util.ArrayList;
import java.util.function.Supplier;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Objects;
import com.fongmi.android.tv.metadata.MetadataComments.Kind;
import com.fongmi.android.tv.metadata.MetadataComments.Page;
import java.util.function.Predicate;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;
import java.util.regex.Matcher;

public final class MetadataRepository {
    private static final long SEARCH_TTL = Duration.ofHours(1).toMillis();
    private static final long DETAIL_TTL = Duration.ofDays(1).toMillis();
    private static final int CACHE_CAP = 128;
    private static final int MAX_RESULTS = 30;
    private static final Pattern SPACING = Pattern.compile("[\\p{Z}\\s]+");
    private static final Pattern YEAR_TOKEN = Pattern.compile("(?<![0-9])[0-9]{4}(?![0-9])");
    private static final Pattern BILINGUAL_MOVIE = Pattern.compile(
            "^([\\u3400-\\u9fff][^A-Za-z/]*?)\\s+([A-Za-z][A-Za-z0-9 .,:!?&'’()\\-]*)$");
    private static final Pattern SEASON_LABEL = Pattern.compile("(?i)^(?:season\\s*\\d+|s\\d+(?:e\\d+)?)(?:\\b.*)?$");
    private static final Pattern TRAILING_YEAR = Pattern.compile(
            "^(.*?)(?:[\\p{Z}\\s]+([0-9]{4})|\\(([0-9]{4})\\)|\\[([0-9]{4})\\]|【([0-9]{4})】)$");
    private final Supplier<MetadataFieldRules> fieldRules;
    private final LongSupplier policyRevision;

    public interface ImdbRatings {
        Rating resolve(Identity identity, String language, String trustedImdbId);
    }
    private ImdbRatings imdbRatings = (identity, language, id) -> null;
    public interface PlatformRatings {
        RatingResult resolve(Identity identity, String language, String trustedImdbId, Set<RatingSource> enabled);
    }
    private PlatformRatings platformRatings;
    interface WorkDetails {
        DetailMetadata resolve(Identity identity, String language, String trustedImdbId);
    }
    private WorkDetails mdblistDetails;

    public interface Bindings {
        Identity get(Resource resource);
        void put(Resource resource, Identity identity);
        void clear(Resource resource);
    }

    private final Map<Source, MetadataProvider> providers = new EnumMap<>(Source.class);
    private final Bindings bindings;
    private final Predicate<Source> enabled;
    private final Clock clock;
    private final Map<SearchKey, Cached<List<Candidate>>> searches = new LinkedHashMap<>(16, .75f, true);
    private final Map<DetailKey, Cached<DetailMetadata>> details = new LinkedHashMap<>(16, .75f, true);
    private final Map<DetailKey, Cached<List<String>>> photoCache = new LinkedHashMap<>(16, .75f, true);
    private final Map<PinnedKey, Cached<DetailMetadata>> selectedSnapshots = new LinkedHashMap<>(16, .75f, true);

    private final Map<CommentsMatchKey, Cached<Identity>> commentsMatches = new LinkedHashMap<>(16, .75f, true);
    private final Map<Resource, Cached<CommentsScope>> commentsScopes = new LinkedHashMap<>(16, .75f, true);
    private final Map<CommentsKey, Cached<Page>> commentsCache = new LinkedHashMap<>(16, .75f, true);
    private final Map<Resource, Cached<Long>> commentsRequests = new LinkedHashMap<>(16, .75f, true);
    private long commentsRequest;
    private long commentsGeneration;
    private final Map<Resource, PeopleState> peopleScopes = new LinkedHashMap<>();
    private long peopleToken;
    private long peopleGeneration;

    public MetadataRepository(List<MetadataProvider> providers, Bindings bindings, Predicate<Source> enabled, Clock clock) {
        this(providers, bindings, enabled, clock, MetadataFieldRules::defaults);
    }

    public MetadataRepository(List<MetadataProvider> providers, Bindings bindings, Predicate<Source> enabled,
                              Clock clock, Supplier<MetadataFieldRules> rules) {
        this(providers, bindings, enabled, clock, rules, () -> 0);
    }

    public MetadataRepository(List<MetadataProvider> providers, Bindings bindings, Predicate<Source> enabled,
                              Clock clock, Supplier<MetadataFieldRules> rules, LongSupplier revision) {
        for (MetadataProvider provider : providers) this.providers.put(provider.source(), provider);
        this.bindings = bindings;
        this.enabled = enabled;
        this.clock = clock;
        this.fieldRules = rules;
        this.policyRevision = revision;
    }

    public MetadataRepository withImdbRatings(ImdbRatings ratings) { this.imdbRatings = ratings; return this; }
    public MetadataRepository withPlatformRatings(PlatformRatings ratings) { this.platformRatings = ratings; return this; }
    MetadataRepository withMdblistDetails(WorkDetails details) { this.mdblistDetails = details; return this; }

    public Availability availability(Resource resource, Source source) {
        MetadataProvider provider = providers.get(source);
        if (!valid(resource) || provider == null || !enabled.test(source)) return Availability.DISABLED;
        return provider.availability(resource);
    }

    public List<Candidate> search(Resource resource, Source source, Query query) throws Exception {
        if (query.title().isEmpty() || stopped() || availability(resource, source) != Availability.AVAILABLE) return List.of();
        SearchKey key = new SearchKey(source, query);
        boolean cacheable = source != Source.TMDB;
        List<Candidate> cached = cacheable ? getFresh(searches, key, SEARCH_TTL) : null;
        if (cached != null) return cached;
        List<Candidate> loaded = providers.get(source).search(resource, query);
        if (stopped() || availability(resource, source) != Availability.AVAILABLE || loaded == null) return List.of();
        Map<Identity, Candidate> distinct = new LinkedHashMap<>();
        for (Candidate candidate : loaded) {
            if (candidate == null || candidate.identity().source() != source || candidate.title().isEmpty()) continue;
            distinct.putIfAbsent(candidate.identity(), candidate);
            if (distinct.size() >= MAX_RESULTS) break;
        }
        List<Candidate> result = List.copyOf(distinct.values());
        if (cacheable && !result.isEmpty()) remember(searches, key, result);
        return result;
    }

    public Identity pinned(Resource resource) {
        return valid(resource) ? bindings.get(resource) : null;
    }

    public synchronized boolean pin(Resource resource, Identity identity) {
        if (identity == null || availability(resource, identity.source()) != Availability.AVAILABLE) return false;
        if (!identity.equals(pinned(resource))) {
            CommentsScope scope = getFresh(commentsScopes, resource, SEARCH_TTL);
            CommentsMatchKey proof = scope == null ? null
                    : commentsMatchKey(resource, scope.query(), identity, scope.policy(), scope.revision());
            if (scope != null && commentsCurrent(resource, scope) && scope.identity().equals(knownCommentsIdentity(identity, proof))) {
                Cached<CommentsScope> cached = commentsScopes.get(resource);
                commentsScopes.put(resource, new Cached<>(scope.confirmed(identity, proof), cached.time()));
            } else {
                commentsRequests.remove(resource);
                commentsScopes.remove(resource);
            }
        }
        peopleScopes.remove(resource);
        bindings.put(resource, identity);
        return true;
    }

    public synchronized void clear(Resource resource) {
        if (!valid(resource)) return;
        commentsRequests.remove(resource);
        commentsScopes.remove(resource);
        peopleScopes.remove(resource);
        bindings.clear(resource);
    }

    public DetailMetadata resolve(Resource resource, Query query, DetailMetadata raw, DetailMetadata tmdb) {
        return resolve(resource, query, raw, tmdb, null, "");
    }

    public DetailMetadata resolve(Resource resource, Query query, DetailMetadata raw, DetailMetadata tmdb, Identity tmdbIdentity, String trustedImdbId) {
        MetadataFieldRules rules = fieldRules.get();
        if (rules == null) rules = MetadataFieldRules.defaults();
        final DetailMetadata baseline = raw == null ? DetailMetadata.EMPTY : raw;
        long revision = policyRevision.getAsLong();
        Identity pin = pinned(resource);
        if (pin != null) {
            synchronized (this) {
                selectedSnapshots.remove(new PinnedKey(resource, pin));
                PeopleState people = peopleScopes.get(resource);
                if (people != null && people.source != pin.source()) peopleScopes.remove(resource);
            }
        }
        Map<Source, Identity> identities = new EnumMap<>(Source.class);
        if (pin != null && availability(resource, pin.source()) == Availability.AVAILABLE) identities.put(pin.source(), pin);
        if (tmdbIdentity != null && availability(resource, Source.TMDB) == Availability.AVAILABLE) identities.putIfAbsent(Source.TMDB, tmdbIdentity);
        Map<Origin, DetailMetadata> loaded = new EnumMap<>(Origin.class);
        loaded.put(Origin.SOURCE, baseline);
        java.util.function.Function<Origin, DetailMetadata> nativeSnapshot = origin -> {
            if (loaded.containsKey(origin)) return loaded.get(origin);
            if (isPlatformRating(origin)) return null;
            Source source = Source.valueOf(origin.name());
            DetailMetadata value = null;
            if (pin != null && pin.source() == source) {
                value = load(resource, pin, query.language());
                if (value != null && !stopped()) rememberSelectedSnapshot(resource, pin, value);
            } else if (source != Source.TMDB && !stopped()) {
                Identity match = autoMatch(resource, source, query);
                if (match != null) { identities.put(source, match); value = load(resource, match, query.language()); }
            }
            if (source == Source.TMDB && (pin == null || pin.source() != Source.TMDB)) value = tmdb;
            loaded.put(origin, value);
            return value;
        };
        java.util.function.Function<Origin, DetailMetadata> snapshot = origin -> {
            if (origin != Origin.MDBLIST) return nativeSnapshot.apply(origin);
            if (!loaded.containsKey(origin)) {
                DetailMetadata value = null;
                if (mdblistDetails != null && !stopped() && revision == policyRevision.getAsLong()
                        && (pin == null || availability(resource, pin.source()) == Availability.AVAILABLE)) {
                    Availability tmdbAvailability = availability(resource, Source.TMDB);
                    boolean canReuseTmdb = tmdbAvailability == Availability.AVAILABLE || tmdbAvailability == Availability.NOT_CONFIGURED;
                    Identity identity = pin != null ? pin : canReuseTmdb ? tmdbIdentity : null;
                    String hint = canReuseTmdb
                            && (pin == null || pin.equals(tmdbIdentity)) ? trustedImdbId : "";
                    if (identity == null && DetailMetadata.text(hint).isEmpty()) {
                        identity = identities.get(Source.DOUBAN);
                        if (identity == null) identity = identities.get(Source.BANGUMI);
                    }
                    if (identity != null || !DetailMetadata.text(hint).isEmpty())
                        value = mdblistDetails.resolve(identity, query.language(), hint);
                }
                loaded.put(origin, value);
            }
            return loaded.get(origin);
        };
        Map<Field, String> values = new EnumMap<>(Field.class);
        for (Field field : Field.values()) {
            if (field == Field.RATING || field == Field.PHOTOS || field == Field.COMMENTS || field == Field.PEOPLE || field == Field.VIDEOS) continue;
            String value = "";
            Rule rule = rules.rule(field);
            List<Origin> order = field == Field.BACKDROP && pin != null && pin.source() == Source.DOUBAN
                    && !rule.order().contains(Origin.DOUBAN) ? rule.order() : effectiveOrder(rule, pin);
            for (Origin origin : order) {
                if (stopped()) break;
                DetailMetadata selected = snapshot.apply(origin);
                value = fieldValue(selected, field);
                if (value.isEmpty() && field == Field.BACKDROP && origin == Origin.DOUBAN && selected != null
                        && identities.get(Source.DOUBAN) != null && providers.get(Source.DOUBAN) instanceof DoubanMetadataProvider douban) {
                    value = douban.backdrop(resource, identities.get(Source.DOUBAN), query.language());
                }
                if (!value.isEmpty()) break;
            }
            values.put(field, value.isEmpty() ? fieldValue(baseline, field) : value);
        }
        Map<DetailMetadata.RatingSource, Rating> ratings = new LinkedHashMap<>();
        Rule ratingRule = rules.rule(Field.RATING);
        List<Origin> ratingOrder = effectiveOrder(ratingRule, pin).stream().filter(ratingRule.order()::contains).toList();
        Set<RatingSource> enabledRatings = new java.util.HashSet<>();
        for (Origin origin : ratingRule.order()) if (origin != Origin.SOURCE)
            enabledRatings.add(RatingSource.valueOf(origin.name()));
        RatingResult platformResult = null;
        for (Origin origin : ratingOrder) {
            if (stopped()) break;
            if (isPlatformRating(origin) && platformRatings != null) {
                if (platformResult == null) platformResult = resolvePlatformRatings(resource, query, pin, tmdbIdentity,
                        trustedImdbId, identities, snapshot, enabledRatings, revision);
                RatingSource source = RatingSource.valueOf(origin.name());
                for (Rating rating : platformResult.ratings()) if (rating.source() == source)
                    ratings.putIfAbsent(source, rating);
                if (ratingRule.mode() == Mode.PRIORITY && !ratings.isEmpty()) break;
                continue;
            }
            if (isPlatformRating(origin) && origin != Origin.IMDB) continue;
            if (origin == Origin.IMDB) {
                List<Source> candidates = new ArrayList<>();
                if (pin != null) candidates.add(pin.source());
                for (Source source : Source.values()) if (!candidates.contains(source)) candidates.add(source);
                if (trustedImdbId != null && trustedImdbId.matches("tt[0-9]{7,10}")
                        && (pin == null || pin.equals(tmdbIdentity))
                        && availability(resource, Source.TMDB) == Availability.AVAILABLE) {
                    Rating rating = imdbRatings.resolve(identities.get(Source.TMDB), query.language(), trustedImdbId);
                    if (rating != null) ratings.putIfAbsent(rating.source(), rating);
                }
                for (Source source : candidates) {
                    if (ratings.containsKey(DetailMetadata.RatingSource.IMDB)) break;
                    if (availability(resource, source) != Availability.AVAILABLE || stopped()) continue;
                    Identity identity = identities.get(source);
                    if (identity == null && source != Source.TMDB) {
                        snapshot.apply(Origin.valueOf(source.name()));
                        identity = identities.get(source);
                    }
                    String hint = source == Source.TMDB && (pin == null || pin.source() != Source.TMDB || pin.equals(tmdbIdentity)) ? trustedImdbId : "";
                    if (identity == null && hint.isEmpty()) continue;
                    Rating rating = imdbRatings.resolve(identity, query.language(), hint);
                    if (rating != null) { ratings.putIfAbsent(rating.source(), rating); break; }
                }
                if (ratingRule.mode() == Mode.PRIORITY && !ratings.isEmpty()) break;
                continue;
            }
            DetailMetadata value = snapshot.apply(origin);
            if (value == null) continue;
            for (Rating rating : value.ratings()) if (rating.value() > 0 && rating.source().name().equals(origin.name()))
                ratings.putIfAbsent(rating.source(), rating);
            if (platformRatings != null && platformResult == null && !ratings.containsKey(RatingSource.valueOf(origin.name())))
                platformResult = resolvePlatformRatings(resource, query, pin, tmdbIdentity, trustedImdbId, identities,
                        snapshot, enabledRatings, revision);
            if (platformResult != null) for (Rating rating : platformResult.ratings())
                if (rating.source().name().equals(origin.name())) ratings.putIfAbsent(rating.source(), rating);
            if (ratingRule.mode() == Mode.PRIORITY && !ratings.isEmpty()) break;
        }
        if (stopped() || revision != policyRevision.getAsLong() || !Objects.equals(pin, pinned(resource))) return baseline;
        if (platformResult != null) for (Rating rating : platformResult.ratings())
            if (enabledRatings.contains(rating.source())) ratings.putIfAbsent(rating.source(), rating);
        List<Rating> orderedRatings = new ArrayList<>();
        for (Origin origin : ratingOrder) {
            Rating rating = ratings.get(RatingSource.valueOf(origin.name()));
            if (rating == null || rating.value() <= 0) continue;
            orderedRatings.add(rating);
            if (ratingRule.mode() == Mode.PRIORITY) break;
        }
        DetailMetadata work = rules.rule(Field.VIDEOS).order().contains(Origin.MDBLIST) ? snapshot.apply(Origin.MDBLIST) : null;
        if (stopped() || revision != policyRevision.getAsLong() || !Objects.equals(pin, pinned(resource))) return baseline;
        String year = values.get(Field.YEAR);
        return new DetailMetadata(values.get(Field.TITLE), values.get(Field.OVERVIEW), values.get(Field.POSTER),
                values.get(Field.BACKDROP), year.isEmpty() ? 0 : Integer.parseInt(year), values.get(Field.GENRE),
                values.get(Field.REGION), values.get(Field.ACTORS), values.get(Field.DIRECTORS), null,
                List.copyOf(orderedRatings), List.of(), platformResult == null ? Map.of() : platformResult.links(),
                work == null ? List.of() : work.videos());
    }

    private static boolean isPlatformRating(Origin origin) {
        return origin == Origin.MDBLIST || origin.isRatingOnly();
    }

    private RatingResult resolvePlatformRatings(Resource resource, Query query, Identity pin, Identity tmdbIdentity,
                                                 String trustedImdbId, Map<Source, Identity> identities,
                                                 java.util.function.Function<Origin, DetailMetadata> snapshot,
                                                 Set<RatingSource> enabledRatings, long revision) {
        if (stopped() || enabledRatings.isEmpty() || revision != policyRevision.getAsLong()) return RatingResult.EMPTY;
        if (pin != null && availability(resource, pin.source()) != Availability.AVAILABLE) return RatingResult.EMPTY;
        Identity identity = pin != null && availability(resource, pin.source()) == Availability.AVAILABLE ? pin : null;
        String hint = trustedImdbId != null && trustedImdbId.matches("tt[0-9]{7,10}")
                && (pin == null || pin.equals(tmdbIdentity))
                && availability(resource, Source.TMDB) == Availability.AVAILABLE ? trustedImdbId : "";
        if (identity == null && tmdbIdentity != null && availability(resource, Source.TMDB) == Availability.AVAILABLE)
            identity = tmdbIdentity;
        if (identity == null && hint.isEmpty()) for (Source source : Source.values()) {
            if (availability(resource, source) != Availability.AVAILABLE || stopped()) continue;
            Identity candidate = identities.get(source);
            if (candidate == null && source != Source.TMDB) {
                snapshot.apply(Origin.valueOf(source.name()));
                candidate = identities.get(source);
            }
            if (candidate != null) { identity = candidate; break; }
        }
        if (identity == null && hint.isEmpty()) return RatingResult.EMPTY;
        try {
            RatingResult result = platformRatings.resolve(identity, query.language(), hint, Set.copyOf(enabledRatings));
            if (result == null || stopped() || revision != policyRevision.getAsLong()
                    || !Objects.equals(pin, pinned(resource))) return RatingResult.EMPTY;
            return result.filtered(enabledRatings);
        } catch (java.util.concurrent.CancellationException e) { throw e; }
        catch (RuntimeException ignored) { return RatingResult.EMPTY; }
    }

    private static List<Origin> effectiveOrder(Rule rule, Identity pin) {
        if (pin == null || rule.order().isEmpty()) return rule.order();
        Origin first = Origin.valueOf(pin.source().name());
        List<Origin> order = new ArrayList<>();
        order.add(first);
        for (Origin origin : rule.order()) if (origin != first) order.add(origin);
        return order;
    }

    private static String fieldValue(DetailMetadata value, Field field) {
        if (value == null) return "";
        return switch (field) {
            case TITLE -> value.title();
            case OVERVIEW -> value.overview();
            case POSTER -> value.poster();
            case BACKDROP -> value.backdrop();
            case YEAR -> value.year() == 0 ? "" : String.valueOf(value.year());
            case GENRE -> value.genre();
            case REGION -> value.region();
            case ACTORS -> value.actors();
            case DIRECTORS -> value.directors();
            case RATING, PHOTOS, COMMENTS, PEOPLE, VIDEOS -> "";
        };
    }

    public List<String> resolvePhotos(Resource resource, Query query, DetailMetadata tmdb) {
        if (stopped() || resource == null || !resource.valid() || query == null) return List.of();
        MetadataFieldRules rules = fieldRules.get();
        if (rules == null) rules = MetadataFieldRules.defaults();
        Rule rule = rules.rule(Field.PHOTOS);
        if (rule.order().isEmpty()) return List.of();
        Identity pin = pinned(resource);
        Query photoQuery = query;
        if (pin != null) {
            DetailMetadata selected = getFresh(selectedSnapshots, new PinnedKey(resource, pin), DETAIL_TTL);
            photoQuery = selected != null && !selected.title().isEmpty()
                    ? new Query(selected.title(), selected.year(), pin.type(), query.language()) : null;
        }
        java.util.LinkedHashSet<String> merged = new java.util.LinkedHashSet<>();
        for (Origin origin : effectiveOrder(rule, pin)) {
            if (stopped()) break;
            if (origin == Origin.SOURCE || origin == Origin.BANGUMI) continue;
            List<String> part = List.of();
            if (origin == Origin.TMDB) {
                if (!enabled.test(Source.TMDB)) continue;
                if (pin != null && pin.source() == Source.TMDB) part = loadPhotos(resource, pin, query.language());
                else if (pin == null && tmdb != null) part = tmdb.photos();
            } else {
                Source source = Source.valueOf(origin.name());
                Identity id = pin != null && pin.source() == source ? pin
                        : photoQuery == null ? null : autoMatch(resource, source, photoQuery);
                if (id != null) part = loadPhotos(resource, id, query.language());
            }
            for (String url : part) {
                merged.add(url);
                if (merged.size() >= 24) return List.copyOf(merged);
            }
            if (rule.mode() == Mode.PRIORITY && !merged.isEmpty()) break;
        }
        return List.copyOf(merged);
    }

    public List<Source> peopleSources(Resource resource) {
        if (!valid(resource) || stopped()) return List.of();
        List<Source> result = new ArrayList<>();
        for (Origin origin : effectiveOrder(commentsPolicy().rule(Field.PEOPLE), pinned(resource))) {
            if (origin == Origin.SOURCE) continue;
            Source source = Source.valueOf(origin.name());
            if (availability(resource, source) == Availability.AVAILABLE) result.add(source);
        }
        return List.copyOf(result);
    }

    public boolean peopleAvailable(Resource resource) { return !peopleSources(resource).isEmpty(); }

    public MetadataPeople.Scope resolvePeopleScope(Resource resource, Source source, Query query) throws Exception {
        PeopleState state;
        synchronized (this) {
            if (query == null || !peopleSources(resource).contains(source)) return null;
            Identity pin = pinned(resource);
            DetailMetadata selected = pin != null && pin.source() != source
                    ? getFresh(selectedSnapshots, new PinnedKey(resource, pin), DETAIL_TTL) : null;
            state = new PeopleState(resource, source, pin, commentsPolicy(), policyRevision.getAsLong(),
                    peopleGeneration, ++peopleToken, selected);
            peopleScopes.put(resource, state);
            if (peopleScopes.size() > CACHE_CAP) peopleScopes.remove(peopleScopes.keySet().iterator().next());
        }
        Identity identity;
        if (state.pin != null && state.pin.source() == source) {
            identity = state.pin.type() == MediaType.UNKNOWN ? null : state.pin;
        } else {
            Query trusted = query;
            if (state.pin != null) {
                if (state.selected == null || state.selected.title().isEmpty()
                        || state.pin.type() == MediaType.UNKNOWN) return null;
                trusted = new Query(state.selected.title(), state.selected.year(), state.pin.type(), query.language());
            }
            identity = matchPeople(state, trusted);
        }
        synchronized (this) {
            if (identity == null || !peopleStateCurrent(state)) return null;
            state.scope = new MetadataPeople.Scope(resource, identity, state.token);
            return state.scope;
        }
    }

    public List<MetadataPeople.Credit> people(MetadataPeople.Scope scope, String language) throws Exception {
        PeopleState state;
        long version;
        synchronized (this) {
            if (!peopleCurrent(scope)) return null;
            state = peopleScopes.get(scope.resource());
            version = ++state.creditsVersion;
            state.refs = java.util.Set.of();
        }
        List<MetadataPeople.Credit> loaded;
        try {
            loaded = providers.get(state.source).people(scope.resource(), scope.subject(), DetailMetadata.text(language));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            synchronized (this) { if (!peopleCurrent(scope) || version != state.creditsVersion) return null; }
            throw e;
        }
        synchronized (this) {
            if (!peopleCurrent(scope) || version != state.creditsVersion) return null;
            if (loaded == null) throw new IllegalArgumentException("Null people credits");
            java.util.Set<MetadataPeople.Ref> refs = new java.util.HashSet<>();
            for (MetadataPeople.Credit credit : loaded) {
                if (credit == null || credit.ref().source() != state.source || credit.name().isEmpty())
                    throw new IllegalArgumentException("Invalid people credit");
                refs.add(credit.ref());
            }
            List<MetadataPeople.Credit> result = List.copyOf(loaded);
            state.refs = java.util.Set.copyOf(refs);
            return result;
        }
    }

    private Identity matchPeople(PeopleState state, Query query) throws Exception {
        Query retry = yearRetry(state.source, query);
        Query expected = withMatchingYear(query, retry);
        if (expected.year() == 0 || normalizedTitle(expected.title()).isEmpty()) return null;
        for (int attempt = 0; attempt < 2; attempt++) {
            List<Candidate> candidates;
            try {
                synchronized (this) { if (!peopleStateCurrent(state)) return null; }
                candidates = providers.get(state.source).searchPeople(state.resource, attempt == 0 ? query : retry);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return null;
            } catch (Exception e) {
                synchronized (this) { if (!peopleStateCurrent(state)) return null; }
                throw e;
            }
            synchronized (this) { if (!peopleStateCurrent(state)) return null; }
            CandidateMatch match = exactMatch(candidates, state.source, expected, true, true);
            if (match.identity() != null || match.ambiguous() || retry == null || attempt == 1) return match.identity();
            expected = retry;
        }
        return null;
    }

    public MetadataPeople.Person person(MetadataPeople.Scope scope, MetadataPeople.Ref ref, String language) throws Exception {
        return peopleSection(scope, ref, () -> MetadataPeopleEnrichment.fill(providers.get(ref.source()).person(scope.resource(), ref, DetailMetadata.text(language)), DetailMetadata.text(language)),
                person -> {
                    if (!person.ref().equals(ref) || person.name().isEmpty()) throw new IllegalArgumentException("Invalid person identity");
                });
    }

    public MetadataPeople.Photos personPhotos(MetadataPeople.Scope scope, MetadataPeople.Ref ref, String language) throws Exception {
        return peopleSection(scope, ref, () -> providers.get(ref.source()).personPhotos(scope.resource(), ref, DetailMetadata.text(language)),
                photos -> {});
    }

    public MetadataPeople.Works personWorks(MetadataPeople.Scope scope, MetadataPeople.Ref ref, String language) throws Exception {
        return peopleSection(scope, ref, () -> providers.get(ref.source()).personWorks(scope.resource(), ref, DetailMetadata.text(language)),
                works -> {
                    for (MetadataPeople.Work work : works.items()) {
                        if (work.source() != ref.source() || work.title().isEmpty()) throw new IllegalArgumentException("Invalid person work");
                    }
                });
    }

    public synchronized boolean peopleCurrent(MetadataPeople.Scope scope) {
        if (scope == null) return false;
        PeopleState state = peopleScopes.get(scope.resource());
        return state != null && state.scope == scope && peopleStateCurrent(state);
    }

    public synchronized void invalidatePeople(MetadataPeople.Scope scope) {
        if (scope == null) return;
        PeopleState state = peopleScopes.get(scope.resource());
        if (state != null && state.scope == scope) peopleScopes.remove(scope.resource());
    }

    private boolean peopleStateCurrent(PeopleState state) {
        return peopleScopes.get(state.resource) == state && state.generation == peopleGeneration
                && state.revision == policyRevision.getAsLong() && Objects.equals(state.pin, pinned(state.resource))
                && state.policy.equals(commentsPolicy()) && peopleSources(state.resource).contains(state.source)
                && (state.pin == null || state.pin.source() == state.source
                || state.selected != null && state.selected == getFresh(selectedSnapshots, new PinnedKey(state.resource, state.pin), DETAIL_TTL));
    }

    private <T> T peopleSection(MetadataPeople.Scope scope, MetadataPeople.Ref ref, PeopleCall<T> call,
                                java.util.function.Consumer<T> validate) throws Exception {
        PeopleState state;
        long version;
        synchronized (this) {
            if (!peopleCurrent(scope)) return null;
            state = peopleScopes.get(scope.resource());
            if (ref == null || ref.source() != state.source || !state.refs.contains(ref)) return null;
            version = state.creditsVersion;
        }
        T result;
        try {
            result = call.load();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            synchronized (this) { if (!peopleCurrent(scope) || version != state.creditsVersion) return null; }
            throw e;
        }
        synchronized (this) {
            if (!peopleCurrent(scope) || version != state.creditsVersion || !state.refs.contains(ref)) return null;
            if (result == null) throw new IllegalArgumentException("Null people section");
            validate.accept(result);
            return result;
        }
    }

    private interface PeopleCall<T> { T load() throws Exception; }

    private static final class PeopleState {
        final Resource resource;
        final Source source;
        final Identity pin;
        final MetadataFieldRules policy;
        final long revision, generation, token;
        final DetailMetadata selected;
        MetadataPeople.Scope scope;
        java.util.Set<MetadataPeople.Ref> refs = java.util.Set.of();
        long creditsVersion;

        PeopleState(Resource resource, Source source, Identity pin, MetadataFieldRules policy,
                    long revision, long generation, long token, DetailMetadata selected) {
            this.resource = resource;
            this.source = source;
            this.pin = pin;
            this.policy = policy;
            this.revision = revision;
            this.generation = generation;
            this.token = token;
            this.selected = selected;
        }
    }

    public boolean commentsAvailable(Resource resource) {
        return commentsAllowed(resource, commentsPolicy());
    }

    public Identity resolveCommentsIdentity(Resource resource, Query query) throws Exception {
        long revision = policyRevision.getAsLong();
        MetadataFieldRules policy = commentsPolicy();
        if (query == null || stopped() || !commentsAllowed(resource, policy)) return null;
        Identity pin;
        long generation;
        long request;
        synchronized (this) {
            pin = pinned(resource);
            generation = commentsGeneration;
            request = ++commentsRequest;
            remember(commentsRequests, resource, request);
            commentsScopes.remove(resource);
        }
        if (pin != null && pin.source() != Source.DOUBAN
                && !ensureSelectedSnapshot(resource, pin, query.language(), policy, revision, generation, request)) return null;
        CommentsMatchKey matchKey = commentsMatchKey(resource, query, pin, policy, revision);
        Identity identity = knownCommentsIdentity(pin, matchKey);
        boolean searched = identity == null && matchKey != null;
        if (searched) identity = matchComments(resource, matchKey.query(), pin, policy, revision, generation, request);
        synchronized (this) {
            if (identity == null || stopped() || revision != policyRevision.getAsLong() || generation != commentsGeneration
                    || !Objects.equals(request, getFresh(commentsRequests, resource, SEARCH_TTL))
                    || !Objects.equals(pin, pinned(resource))
                    || !policy.equals(commentsPolicy()) || !commentsAllowed(resource, policy)) return null;
            if (pin != null && matchKey != null && getFresh(selectedSnapshots, new PinnedKey(resource, pin), DETAIL_TTL) != null
                    && !matchKey.equals(commentsMatchKey(resource, query, pin, policy, revision))) return null;
            if (searched) remember(commentsMatches, matchKey, identity);
            remember(commentsScopes, resource, new CommentsScope(identity, pin, pin, query, matchKey, policy, generation, request, revision));
            return identity;
        }
    }

    synchronized boolean matchesCommentsIdentity(Resource resource, Query query, Identity expected) {
        Identity pin = pinned(resource);
        return expected.equals(knownCommentsIdentity(pin,
                commentsMatchKey(resource, query, pin, commentsPolicy(), policyRevision.getAsLong())));
    }

    synchronized boolean reuseComments(Resource resource, Query query, Identity expected, List<Kind> loaded) {
        long revision = policyRevision.getAsLong();
        MetadataFieldRules policy = commentsPolicy();
        if (!commentsAllowed(resource, policy) || loaded.isEmpty()) return false;
        Identity pin = pinned(resource);
        CommentsScope scope = getFresh(commentsScopes, resource, SEARCH_TTL);
        boolean current = scope != null && query.equals(scope.query())
                && expected.equals(scope.identity()) && commentsCurrent(resource, scope);
        CommentsMatchKey proof = commentsMatchKey(resource, query, pin, policy, revision);
        if (!expected.equals(knownCommentsIdentity(pin, proof))) return false;
        for (Kind kind : loaded) {
            CommentsKey key = new CommentsKey(resource, expected, kind, 0, query.language(), revision, policy);
            if (getFresh(commentsCache, key, SEARCH_TTL) == null) return false;
        }
        if (!current) {
            long request = ++commentsRequest;
            remember(commentsRequests, resource, request);
            remember(commentsScopes, resource, new CommentsScope(expected, pin, pin, query, proof, policy, commentsGeneration, request, revision));
        }
        return true;
    }

    private synchronized void rememberSelectedSnapshot(Resource resource, Identity pin, DetailMetadata value) {
        remember(selectedSnapshots, new PinnedKey(resource, pin), value);
        CommentsScope scope = getFresh(commentsScopes, resource, SEARCH_TTL);
        if (scope == null || !pin.equals(scope.binding()) || scope.proof() == null) return;
        CommentsMatchKey latest = commentsMatchKey(resource, scope.query(), pin, scope.policy(), scope.revision());
        if (!scope.proof().equals(latest) && !scope.identity().equals(knownCommentsIdentity(pin, latest))) {
            commentsScopes.remove(resource);
        }
    }

    private boolean ensureSelectedSnapshot(Resource resource, Identity pin, String language, MetadataFieldRules policy,
                                           long revision, long generation, long request) {
        if (pin.source() == Source.DOUBAN) return true;
        if (pin.type() == MediaType.UNKNOWN || availability(resource, pin.source()) != Availability.AVAILABLE) return false;
        PinnedKey key = new PinnedKey(resource, pin);
        synchronized (this) {
            if (!commentsResolutionCurrent(resource, pin, policy, revision, generation, request)) return false;
            if (getFresh(selectedSnapshots, key, DETAIL_TTL) != null) return true;
        }
        DetailMetadata selected = load(resource, pin, language);
        if (selected == null) return false;
        synchronized (this) {
            if (!commentsResolutionCurrent(resource, pin, policy, revision, generation, request)) return false;
            rememberSelectedSnapshot(resource, pin, selected);
            return true;
        }
    }

    private boolean commentsResolutionCurrent(Resource resource, Identity pin, MetadataFieldRules policy, long revision,
                                              long generation, long request) {
        return !stopped() && revision == policyRevision.getAsLong() && generation == commentsGeneration
                && Objects.equals(request, getFresh(commentsRequests, resource, SEARCH_TTL))
                && Objects.equals(pin, pinned(resource)) && policy.equals(commentsPolicy())
                && commentsAllowed(resource, policy)
                && (pin == null || availability(resource, pin.source()) == Availability.AVAILABLE);
    }

    private CommentsMatchKey commentsMatchKey(Resource resource, Query query, Identity pin, MetadataFieldRules policy, long revision) {
        if (pin != null) {
            if (pin.source() == Source.DOUBAN || pin.type() == MediaType.UNKNOWN
                    || availability(resource, pin.source()) != Availability.AVAILABLE) return null;
            DetailMetadata selected = getFresh(selectedSnapshots, new PinnedKey(resource, pin), DETAIL_TTL);
            if (selected == null) return null;
            query = new Query(selected.title(), selected.year(), pin.type(), query.language());
        }
        return query.title().isEmpty() || (query.year() == 0 && yearRetry(Source.DOUBAN, query) == null)
                ? null : new CommentsMatchKey(resource, query, revision, policy);
    }

    private Identity knownCommentsIdentity(Identity pin, CommentsMatchKey key) {
        if (pin != null && pin.source() == Source.DOUBAN && pin.type() != MediaType.UNKNOWN) return pin;
        return key == null ? null : getFresh(commentsMatches, key, SEARCH_TTL);
    }

    // Null is unavailable/cancelled/stale; a provider error remains an exception, not an empty page.
    public Page comments(Resource resource, Identity identity, Kind kind, int offset, String language) throws Exception {
        if (identity == null || identity.source() != Source.DOUBAN || identity.type() == MediaType.UNKNOWN
                || kind == null || offset < 0 || !valid(resource)) return null;
        CommentsScope scope = getFresh(commentsScopes, resource, SEARCH_TTL);
        if (scope == null || !scope.identity().equals(identity) || !commentsCurrent(resource, scope)) return null;
        CommentsKey key = new CommentsKey(resource, identity, kind, offset, DetailMetadata.text(language), scope.revision(), scope.policy());
        Page cached = getFresh(commentsCache, key, SEARCH_TTL);
        if (cached != null) return commentsCurrent(resource, scope) ? cached : null;
        Page page;
        try {
            page = providers.get(Source.DOUBAN).comments(resource, identity, kind, offset, key.language());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        }
        synchronized (this) {
            if (!commentsCurrent(resource, scope)) return null;
            if (page == null || page.kind() != kind || page.offset() != offset || page.rawCount() > MetadataComments.PAGE_SIZE)
                throw new IllegalArgumentException("Provider returned an invalid comments page");
            for (MetadataComments.Entry entry : page.entries()) {
                if (entry.source() != identity.source() || entry.kind() != kind)
                    throw new IllegalArgumentException("Provider returned comments from another scope");
            }
            if (page.entries().size() > page.rawCount()) throw new IllegalArgumentException("Invalid raw comment count");
            if (!page.entries().isEmpty()) remember(commentsCache, key, page);
            return commentsCurrent(resource, scope) ? page : null;
        }
    }

    private MetadataFieldRules commentsPolicy() {
        MetadataFieldRules policy = fieldRules.get();
        return policy == null ? MetadataFieldRules.defaults() : policy;
    }

    private boolean commentsAllowed(Resource resource, MetadataFieldRules policy) {
        return !stopped() && valid(resource) && policy.rule(Field.COMMENTS).order().contains(Origin.DOUBAN)
                && availability(resource, Source.DOUBAN) == Availability.AVAILABLE;
    }

    synchronized boolean commentsScopeCurrent(Resource resource, Query query, Identity previousPin, Identity expected) {
        CommentsScope scope = getFresh(commentsScopes, resource, SEARCH_TTL);
        return scope != null && query.equals(scope.query())
                && (expected == null ? Objects.equals(previousPin, scope.pin()) : expected.equals(scope.identity()))
                && commentsCurrent(resource, scope);
    }

    private synchronized boolean commentsCurrent(Resource resource, CommentsScope scope) {
        CommentsScope active = getFresh(commentsScopes, resource, SEARCH_TTL);
        if (active == null || active.request() != scope.request()) return false;
        Identity binding = active.binding();
        return scope.revision() == policyRevision.getAsLong() && scope.generation() == commentsGeneration
                && Objects.equals(scope.request(), getFresh(commentsRequests, resource, SEARCH_TTL))
                && Objects.equals(binding, pinned(resource))
                && (binding == null || binding.source() == Source.DOUBAN || availability(resource, binding.source()) == Availability.AVAILABLE)
                && scope.policy().equals(commentsPolicy()) && commentsAllowed(resource, scope.policy());
    }

    private Identity matchComments(Resource resource, Query query, Identity pin, MetadataFieldRules policy,
                                   long revision, long generation, long request) throws Exception {
        Query retry = yearRetry(Source.DOUBAN, query);
        Query expected = withMatchingYear(query, retry);
        if (expected.year() == 0 || normalizedTitle(expected.title()).isEmpty()) return null;
        for (int attempt = 0; attempt < 2; attempt++) {
            synchronized (this) {
                if (!commentsResolutionCurrent(resource, pin, policy, revision, generation, request)) return null;
            }
            List<Candidate> candidates;
            try {
                candidates = providers.get(Source.DOUBAN).searchComments(resource, attempt == 0 ? query : retry);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw e;
            }
            synchronized (this) {
                if (!commentsResolutionCurrent(resource, pin, policy, revision, generation, request)) return null;
            }
            CandidateMatch match = exactMatch(candidates, Source.DOUBAN, expected, false, true);
            if (match.identity() != null || match.ambiguous() || retry == null || attempt == 1) return match.identity();
            expected = retry;
        }
        return null;
    }

    private List<String> loadPhotos(Resource resource, Identity identity, String language) {
        Source source = identity.source();
        if (stopped() || availability(resource, source) != Availability.AVAILABLE) return List.of();
        DetailKey key = new DetailKey(identity, DetailMetadata.text(language));
        boolean cacheable = source != Source.TMDB;
        List<String> cached = cacheable ? getFresh(photoCache, key, DETAIL_TTL) : null;
        if (cached != null) return cached;
        MetadataProvider provider = providers.get(source);
        if (provider == null) return List.of();
        try {
            List<String> loaded = DetailMetadata.normalizePhotos(provider.photos(resource, identity, language));
            if (stopped() || availability(resource, source) != Availability.AVAILABLE) return List.of();
            if (cacheable && !loaded.isEmpty()) remember(photoCache, key, loaded);
            return loaded;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return List.of();
        } catch (Exception e) {
            return List.of();
        }
    }

    private Identity autoMatch(Resource resource, Source source, Query query) {
        if (source == Source.DOUBAN) {
            String clean = query.title().replace("\u200e", "").replace("\u200f", "").trim();
            if (!clean.equals(query.title())) query = new Query(clean, query.year(), query.type(), query.language());
        }
        Query retry = yearRetry(source, query);
        Query expected = withMatchingYear(query, retry);
        if (expected.year() == 0 || normalizedTitle(expected.title()).isEmpty()) return null;
        Identity pin = pinned(resource);
        MetadataFieldRules policy = commentsPolicy();
        long revision = policyRevision.getAsLong();
        long generation;
        synchronized (this) { generation = commentsGeneration; }
        try {
            for (int attempt = 0; attempt < 2; attempt++) {
                if (!autoMatchCurrent(resource, source, pin, policy, revision, generation)) return null;
                List<Candidate> candidates = search(resource, source, attempt == 0 ? query : retry);
                if (!autoMatchCurrent(resource, source, pin, policy, revision, generation)) return null;
                CandidateMatch match = exactMatch(candidates, source, expected, false, false);
                if (match.identity() != null || match.ambiguous() || retry == null || attempt == 1) return match.identity();
                // A page hit may already carry the year separately. Try it before making a second search.
                if (source == Source.DOUBAN) {
                    match = exactMatch(candidates, source, retry, false, false);
                    if (match.identity() != null || match.ambiguous()) return match.identity();
                }
                expected = retry;
            }
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private synchronized boolean autoMatchCurrent(Resource resource, Source source, Identity pin, MetadataFieldRules policy,
                                                  long revision, long generation) {
        return !stopped() && revision == policyRevision.getAsLong() && generation == commentsGeneration
                && Objects.equals(pin, pinned(resource)) && policy.equals(commentsPolicy())
                && availability(resource, source) == Availability.AVAILABLE;
    }

    // Keep the original request intact. An embedded year is evidence for matching, not a manual search rewrite.
    private static Query withMatchingYear(Query original, Query retry) {
        return original.year() != 0 || retry == null ? original
                : new Query(original.title(), retry.year(), original.type(), original.language());
    }

    private static Query yearRetry(Source source, Query query) {
        if (source != Source.DOUBAN && source != Source.BANGUMI) return null;
        String title = Normalizer.normalize(query.title(), Normalizer.Form.NFKC).trim();
        Matcher suffix = TRAILING_YEAR.matcher(title);
        if (!suffix.matches()) return null;
        String base = suffix.group(1).trim();
        if (!base.codePoints().anyMatch(Character::isLetter)) return null;
        Matcher years = YEAR_TOKEN.matcher(title);
        int year = 0;
        while (years.find()) {
            int found = Integer.parseInt(years.group());
            if (found < 1800 || found > 2200) continue;
            if (year != 0) return null;
            year = found;
        }
        String suffixYear = suffix.group(2);
        for (int group = 3; suffixYear == null && group <= 5; group++) suffixYear = suffix.group(group);
        if (year == 0 || year != Integer.parseInt(suffixYear) || (query.year() != 0 && query.year() != year)) return null;
        return new Query(base, year, query.type(), query.language());
    }

    private static CandidateMatch exactMatch(List<Candidate> candidates, Source source, Query query,
                                             boolean validatePeople, boolean requireType) {
        if (candidates == null) {
            if (validatePeople) throw new IllegalArgumentException("Null people candidates");
            return new CandidateMatch(null, false);
        }
        String title = normalizedTitle(query.title());
        Identity match = null;
        boolean ambiguous = false;
        for (Candidate candidate : candidates) {
            if (candidate == null || candidate.identity().source() != source || candidate.title().isEmpty()) {
                if (validatePeople) throw new IllegalArgumentException("Invalid people candidate");
                continue;
            }
            Identity identity = candidate.identity();
            if ((requireType && identity.type() == MediaType.UNKNOWN)
                    || (query.type() != MediaType.UNKNOWN && identity.type() != query.type())
                    || candidate.year() != query.year()) continue;
            if (!normalizedTitle(candidate.title()).equals(title)
                    && (requireType || source != Source.DOUBAN || !matchesMovieAlias(candidate, title))) continue;
            if (match != null && !match.equals(identity)) ambiguous = true;
            match = identity;
        }
        return new CandidateMatch(ambiguous ? null : match, ambiguous);
    }

    // Only display-metadata movie matches may use a full alias; never loosen people, comments or seasons.
    private static boolean matchesMovieAlias(Candidate candidate, String title) {
        if (candidate.identity().type() != MediaType.MOVIE) return false;
        Matcher bilingual = BILINGUAL_MOVIE.matcher(candidate.title());
        if (!bilingual.matches()) {
            if (candidate.subtitle().isEmpty()) return false;
            bilingual = BILINGUAL_MOVIE.matcher(candidate.title() + " " + candidate.subtitle());
            if (!bilingual.matches()) return false;
        }
        if (SEASON_LABEL.matcher(bilingual.group(2)).matches()) return false;
        String localized = normalizedTitle(bilingual.group(1));
        String original = normalizedTitle(bilingual.group(2));
        return title.equals(localized) || title.equals(original) || title.equals(localized + original);
    }

    private record CandidateMatch(Identity identity, boolean ambiguous) {}

    private DetailMetadata load(Resource resource, Identity identity, String language) {
        Source source = identity.source();
        if (stopped() || availability(resource, source) != Availability.AVAILABLE) return null;
        DetailKey key = new DetailKey(identity, language);
        boolean cacheable = source != Source.TMDB;
        DetailMetadata cached = cacheable ? getFresh(details, key, DETAIL_TTL) : null;
        if (cached != null) return cached;
        try {
            DetailMetadata value = providers.get(source).detail(resource, identity, language);
            if (stopped() || availability(resource, source) != Availability.AVAILABLE || DetailMetadata.EMPTY.equals(value)) return null;
            if (cacheable && value != null) remember(details, key, value);
            return value;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    public synchronized void clearCache() {
        searches.clear();
        details.clear();
        photoCache.clear();
        commentsMatches.clear();
        commentsCache.clear();
        commentsScopes.clear();
        commentsRequests.clear();
        commentsGeneration++;
        peopleScopes.clear();
        peopleGeneration++;
        selectedSnapshots.clear();
    }

    private synchronized <K, V> V getFresh(Map<K, Cached<V>> cache, K key, long ttl) {
        Cached<V> entry = cache.get(key);
        if (entry == null) return null;
        if (clock.millis() - entry.time() < ttl) return entry.value();
        cache.remove(key);
        return null;
    }

    private synchronized <K, V> void remember(Map<K, Cached<V>> cache, K key, V value) {
        cache.put(key, new Cached<>(value, clock.millis()));
        if (cache.size() > CACHE_CAP) cache.remove(cache.keySet().iterator().next());
    }

    private static boolean valid(Resource resource) { return resource != null && resource.valid(); }
    private static boolean stopped() { return Thread.currentThread().isInterrupted(); }

    private static String normalizedTitle(String title) {
        return SPACING.matcher(Normalizer.normalize(title, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)).replaceAll("");
    }

    private record SearchKey(Source source, Query query) {}
    private record CommentsScope(Identity identity, Identity pin, Identity binding, Query query, CommentsMatchKey proof,
                                 MetadataFieldRules policy, long generation, long request, long revision) {
        CommentsScope confirmed(Identity selected, CommentsMatchKey evidence) {
            return new CommentsScope(identity, pin, selected, query, evidence, policy, generation, request, revision);
        }
    }
    private record CommentsMatchKey(Resource resource, Query query, long revision, MetadataFieldRules policy) {}
    private record CommentsKey(Resource resource, Identity identity, Kind kind, int offset, String language, long revision, MetadataFieldRules policy) {}
    private record DetailKey(Identity identity, String language) {}
    private record PinnedKey(Resource resource, Identity identity) {}
    private record Cached<V>(V value, long time) {}
}
