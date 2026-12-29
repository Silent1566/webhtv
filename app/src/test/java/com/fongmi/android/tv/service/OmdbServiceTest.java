package com.fongmi.android.tv.service;
import com.fongmi.android.tv.metadata.DetailMetadata.Rating;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingResult;
import com.fongmi.android.tv.metadata.DetailMetadata.RatingSource;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import org.junit.Test;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public class OmdbServiceTest {
    @Test public void validatesRequestAndResponseIdentityBeforeReturningRatings() throws Exception {
        AtomicInteger requests = new AtomicInteger();
        AtomicReference<String> body = new AtomicReference<>("{\"Response\":\"True\",\"imdbID\":\"tt9999999\",\"imdbRating\":\"8.1\"}");
        ServerSocket server = new ServerSocket();
        server.bind(new InetSocketAddress("127.0.0.1", 0));
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread worker = new Thread(() -> {
            while (!server.isClosed()) {
                try (var socket = server.accept()) {
                    socket.setSoTimeout(5000);
                    BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                    for (String line; (line = reader.readLine()) != null && !line.isEmpty(); ) { }
                    requests.incrementAndGet();
                    byte[] bytes = body.get().getBytes(StandardCharsets.UTF_8);
                    var out = socket.getOutputStream();
                    out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: " + bytes.length + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    out.write(bytes);
                    out.flush();
                } catch (Exception e) {
                    if (!server.isClosed()) failure.compareAndSet(null, e);
                    return;
                }
            }
        }, "omdb-test-http");
        worker.setDaemon(true);
        worker.start();
        try {
            String url = "http://127.0.0.1:" + server.getLocalPort() + "/";
            assertNull(OmdbService.fetch(url, "tt1234567", ""));
            assertNull(OmdbService.fetch(url, "1234567", "key123"));
            assertEquals(0, requests.get());
            assertNull(OmdbService.fetch(url, "tt1234567", "key123"));
            assertEquals(1, requests.get());
            body.set("{\"Response\":\"False\",\"imdbID\":\"tt1234568\",\"imdbRating\":\"8.1\"}");
            assertNull(OmdbService.fetch(url, "tt1234568", "key123"));
            body.set("{\"Response\":\"True\",\"imdbID\":\"tt1234569\",\"imdbRating\":\"8.1\",\"Metascore\":\"80\",\"Ratings\":[{\"Source\":\"Rotten Tomatoes\",\"Value\":\"90%\"}]}");
            JsonObject first = OmdbService.fetch(url, "tt1234569", "key123");
            assertEquals(8.1, OmdbService.rating(first), 0.001);
            first.remove("Ratings");
            JsonObject second = OmdbService.fetch(url, "tt1234569", "key123");
            assertEquals("80", second.get("Metascore").getAsString());
            assertEquals("90%", second.getAsJsonArray("Ratings").get(0).getAsJsonObject().get("Value").getAsString());
            assertEquals(3, requests.get());
        } finally { server.close(); worker.join(6000); }
        assertFalse("HTTP fixture stopped", worker.isAlive());
        assertNull(failure.get());
    }
    @Test public void acceptsOnlyFiniteNumericRatingsWithinTenPointScale() {
        for (String value : new String[]{"N/A", "NaN", "Infinity", "-1", "10.1", "junk", ""}) {
            JsonObject json = new JsonObject(); json.addProperty("imdbRating", value);
            assertNull(value, OmdbService.rating(json));
        }
        assertNull(OmdbService.rating(null));
        assertEquals(0, OmdbService.rating(JsonParser.parseString("{\"imdbRating\":0}").getAsJsonObject()), 0);
        assertEquals(10, OmdbService.rating(JsonParser.parseString("{\"imdbRating\":10}").getAsJsonObject()), 0);
    }

    @Test public void parsesMultiPlatformRatingsVotesAndKeepsLegacyRatingCompatible() {
        JsonObject json = JsonParser.parseString("{"
                + "\"Response\":\"True\","
                + "\"imdbID\":\"tt1375666\","
                + "\"imdbRating\":\"8.8\","
                + "\"imdbVotes\":\"2,500,000\","
                + "\"Metascore\":\"74\","
                + "\"Ratings\":[{\"Source\":\"Rotten Tomatoes\",\"Value\":\"87%\"},{\"Source\":\"Metacritic\",\"Value\":\"74/100\"}]"
                + "}").getAsJsonObject();
        assertEquals(8.8, OmdbService.rating(json), 0.001);
        RatingResult result = OmdbService.ratings(json);
        assertEquals(3, result.ratings().size());
        Rating imdb = result.ratings().stream().filter(r -> r.source() == RatingSource.IMDB).findFirst().orElseThrow();
        Rating rt = result.ratings().stream().filter(r -> r.source() == RatingSource.ROTTEN_TOMATOES).findFirst().orElseThrow();
        Rating mc = result.ratings().stream().filter(r -> r.source() == RatingSource.METACRITIC).findFirst().orElseThrow();
        assertEquals(8.8, imdb.value(), 0.001);
        assertEquals(10, imdb.scale());
        assertEquals(2500000L, imdb.votes());
        assertEquals("https://www.imdb.com/title/tt1375666", imdb.url());
        assertEquals(87.0, rt.value(), 0.001);
        assertEquals(100, rt.scale());
        assertEquals(74.0, mc.value(), 0.001);
        assertEquals(100, mc.scale());
        assertEquals(RatingResult.EMPTY, OmdbService.ratings(null));
    }
}
