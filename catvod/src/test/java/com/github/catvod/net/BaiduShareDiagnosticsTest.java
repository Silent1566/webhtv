package com.github.catvod.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;

public class BaiduShareDiagnosticsTest {
    private final List<String> events = new ArrayList<>();

    private OkHttpClient.Builder client() {
        return new OkHttpClient.Builder().proxy(java.net.Proxy.NO_PROXY)
                .eventListenerFactory(call -> BaiduShareDiagnostics.create(call, events::add));
    }

    @Test public void recordsBothHopsWithoutLeakingOrReadingPayload() throws Exception {
        try (MockWebServer server = new MockWebServer()) {
            server.start();
            server.enqueue(new MockResponse().setResponseCode(302).setHeader("Location", "/share/init?surl=private"));
            server.enqueue(new MockResponse().setHeader("Content-Type", "text/html; charset=utf-8")
                    .setHeader("Set-Cookie", "private").setBody("private payload"));
            OkHttpClient http = client().dns(host -> List.of(InetAddress.getLoopbackAddress())).build();
            Request request = new Request.Builder().url(server.url("/s/private?pwd=private").newBuilder()
                    .host("pan.baidu.com").build()).header("Cookie", "private").build();
            try (Response response = http.newCall(request).execute()) {
                assertEquals("private payload", response.body().string());
            }
            String log = String.join("\n", events);
            assertTrue(log, log.contains("stage=share") && log.contains("status=302"));
            assertTrue(log, log.contains("stage=init") && log.contains("status=200") && log.contains("type=html"));
            assertFalse(log, log.contains("private") || log.contains("pwd") || log.contains("baidu.com"));
        }
    }

    @Test public void reportsFailureClassButNotExceptionTextAndIgnoresUnrelatedCalls() {
        OkHttpClient http = client().dns(host -> { throw new UnknownHostException("private"); }).build();
        for (String url : List.of("https://pan.baidu.com.example/share/verify", "https://pan.baidu.com/other",
                "https://pan.baidu.com/share/verify?pwd=private")) {
            assertTrue(events.isEmpty());
            Request request = new Request.Builder().url(url).build();
            assertThrows(IOException.class, () -> http.newCall(request).execute());
        }
        String log = String.join("\n", events);
        assertTrue(log, log.contains("stage=verify") && log.contains("UnknownHostException"));
        assertFalse(log, log.contains("private"));
    }
}
