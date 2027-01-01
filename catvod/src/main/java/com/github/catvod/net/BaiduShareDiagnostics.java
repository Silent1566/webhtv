package com.github.catvod.net;

import com.github.catvod.crawler.DebugLogStore;
import com.github.catvod.crawler.SpiderDebug;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import okhttp3.Call;
import okhttp3.EventListener;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.Response;

final class BaiduShareDiagnostics extends EventListener {
    private static final String TAG = "http-bd";
    private final Consumer<String> log;
    private final String id;
    private final long start = System.nanoTime();
    private String stage;

    static EventListener forCall(Call call) {
        if (!DebugLogStore.acceptsTag(TAG)) return NONE;
        return create(call, message -> SpiderDebug.log(TAG, message));
    }

    static EventListener create(Call call, Consumer<String> log) {
        String stage = stage(call.request().url());
        return stage == null ? NONE : new BaiduShareDiagnostics(call, stage, log);
    }

    private BaiduShareDiagnostics(Call call, String stage, Consumer<String> log) {
        this.log = log;
        this.stage = stage;
        this.id = Integer.toHexString(System.identityHashCode(call));
    }

    // Only fixed endpoint labels. Never copy URLs, response data or request headers into logs.
    private static String stage(HttpUrl url) {
        if (!url.host().equals("pan.baidu.com")) return null;
        if (ProxyRedirectInterceptor.isBaiduShare(url)) return "share";
        return switch (url.encodedPath()) {
            case "/share/init" -> "init";
            case "/share/verify" -> "verify";
            case "/share/list" -> "list";
            case "/share/link" -> "link";
            default -> null;
        };
    }

    private void record(String event) {
        long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        log.accept("call=" + id + " stage=" + stage + " ms=" + ms + " " + event);
    }

    @Override public void callStart(Call call) {
        record("start");
    }

    @Override public void requestHeadersEnd(Call call, Request request) {
        String next = stage(request.url());
        stage = next == null ? "other" : next;
        String method = request.method();
        record("sent method=" + (method.equals("POST") || method.equals("GET") ? method : "other"));
    }

    @Override public void responseHeadersEnd(Call call, Response response) {
        MediaType type = MediaType.parse(response.header("Content-Type", ""));
        String format = type == null ? "unknown" : switch (type.subtype()) {
            case "json" -> "json";
            case "html" -> "html";
            case "plain" -> "plain";
            default -> "other";
        };
        record("status=" + response.code() + " type=" + format + " redirect=" + response.isRedirect());
    }

    @Override public void callFailed(Call call, IOException error) {
        record("failed error=" + OkHttpLogPolicy.errorChain(error));
    }

    @Override public void callEnd(Call call) {
        record("end");
    }
}
