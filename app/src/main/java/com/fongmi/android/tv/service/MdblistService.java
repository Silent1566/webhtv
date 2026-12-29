package com.fongmi.android.tv.service;

import com.fongmi.android.tv.metadata.DetailMetadata;
import com.fongmi.android.tv.metadata.DetailMetadata.MediaType;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingResult;
import com.fongmi.android.tv.metadata.MdblistMetadataParser;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** Bounded MDBList snapshots with a shared success cache, in-flight deduplication and 429 cooldown. */
public final class MdblistService {
    private static final Logger LOG = Logger.getLogger(MdblistService.class.getName());
    private static final Pattern LANGUAGE = Pattern.compile("[a-z]{2,3}(?:-[A-Z][a-z]{3})?(?:-[A-Z]{2}|-[0-9]{3})?");
    private static final String DEFAULT_BASE_URL = "https://api.mdblist.com";
    private static final int MAX_BODY_BYTES = 512 * 1024;
    private static final int CACHE_CAPACITY = 128;
    private static final long CACHE_TTL_MILLIS = 86_400_000L;
    private static final long DEFAULT_COOLDOWN_MILLIS = 60_000L;
    private static final long MAX_COOLDOWN_MILLIS = 600_000L;
    private static final DateTimeFormatter RFC_850_FORMATTER = DateTimeFormatter.ofPattern("EEEE, dd-MMM-yy HH:mm:ss zzz", Locale.US);
    private static final DateTimeFormatter ASCTIME_FORMATTER = DateTimeFormatter.ofPattern("EEE MMM  d HH:mm:ss yyyy", Locale.US);
    private static final DateTimeFormatter ASCTIME_TWO_DIGIT_FORMATTER = DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss yyyy", Locale.US);

    private static final OkHttpClient DEFAULT_CLIENT = new OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .callTimeout(10, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build();

    private record Route(String provider, String mediaType, String id) {
        String pathKey() { return provider + "/" + mediaType + "/" + id; }
    }

    private record CacheKey(String keyFingerprint, MediaType mediaType, String routePath, String language) {}
    private record CachedEntry(DetailMetadata result, long expiresAtMillis) {}

    private final HttpUrl baseUrl;
    private final OkHttpClient client;
    private final Clock clock;
    private final Object stateLock = new Object();
    private final Map<CacheKey, CachedEntry> cache = new LinkedHashMap<>(16, 0.75f, true);
    private final Map<CacheKey, CompletableFuture<DetailMetadata>> inFlight = new HashMap<>();
    private long cooldownUntilMillis;

    public MdblistService() {
        this(DEFAULT_BASE_URL, DEFAULT_CLIENT, Clock.systemUTC());
    }

    MdblistService(String baseUrl, OkHttpClient client, Clock clock) {
        this.baseUrl = parseBaseUrl(baseUrl);
        OkHttpClient chosen = client == null ? DEFAULT_CLIENT : client;
        this.client = (chosen.followRedirects() || chosen.followSslRedirects())
                ? chosen.newBuilder().followRedirects(false).followSslRedirects(false).build()
                : chosen;
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public RatingResult fetch(int tmdbId, String imdbId, MediaType mediaType, String apiKey) {
        DetailMetadata details = fetchDetails(tmdbId, imdbId, mediaType, apiKey, "");
        return details.ratings().isEmpty() && details.ratingLinks().isEmpty() ? RatingResult.EMPTY
                : new RatingResult(details.ratings(), details.ratingLinks());
    }

    public DetailMetadata fetchDetails(int tmdbId, String imdbId, MediaType mediaType, String apiKey, String language) {
        if (baseUrl == null) return DetailMetadata.EMPTY;
        String key = sanitizeApiKey(apiKey);
        if (key.isEmpty()) return DetailMetadata.EMPTY;

        MediaType type = mediaType == null ? MediaType.UNKNOWN : mediaType;
        Route route = resolveRoute(tmdbId, imdbId, type);
        if (route == null) return DetailMetadata.EMPTY;

        String lang = DetailMetadata.text(language);
        if (!LANGUAGE.matcher(lang).matches()) lang = "";
        CacheKey cacheKey = new CacheKey(fingerprint(key), type, route.pathKey(), lang);
        CompletableFuture<DetailMetadata> existing;
        CompletableFuture<DetailMetadata> owned = null;

        synchronized (stateLock) {
            long now = clock.millis();
            CachedEntry cached = cache.get(cacheKey);
            if (cached != null) {
                if (now < cached.expiresAtMillis()) return cached.result();
                cache.remove(cacheKey);
            }
            if (cooldownUntilMillis > 0L) {
                if (now < cooldownUntilMillis) return DetailMetadata.EMPTY;
                cooldownUntilMillis = 0L;
            }
            existing = inFlight.get(cacheKey);
            if (existing == null) {
                owned = new CompletableFuture<>();
                inFlight.put(cacheKey, owned);
            }
        }

        if (existing != null) {
            try {
                return existing.get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return DetailMetadata.EMPTY;
            } catch (Exception e) {
                return DetailMetadata.EMPTY;
            }
        }

        DetailMetadata result = DetailMetadata.EMPTY;
        try {
            result = executeRequest(route, type, key, lang);
        } finally {
            synchronized (stateLock) {
                if (inFlight.get(cacheKey) == owned) inFlight.remove(cacheKey);
                if (!DetailMetadata.EMPTY.equals(result)) {
                    cache.put(cacheKey, new CachedEntry(result, clock.millis() + CACHE_TTL_MILLIS));
                    while (cache.size() > CACHE_CAPACITY) {
                        cache.remove(cache.keySet().iterator().next());
                    }
                }
            }
            owned.complete(result);
        }
        return result;
    }

    private DetailMetadata executeRequest(Route route, MediaType type, String key, String language) {
        HttpUrl.Builder url = baseUrl.newBuilder()
                .addPathSegment(route.provider())
                .addPathSegment(route.mediaType())
                .addPathSegment(route.id())
                .addPathSegment("")
                .addQueryParameter("apikey", key);
        if (!language.isEmpty()) url.addQueryParameter("lang", language);
        Request request = new Request.Builder()
                .url(url.build())
                .header("Accept", "application/json")
                .get()
                .build();
        try (Response response = client.newCall(request).execute()) {
            int code = response.code();
            if (code == 429) {
                long now = clock.millis();
                long delayMs = parseRetryAfterMillis(response.header("Retry-After"), now);
                synchronized (stateLock) {
                    cooldownUntilMillis = Math.max(cooldownUntilMillis, now + delayMs);
                }
                LOG.warning("MDBList rate limited (HTTP 429), cooldown " + (delayMs / 1000L) + "s");
                return DetailMetadata.EMPTY;
            }
            if (code < 200 || code >= 300) {
                LOG.warning("MDBList request failed with HTTP " + code);
                return DetailMetadata.EMPTY;
            }
            String body = readBoundedUtf8(response.body());
            if (body == null || body.isBlank()) {
                LOG.warning("MDBList response empty or exceeded size limit");
                return DetailMetadata.EMPTY;
            }
            JsonElement parsed = JsonParser.parseString(body);
            if (parsed == null || !parsed.isJsonObject()) {
                LOG.warning("MDBList response is not a JSON object");
                return DetailMetadata.EMPTY;
            }
            return MdblistMetadataParser.parse(parsed.getAsJsonObject(), type);
        } catch (Exception e) {
            LOG.warning("MDBList request error: " + e.getClass().getSimpleName());
            return DetailMetadata.EMPTY;
        }
    }

    private static Route resolveRoute(int tmdbId, String imdbId, MediaType type) {
        if (tmdbId > 0 && type != MediaType.UNKNOWN) {
            return new Route("tmdb", type == MediaType.TV ? "show" : "movie", String.valueOf(tmdbId));
        }
        String cleanImdb = imdbId == null ? "" : imdbId.trim();
        if (OmdbService.validId(cleanImdb)) {
            return new Route("imdb", "any", cleanImdb);
        }
        return null;
    }

    private static String sanitizeApiKey(String raw) {
        if (raw == null) return "";
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > 256) return "";
        if (trimmed.codePoints().anyMatch(cp -> Character.isISOControl(cp) || Character.isWhitespace(cp))) return "";
        return trimmed;
    }

    private static HttpUrl parseBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) return null;
        HttpUrl parsed = HttpUrl.parse(raw.trim());
        if (parsed == null) return null;
        if (!"http".equalsIgnoreCase(parsed.scheme()) && !"https".equalsIgnoreCase(parsed.scheme())) return null;
        if (parsed.host().isEmpty()) return null;
        return parsed;
    }

    private static String readBoundedUtf8(ResponseBody body) throws IOException {
        if (body == null) return null;
        long declared = body.contentLength();
        if (declared > MAX_BODY_BYTES) return null;
        try (InputStream in = body.byteStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(
                    declared > 0 ? (int) Math.min(declared, MAX_BODY_BYTES) : 4096);
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_BODY_BYTES) return null;
                out.write(buffer, 0, read);
            }
            // The Charset overload is unavailable on older Android versions.
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    static long parseRetryAfterMillis(String header, long nowMillis) {
        if (header == null) return DEFAULT_COOLDOWN_MILLIS;
        String text = header.trim();
        if (text.isEmpty()) return DEFAULT_COOLDOWN_MILLIS;
        if (text.matches("^[0-9]+$")) {
            if (text.length() > 10) return MAX_COOLDOWN_MILLIS;
            long seconds = Long.parseLong(text);
            if (seconds <= 0L) return DEFAULT_COOLDOWN_MILLIS;
            return Math.min(seconds * 1000L, MAX_COOLDOWN_MILLIS);
        }
        if (text.matches("^-[0-9]+$")) return DEFAULT_COOLDOWN_MILLIS;
        Instant target = parseHttpDate(text);
        if (target == null) return DEFAULT_COOLDOWN_MILLIS;
        long diff = target.toEpochMilli() - nowMillis;
        if (diff <= 0L) return DEFAULT_COOLDOWN_MILLIS;
        return Math.min(diff, MAX_COOLDOWN_MILLIS);
    }

    private static Instant parseHttpDate(String text) {
        for (DateTimeFormatter formatter : new DateTimeFormatter[]{
                DateTimeFormatter.RFC_1123_DATE_TIME, RFC_850_FORMATTER, ASCTIME_TWO_DIGIT_FORMATTER, ASCTIME_FORMATTER}) {
            try {
                return ZonedDateTime.parse(text, formatter).toInstant();
            } catch (DateTimeParseException ignored) {
                try {
                    return java.time.LocalDateTime.parse(text, formatter).toInstant(java.time.ZoneOffset.UTC);
                } catch (DateTimeParseException ignoredAgain) {
                    // Try next format
                }
            }
        }
        return null;
    }

    private static String fingerprint(String apiKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(apiKey.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
