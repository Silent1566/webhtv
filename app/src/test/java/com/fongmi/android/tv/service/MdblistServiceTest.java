package com.fongmi.android.tv.service;

import com.fongmi.android.tv.metadata.DetailMetadata;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.Rating;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingResult;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import okhttp3.OkHttpClient;
import org.junit.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.Assert.*;

public class MdblistServiceTest {

    private static final String SAMPLE_BODY = "{"
            + "\"title\":\"Inception\","
            + "\"type\":\"movie\","
            + "\"score\":86,"
            + "\"ids\":{\"imdb\":\"tt1375666\",\"tmdb\":27205,\"trakt\":16662,\"mal\":5114},"
            + "\"ratings\":["
            + "{\"source\":\"imdb\",\"value\":8.8,\"votes\":2500000},"
            + "{\"source\":\"tomatoes\",\"value\":87,\"votes\":360,\"url\":\"/m/inception\"},"
            + "{\"source\":\"popcorn\",\"value\":91,\"votes\":250000},"
            + "{\"source\":\"metacritic\",\"value\":74,\"votes\":42,\"url\":\"inception\"},"
            + "{\"source\":\"trakt\",\"value\":84,\"votes\":85000,\"url\":\"inception-2010\"},"
            + "{\"source\":\"letterboxd\",\"value\":4.2,\"votes\":1200000,\"url\":\"/film/inception/\"},"
            + "{\"source\":\"myanimelist\",\"value\":8.5,\"votes\":12000},"
            + "{\"source\":\"rogerebert\",\"value\":4.0,\"url\":\"inception-2010\"}"
            + "]}";

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;

        MutableClock(Instant initial) { this.now = new AtomicReference<>(initial); }
        void advance(Duration delta) { now.updateAndGet(cur -> cur.plus(delta)); }
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    }

    private static MockResponse json(String body) {
        return new MockResponse.Builder()
                .code(200)
                .addHeader("Content-Type", "application/json; charset=utf-8")
                .body(body)
                .build();
    }

    private static OkHttpClient testClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .callTimeout(3, TimeUnit.SECONDS)
                .build();
    }

    @Test
    public void skipsRequestsOnBlankKeyInvalidIdOrUnknownTypeWithoutImdb() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), Clock.systemUTC());

            assertEquals(RatingResult.EMPTY, service.fetch(27205, "tt1375666", MediaType.MOVIE, ""));
            assertEquals(RatingResult.EMPTY, service.fetch(27205, "tt1375666", MediaType.MOVIE, "   "));
            assertEquals(RatingResult.EMPTY, service.fetch(27205, "tt1375666", MediaType.MOVIE, null));
            assertEquals(RatingResult.EMPTY, service.fetch(0, "invalid", MediaType.MOVIE, "key-1"));
            assertEquals(RatingResult.EMPTY, service.fetch(-5, "", MediaType.TV, "key-1"));
            assertEquals(RatingResult.EMPTY, service.fetch(27205, "", MediaType.UNKNOWN, "key-1"));
            assertEquals(RatingResult.EMPTY, service.fetch(27205, "not-tt", null, "key-1"));
            assertEquals(DetailMetadata.EMPTY, service.fetchDetails(27205, "", MediaType.MOVIE, " ", "zh-CN"));
            assertEquals(DetailMetadata.EMPTY, service.fetchDetails(27205, "", MediaType.UNKNOWN, "key", "en"));
            assertEquals(DetailMetadata.EMPTY, service.fetchDetails(0, "tt123/4567", MediaType.TV, "key", "en"));
            assertEquals(0, server.getRequestCount());
        }
    }

    @Test
    public void cachesOneCompleteSnapshotPerLanguageEvenWithoutRatings() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(json("""
                    {"title":"盗梦空间", "score":86, "ids":{"imdb":"tt1375666"},
                     "trailer":"https://youtu.be/ab_C-9"}
                    """));
            server.enqueue(json("{\"title\":\"Inception\"}"));
            server.enqueue(json("{\"trailer\":\"https://youtube.com/watch?v=abc\"}"));
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), Clock.systemUTC());

            DetailMetadata zh = service.fetchDetails(27205, "", MediaType.MOVIE, "key", " zh-CN ");
            assertEquals("盗梦空间", zh.title());
            assertEquals(8.6, zh.rating().value(), 0.001);
            assertEquals("https://www.imdb.com/title/tt1375666", zh.ratingLinks().get(RatingSource.IMDB));
            assertEquals("ab_C-9", zh.videos().get(0).getKey());
            DetailMetadata en = service.fetchDetails(27205, "", MediaType.MOVIE, "key", "en");
            assertEquals("Inception", en.title());
            assertTrue(en.ratings().isEmpty());
            assertTrue(en.videos().isEmpty());
            assertSame(zh, service.fetchDetails(27205, "tt1375666", MediaType.MOVIE, "key", "zh-CN"));
            assertSame(en, service.fetchDetails(27205, "", MediaType.MOVIE, "key", "en"));

            DetailMetadata trailer = service.fetchDetails(0, " tt1375666 ", MediaType.UNKNOWN, "key", "zh-Hant-TW");
            assertEquals("abc", trailer.videos().get(0).getKey());
            assertSame(trailer, service.fetchDetails(0, "tt1375666", MediaType.UNKNOWN, "key", "zh-Hant-TW"));
            assertEquals(3, server.getRequestCount());
            assertEquals("/tmdb/movie/27205/?apikey=key&lang=zh-CN", server.takeRequest().getTarget());
            assertEquals("/tmdb/movie/27205/?apikey=key&lang=en", server.takeRequest().getTarget());
            assertEquals("/imdb/any/tt1375666/?apikey=key&lang=zh-Hant-TW", server.takeRequest().getTarget());
        }
    }

    @Test
    public void omitsInvalidLanguageAndSharesDefaultSnapshotWithLegacyFetchAfterFailure() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(json("{\"title\":"));
            server.enqueue(json(SAMPLE_BODY));
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), Clock.systemUTC());

            assertEquals(DetailMetadata.EMPTY, service.fetchDetails(27205, "", MediaType.MOVIE, "key", null));
            DetailMetadata data = service.fetchDetails(27205, "", MediaType.MOVIE, "key", "zh-CN&apikey=unexpected");
            assertEquals("Inception", data.title());
            RatingResult ratings = service.fetch(27205, "", MediaType.MOVIE, "key");
            assertEquals(data.ratings(), ratings.ratings());
            assertEquals(data.ratingLinks(), ratings.links());
            assertEquals(2, server.getRequestCount());
            assertEquals("/tmdb/movie/27205/?apikey=key", server.takeRequest().getTarget());
            assertEquals("/tmdb/movie/27205/?apikey=key", server.takeRequest().getTarget());
        }
    }

    @Test
    public void routesTmdbMovieShowAndImdbAnyWithTrailingSlash() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(json(SAMPLE_BODY));
            server.enqueue(json(SAMPLE_BODY));
            server.enqueue(json(SAMPLE_BODY));
            server.enqueue(json(SAMPLE_BODY));
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), Clock.systemUTC());

            RatingResult movie = service.fetch(27205, "tt1375666", MediaType.MOVIE, "k-movie");
            RatingResult show = service.fetch(1399, "tt0944947", MediaType.TV, "k-show");
            RatingResult imdbOnly = service.fetch(0, " tt1375666 ", MediaType.TV, "k-imdb");
            RatingResult unknownWithImdb = service.fetch(27205, "tt1375666", MediaType.UNKNOWN, "k-unk");

            assertFalse(movie.ratings().isEmpty());
            assertFalse(show.ratings().isEmpty());
            assertFalse(imdbOnly.ratings().isEmpty());
            assertFalse(unknownWithImdb.ratings().isEmpty());
            assertEquals(4, server.getRequestCount());

            assertEquals("/tmdb/movie/27205/?apikey=k-movie", server.takeRequest().getTarget());
            assertEquals("/tmdb/show/1399/?apikey=k-show", server.takeRequest().getTarget());
            assertEquals("/imdb/any/tt1375666/?apikey=k-imdb", server.takeRequest().getTarget());
            assertEquals("/imdb/any/tt1375666/?apikey=k-unk", server.takeRequest().getTarget());
        }
    }

    @Test
    public void cachesSuccessWithKeyTypeIdIsolationTtlAndCapacityCap() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.setDispatcher(new Dispatcher() {
                @Override public MockResponse dispatch(RecordedRequest request) { return json(SAMPLE_BODY); }
            });
            MutableClock clock = new MutableClock(Instant.parse("2026-05-01T12:00:00Z"));
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), clock);

            RatingResult first = service.fetch(27205, "", MediaType.MOVIE, "key-a");
            RatingResult second = service.fetch(27205, "", MediaType.MOVIE, "key-a");
            assertEquals(first, second);
            assertEquals(1, server.getRequestCount());

            // Different key isolated
            service.fetch(27205, "", MediaType.MOVIE, "key-b");
            assertEquals(2, server.getRequestCount());

            // Different mediaType isolated
            service.fetch(27205, "", MediaType.TV, "key-a");
            assertEquals(3, server.getRequestCount());

            // TTL 1 day: still cached just before expiry, refetched after expiry
            clock.advance(Duration.ofHours(23).plusMinutes(59));
            service.fetch(27205, "", MediaType.MOVIE, "key-a");
            assertEquals(3, server.getRequestCount());

            clock.advance(Duration.ofMinutes(2));
            service.fetch(27205, "", MediaType.MOVIE, "key-a");
            assertEquals(4, server.getRequestCount());

            // Capacity cap 128: fill 129 distinct items, eldest (id=1000) gets evicted
            int beforeFill = server.getRequestCount();
            for (int i = 0; i < 129; i++) {
                service.fetch(1000 + i, "", MediaType.MOVIE, "cap-key");
            }
            assertEquals(beforeFill + 129, server.getRequestCount());
            // id=1128 is still cached
            service.fetch(1128, "", MediaType.MOVIE, "cap-key");
            assertEquals(beforeFill + 129, server.getRequestCount());
            // id=1000 was evicted and must refetch
            service.fetch(1000, "", MediaType.MOVIE, "cap-key");
            assertEquals(beforeFill + 130, server.getRequestCount());
        }
    }

    @Test
    public void deduplicatesConcurrentInFlightRequests() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            CountDownLatch entered = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            AtomicInteger calls = new AtomicInteger();
            server.setDispatcher(new Dispatcher() {
                @Override public MockResponse dispatch(RecordedRequest request) throws InterruptedException {
                    calls.incrementAndGet();
                    entered.countDown();
                    release.await(5, TimeUnit.SECONDS);
                    return json(SAMPLE_BODY);
                }
            });
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), Clock.systemUTC());
            ExecutorService pool = Executors.newFixedThreadPool(2);
            try {
                Future<RatingResult> f1 = pool.submit(() -> service.fetch(27205, "", MediaType.MOVIE, "dedup-key"));
                assertTrue(entered.await(5, TimeUnit.SECONDS));
                Future<DetailMetadata> f2 = pool.submit(() -> service.fetchDetails(27205, "", MediaType.MOVIE, "dedup-key", ""));
                Thread.sleep(80);
                release.countDown();

                RatingResult r1 = f1.get(5, TimeUnit.SECONDS);
                DetailMetadata r2 = f2.get(5, TimeUnit.SECONDS);
                assertEquals(1, calls.get());
                assertFalse(r1.ratings().isEmpty());
                assertEquals("Inception", r2.title());
                assertEquals(r1.ratings(), r2.ratings());
                assertEquals(r1.links(), r2.ratingLinks());
            } finally {
                pool.shutdownNow();
            }
        }
    }

    @Test
    public void doesNotCacheEmptyOrErrorResultsAndRetriesNextCall() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(json("{}"));
            server.enqueue(new MockResponse.Builder().code(500).body("err").build());
            server.enqueue(json(SAMPLE_BODY));
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), Clock.systemUTC());

            assertEquals(RatingResult.EMPTY, service.fetch(27205, "", MediaType.MOVIE, "retry-key"));
            assertEquals(RatingResult.EMPTY, service.fetch(27205, "", MediaType.MOVIE, "retry-key"));
            RatingResult recovered = service.fetch(27205, "", MediaType.MOVIE, "retry-key");
            assertFalse(recovered.ratings().isEmpty());
            assertEquals(3, server.getRequestCount());
        }
    }

    @Test
    public void refusesRedirectsToPreventApiKeyLeak() throws Exception {
        try (MockWebServer primary = new MockWebServer(); MockWebServer redirectTarget = new MockWebServer()) {
            primary.start();
            redirectTarget.start();
            primary.enqueue(new MockResponse.Builder()
                    .code(302)
                    .addHeader("Location", redirectTarget.url("/leaked").toString())
                    .build());
            redirectTarget.enqueue(json(SAMPLE_BODY));

            OkHttpClient redirectingClient = new OkHttpClient.Builder()
                    .followRedirects(true)
                    .followSslRedirects(true)
                    .build();
            MdblistService service = new MdblistService(primary.url("/").toString(), redirectingClient, Clock.systemUTC());
            RatingResult result = service.fetch(27205, "", MediaType.MOVIE, "secret-redirect-key");

            assertEquals(RatingResult.EMPTY, result);
            assertEquals(1, primary.getRequestCount());
            assertEquals(0, redirectTarget.getRequestCount());
        }
    }

    @Test
    public void enforces512KiBBodyLimitAndHandlesMalformedAndHttpErrors() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            String prefix = "{\"score\":86,\"pad\":\"";
            String suffix = "\"}";
            int exactPad = 512 * 1024 - prefix.length() - suffix.length();
            String exactBody = prefix + "a".repeat(exactPad) + suffix;
            assertEquals(512 * 1024, exactBody.length());
            String oversizeBody = prefix + "a".repeat(exactPad + 1) + suffix;
            assertEquals(512 * 1024 + 1, oversizeBody.length());

            server.enqueue(json(oversizeBody));
            server.enqueue(new MockResponse.Builder().code(200).chunkedBody(oversizeBody, 4096).build());
            server.enqueue(json(exactBody));
            server.enqueue(new MockResponse.Builder().code(401).body("unauthorized").build());
            server.enqueue(json("[1,2,3]"));
            server.enqueue(json("not-json"));

            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), Clock.systemUTC());

            assertEquals(RatingResult.EMPTY, service.fetch(1, "", MediaType.MOVIE, "k"));
            assertEquals(RatingResult.EMPTY, service.fetch(2, "", MediaType.MOVIE, "k"));
            RatingResult exact = service.fetch(3, "", MediaType.MOVIE, "k");
            assertEquals(1, exact.ratings().size());
            assertEquals(RatingSource.MDBLIST, exact.ratings().get(0).source());
            assertEquals(8.6, exact.ratings().get(0).value(), 0.001);

            assertEquals(RatingResult.EMPTY, service.fetch(4, "", MediaType.MOVIE, "k"));
            assertEquals(RatingResult.EMPTY, service.fetch(5, "", MediaType.MOVIE, "k"));
            assertEquals(RatingResult.EMPTY, service.fetch(6, "", MediaType.MOVIE, "k"));
        }
    }

    @Test
    public void handlesHttp429DeltaSecondsHttpDateDefaultCapAndExpiry() throws Exception {
        Instant base = Instant.parse("2026-05-01T12:00:00Z");

        // 1. Delta seconds + expiry
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(new MockResponse.Builder().code(429).addHeader("Retry-After", "120").body("limit").build());
            server.enqueue(json(SAMPLE_BODY));
            MutableClock clock = new MutableClock(base);
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), clock);

            assertEquals(RatingResult.EMPTY, service.fetch(42, "", MediaType.MOVIE, "k"));
            assertEquals(1, server.getRequestCount());

            clock.advance(Duration.ofSeconds(119));
            assertEquals(RatingResult.EMPTY, service.fetch(42, "", MediaType.MOVIE, "k"));
            assertEquals(DetailMetadata.EMPTY, service.fetchDetails(42, "", MediaType.MOVIE, "k", "zh-CN"));
            assertEquals(1, server.getRequestCount());

            clock.advance(Duration.ofSeconds(1));
            assertFalse(service.fetch(42, "", MediaType.MOVIE, "k").ratings().isEmpty());
            assertEquals(2, server.getRequestCount());
        }

        // 2. HTTP-date + expiry
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            String httpDate = DateTimeFormatter.RFC_1123_DATE_TIME.format(base.plusSeconds(180).atOffset(ZoneOffset.UTC));
            server.enqueue(new MockResponse.Builder().code(429).addHeader("Retry-After", httpDate).body("limit").build());
            server.enqueue(json(SAMPLE_BODY));
            MutableClock clock = new MutableClock(base);
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), clock);

            assertEquals(RatingResult.EMPTY, service.fetch(42, "", MediaType.MOVIE, "k"));
            clock.advance(Duration.ofSeconds(179));
            assertEquals(RatingResult.EMPTY, service.fetch(42, "", MediaType.MOVIE, "k"));
            assertEquals(1, server.getRequestCount());

            clock.advance(Duration.ofSeconds(1));
            assertFalse(service.fetch(42, "", MediaType.MOVIE, "k").ratings().isEmpty());
            assertEquals(2, server.getRequestCount());
        }

        // 3. Missing header defaults to 60s; oversized header caps at 600s
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(new MockResponse.Builder().code(429).body("limit").build());
            server.enqueue(new MockResponse.Builder().code(429).addHeader("Retry-After", "9999").body("limit").build());
            server.enqueue(json(SAMPLE_BODY));
            MutableClock clock = new MutableClock(base);
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), clock);

            assertEquals(RatingResult.EMPTY, service.fetch(1, "", MediaType.MOVIE, "k"));
            clock.advance(Duration.ofSeconds(59));
            assertEquals(RatingResult.EMPTY, service.fetch(1, "", MediaType.MOVIE, "k"));
            assertEquals(1, server.getRequestCount());

            clock.advance(Duration.ofSeconds(1));
            assertEquals(RatingResult.EMPTY, service.fetch(1, "", MediaType.MOVIE, "k"));
            assertEquals(2, server.getRequestCount());

            clock.advance(Duration.ofSeconds(599));
            assertEquals(RatingResult.EMPTY, service.fetch(1, "", MediaType.MOVIE, "k"));
            assertEquals(2, server.getRequestCount());

            clock.advance(Duration.ofSeconds(1));
            assertFalse(service.fetch(1, "", MediaType.MOVIE, "k").ratings().isEmpty());
            assertEquals(3, server.getRequestCount());
        }

        // 4. Retry-After edge cases: past date, zero, negative, garbage -> 60s; distant HTTP-date -> 600s cap
        long nowMs = base.toEpochMilli();
        String pastDate = DateTimeFormatter.RFC_1123_DATE_TIME.format(base.minusSeconds(30).atOffset(ZoneOffset.UTC));
        String farFutureDate = DateTimeFormatter.RFC_1123_DATE_TIME.format(base.plusSeconds(7200).atOffset(ZoneOffset.UTC));
        assertEquals(60_000L, MdblistService.parseRetryAfterMillis(pastDate, nowMs));
        assertEquals(60_000L, MdblistService.parseRetryAfterMillis("0", nowMs));
        assertEquals(60_000L, MdblistService.parseRetryAfterMillis("-15", nowMs));
        assertEquals(60_000L, MdblistService.parseRetryAfterMillis("not-a-date", nowMs));
        assertEquals(600_000L, MdblistService.parseRetryAfterMillis(farFutureDate, nowMs));
    }

    @Test
    public void logsNeverLeakApiKeyRawUrlOrExceptionMessage() throws Exception {
        Logger logger = Logger.getLogger(MdblistService.class.getName());
        List<String> messages = Collections.synchronizedList(new ArrayList<>());
        Handler handler = new Handler() {
            @Override public void publish(LogRecord record) { if (record.getMessage() != null) messages.add(record.getMessage()); }
            @Override public void flush() {}
            @Override public void close() {}
        };
        Level prev = logger.getLevel();
        logger.setLevel(Level.ALL);
        logger.addHandler(handler);
        String secret = "superSecretMdblistKey987654";
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(new MockResponse.Builder().code(401).body("denied").build());
            server.enqueue(new MockResponse.Builder().code(429).addHeader("Retry-After", "60").build());
            MdblistService service = new MdblistService(server.url("/").toString(), testClient(), Clock.systemUTC());
            assertEquals(RatingResult.EMPTY, service.fetch(10, "", MediaType.MOVIE, secret));
            assertEquals(RatingResult.EMPTY, service.fetch(11, "", MediaType.MOVIE, secret));
            // Closed server triggers IOException with URL/host details in message
            String deadUrl = server.url("/").toString();
            server.close();
            MdblistService deadService = new MdblistService(deadUrl, testClient(), Clock.systemUTC());
            assertEquals(RatingResult.EMPTY, deadService.fetch(12, "", MediaType.MOVIE, secret));
        } finally {
            logger.removeHandler(handler);
            logger.setLevel(prev);
        }
        for (String msg : messages) {
            assertFalse("Log leaked secret key: " + msg, msg.contains(secret));
            assertFalse("Log leaked apikey query: " + msg, msg.toLowerCase().contains("apikey="));
            assertFalse("Log leaked raw http url: " + msg, msg.contains("http://") || msg.contains("https://"));
        }
    }
}
