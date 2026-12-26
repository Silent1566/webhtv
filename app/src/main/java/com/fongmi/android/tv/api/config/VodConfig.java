package com.fongmi.android.tv.api.config;

import android.text.TextUtils;

import androidx.appcompat.app.AlertDialog;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.CatSource;
import com.fongmi.android.tv.api.CspWarmup;
import com.fongmi.android.tv.api.Decoder;
import com.fongmi.android.tv.api.TmdbSourceCredentialIngress;
import com.fongmi.android.tv.api.loader.BaseLoader;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Depot;
import com.fongmi.android.tv.bean.GroupRule;
import com.fongmi.android.tv.bean.HlsAdRule;
import com.fongmi.android.tv.bean.Parse;
import com.fongmi.android.tv.bean.Rule;
import com.fongmi.android.tv.bean.Service;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.TmdbConfig;
import com.fongmi.android.tv.event.ConfigEvent;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.impl.Callback;
import com.fongmi.android.tv.setting.CustomCspSetting;
import com.fongmi.android.tv.setting.InterfaceFailoverPolicy;
import com.fongmi.android.tv.setting.InterfaceFailoverState;
import com.fongmi.android.tv.setting.InterfaceOrderStore;
import com.fongmi.android.tv.setting.GroupRuleConfig;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.theme.WebHtvAlertDialogBuilder;
import com.fongmi.android.tv.utils.Download;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;
import com.fongmi.android.tv.utils.Task;
import com.fongmi.android.tv.utils.UrlUtil;
import com.fongmi.android.tv.web.ext.WebHomeExtensionRegistry;
import com.github.catvod.bean.Doh;
import com.github.catvod.bean.Header;
import com.github.catvod.bean.Proxy;
import com.github.catvod.crawler.SpiderDebug;
import com.github.catvod.utils.Json;
import com.github.catvod.utils.Path;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.stream.Collectors;

public class VodConfig extends BaseConfig {

    private static final String TAG = VodConfig.class.getSimpleName();
    private static final AtomicLong CACHE_TMP_SEQ = new AtomicLong();
    private static final ThreadLocal<BooleanSupplier> CACHE_COMMIT_GUARD = new ThreadLocal<>();

    private final Object cacheWriteLock = new Object();
    private final ConcurrentHashMap<String, Integer> cacheMaxPublishedTaskId = new ConcurrentHashMap<>();
    private final ThreadLocal<RemoteRequest> currentRequest = new ThreadLocal<>();

    private static final class RemoteRequest {
        final String tag;
        String url;

        RemoteRequest(String tag) { this.tag = tag; }
    }

    private record RemoteConfig(String json, String candidateKey) {}

    private Site home;
    private String wall;
    private Parse parse;
    private List<Doh> doh;
    private List<Rule> rules;
    private List<HlsAdRule> hlsRules;
    private List<Site> sites;
    private List<String> ads;
    private List<String> flags;
    private List<Parse> parses;
    private volatile FailoverRound failoverRound;
    private volatile AlertDialog failoverDialog;

    private static final class PreparedVodConfig {
        final JsonObject injectedObject;
        final List<Header> headers;
        final List<Proxy> proxy;
        final List<Rule> rules;
        final List<HlsAdRule> hlsRules;
        final List<GroupRule> groupRules;
        final List<Doh> doh;
        final List<String> flags;
        final List<String> hosts;
        final List<String> ads;
        final List<Site> sites;
        final Site home;
        final List<Parse> parses;
        final Parse parse;
        final String spider;
        final String wall;
        final String logo;
        final String notice;
        final String danmaku;
        final Service service;
        final boolean hasLives;
        final Config liveConfig;
        final boolean hasWall;
        final Config wallConfig;
        int preparedJarEpoch;

        PreparedVodConfig(JsonObject injectedObject, List<Header> headers, List<Proxy> proxy, List<Rule> rules, List<HlsAdRule> hlsRules, List<GroupRule> groupRules, List<Doh> doh, List<String> flags, List<String> hosts, List<String> ads, List<Site> sites, Site home, List<Parse> parses, Parse parse, String spider, String wall, String logo, String notice, String danmaku, boolean hasLives, Config liveConfig, boolean hasWall, Config wallConfig) {
            this.injectedObject = injectedObject;
            this.headers = headers;
            this.proxy = proxy;
            this.rules = rules;
            this.hlsRules = hlsRules;
            this.groupRules = groupRules;
            this.doh = doh;
            this.flags = flags;
            this.hosts = hosts;
            this.ads = ads;
            this.sites = sites;
            this.home = home;
            this.parses = parses;
            this.parse = parse;
            this.spider = spider;
            this.wall = wall;
            this.logo = logo;
            this.notice = notice;
            this.danmaku = danmaku;
            this.service = Service.objectFrom(injectedObject.get("service"));
            this.hasLives = hasLives;
            this.liveConfig = liveConfig;
            this.hasWall = hasWall;
            this.wallConfig = wallConfig;
        }
    }

    public static VodConfig get() {
        return Loader.INSTANCE;
    }

    public static int getCid() {
        return get().getConfig().getId();
    }

    public static String getUrl() {
        return get().getConfig().getUrl();
    }

    public static String getDesc() {
        return get().getConfig().getDesc();
    }

    public static int getHomeIndex() {
        return get().getSites().indexOf(get().getHome());
    }

    public Service getService() {
        return config == null ? Service.EMPTY : config.getService();
    }

    public static boolean hasParse() {
        return !get().getParses().isEmpty();
    }

    public static void load(Config config, Callback callback) {
        get().startNewLoad(config, callback, "vod-config-load");
    }

    public static void selectConfig(Config config, Callback callback) {
        if (config == null) return;
        get().startNewLoad(config, callback, "vod-config-select");
    }

    public static void cancelFailover() {
        get().stopFailover();
    }

    private void startNewLoad(Config config, Callback callback, String reason) {
        abandonFailover();
        clear(reason).config(config);
        super.load(callback);
    }

    @Override
    public void load(Callback callback) {
        abandonFailover();
        super.load(callback);
    }

    private void loadFailoverAttempt(Config config, Callback callback) {
        clear("vod-config-failover").config(config);
        super.load(callback);
    }

    public VodConfig init() {
        return config(Config.vod());
    }

    public VodConfig config(Config config) {
        synchronized (stateLock) {
            if (config != null) SubscriptionTmdbCredentialStore.beginSubscription(config.getId(), config.getUrl(), "vod-config");
            this.config = config;
        }
        return this;
    }

    public VodConfig clear() {
        return clear(null);
    }

    public VodConfig clear(String reason) {
        synchronized (stateLock) {
            invalidateTasksLocked();
            if (config != null) config.setService(Service.EMPTY);
            ads = null;
            doh = null;
            home = null;
            wall = null;
            parse = null;
            sites = null;
            flags = null;
            rules = null;
            hlsRules = null;
            parses = null;
        }
        if (reason == null) clearExternalResources();
        else clearExternalResources(reason);
        return this;
    }

    protected void clearExternalResources() {
        clearExternalResources("vod-config-clear");
    }

    private void clearExternalResources(String reason) {
        WebHomeExtensionRegistry.get().setGlobalSources(null, "");
        BaseLoader.get().clear(reason);
        RuleConfig.get().invalidate();
        HlsRuleConfig.invalidate();
        GroupRuleConfig.setInterfaceRules(List.of());
    }

    @Override
    protected String getTag() {
        return TAG;
    }

    @Override
    protected Config defaultConfig() {
        return Config.vod();
    }

    @Override
    protected void postEvent() {
        if (failoverRound != null) return;
        super.postEvent();
        ConfigEvent.vod();
    }

    @Override
    protected void load(int id, Config config) throws Throwable {
        loadWithGeneration(id, config, true);
    }

    @Override
    protected void load(Config config) throws Throwable {
        loadWithGeneration(0, config, false);
    }

    public void loadOriginConfig(Config origin) throws Throwable {
        if (!com.fongmi.android.tv.playback.origin.OriginSessionBootstrap.isWorker()
                || com.fongmi.android.tv.playback.origin.OriginSessionBootstrap.storage() == null) {
            throw new IllegalStateException("ISOLATION_ERROR: private origin context required");
        }
        setOriginPrivateLoad(true);
        config(origin);
        beforeLoad();
        load(origin);
    }

    private static boolean isLocalConfig(String value) {
        if (TextUtils.isEmpty(value)) return false;
        String trimmed = value.trim();
        if (trimmed.startsWith("file:")) return true;
        return !trimmed.contains("://");
    }

    private static void acceptSubscriptionCredential(String candidateApiKey, Config config) {
        if (candidateApiKey == null || candidateApiKey.isEmpty() || config == null) {
            SpiderDebug.log("tmdb-credential", "config-candidate skip candidate=%s config=%s", candidateApiKey != null && !candidateApiKey.isEmpty(), config != null);
            return;
        }
        boolean userReady = TmdbConfig.objectFrom(Setting.getTmdbConfig()).isReady();
        SubscriptionTmdbCredentialStore.Scope scope = SubscriptionTmdbCredentialStore.currentScope();
        boolean urlMatch = scope.isAvailable() && scope.getConfigUrl().equals(normalizeConfigUrl(config.getUrl()));
        SpiderDebug.log("tmdb-credential", "config-candidate present=true userReady=%s scopeAvailable=%s scopeId=%d configId=%d urlMatch=%s",
                userReady, scope.isAvailable(), scope.getConfigId(), config.getId(), urlMatch);
        if (userReady) {
            SubscriptionTmdbCredentialStore.discardCredential();
            return;
        }
        if (!scope.isAvailable() || scope.getConfigId() != config.getId() || !scope.getConfigUrl().equals(normalizeConfigUrl(config.getUrl()))) return;
        if (TmdbConfig.objectFrom(Setting.getTmdbConfig()).isReady()) {
            SubscriptionTmdbCredentialStore.discardCredential();
            return;
        }
        boolean accepted = SubscriptionTmdbCredentialStore.accept(candidateApiKey, scope.getConfigId(), scope.getConfigUrl(),
                scope.getEpoch(), "subscription-config", config.getUrl());
        SpiderDebug.log("tmdb-credential", "config-candidate accept=%s epoch=%d", accepted, scope.getEpoch());
    }

    private static String normalizeConfigUrl(String value) {
        String normalized = value == null ? "" : value.trim();
        while (normalized.endsWith("/")) normalized = normalized.substring(0, normalized.length() - 1);
        return normalized;
    }

    @Override
    protected void reportLoadError(Config target, Throwable error, Callback callback) {
        if (target == null || isEmptyText(target.getUrl())) callback.noConfig();
        else onConfigFailure(target, callback, error);
    }

    private void loadWithGeneration(int id, Config config, boolean enforceGeneration) throws Throwable {
        String httpTag = taskHttpTag(id);
        File cacheFile = configCacheFile(config.getUrl());
        try {
            RemoteConfig remote = fetchRemoteJsonWithTag(config, httpTag);
            String json = remote.json();
            if (enforceGeneration && !isActiveTask(id, config)) return;
            JsonObject object = parseAndValidateVodObject(json);
            if (object.has("urls")) {
                parseDepot(id, config, object, enforceGeneration);
                return;
            }
            Object staged = stageValidatedConfig(id, config, object, enforceGeneration, httpTag);
            boolean committed = false;
            synchronized (stateLock) {
                if (enforceGeneration && !isActiveTask(id, config)) return;
                commitValidatedConfigLocked(config, object, staged);
                committed = true;
                if (!isEmptyText(remote.candidateKey())) acceptSubscriptionCredential(remote.candidateKey(), config);
            }
            if (committed) {
                finishCommittedConfig(id, config, object, staged, enforceGeneration);
                publishCacheIfActive(id, config, enforceGeneration, cacheFile, json);
            }
        } catch (Throwable e) {
            if (isCanceled(e)) throw e;
            if (cacheFile != null && cacheFile.isFile() && cacheFile.length() > 0) {
                if (enforceGeneration && !isActiveTask(id, config)) return;
                try {
                    String cached = readUtf8(cacheFile);
                    JsonObject cachedObj = parseAndValidateVodObject(cached);
                    if (!cachedObj.has("urls")) {
                        Object staged = stageValidatedConfig(id, config, cachedObj, enforceGeneration, httpTag);
                        boolean committed = false;
                        synchronized (stateLock) {
                            if (enforceGeneration && !isActiveTask(id, config)) return;
                            commitValidatedConfigLocked(config, cachedObj, staged);
                            committed = true;
                        }
                        if (committed) {
                            finishCommittedConfig(id, config, cachedObj, staged, enforceGeneration);
                        }
                        return;
                    }
                } catch (Throwable ignored) {
                }
            }
            throw e;
        }
    }

    public void startupLoad(Callback callback) {
        if (isLoaded()) {
            postUi(callback::success);
            return;
        }
        Config target;
        synchronized (stateLock) {
            if (this.config == null) this.config = defaultConfig();
            target = this.config;
        }
        if (target == null || isEmptyText(target.getUrl())) {
            load(callback);
            return;
        }
        File cacheFile = configCacheFile(target.getUrl());
        if (cacheFile == null || !cacheFile.isFile() || cacheFile.length() <= 0) {
            load(callback);
            return;
        }
        beforeLoad();
        synchronized (stateLock) {
            if (this.config == null) this.config = target;
            int id = beginTaskLocked(target);
            submitManagedTaskLocked(() -> runStartupLoad(id, target, cacheFile, callback));
        }
        callback.start();
    }

    private void runStartupLoad(int id, Config target, File cacheFile, Callback callback) {
        if (!isActiveTask(id, target)) return;
        String httpTag = taskHttpTag(id);
        startServer();
        String cached;
        JsonObject cachedObj;
        try {
            cached = readUtf8(cacheFile);
            cachedObj = parseAndValidateVodObject(cached);
            if (cachedObj.has("urls")) throw new IllegalArgumentException("Depot json is not cacheable");
        } catch (Throwable ignored) {
            if (isActiveTask(id, target)) loadConfig(id, target, callback);
            return;
        }
        boolean appliedCache = false;
        Object cachedStaged = null;
        try {
            cachedStaged = stageValidatedConfig(id, target, cachedObj, true, httpTag);
            synchronized (stateLock) {
                if (!isActiveTask(id, target)) return;
                commitValidatedConfigLocked(target, cachedObj, cachedStaged);
                appliedCache = true;
            }
        } catch (Throwable ignored) {
        }
        if (!appliedCache) {
            if (isActiveTask(id, target)) loadConfig(id, target, callback);
            return;
        }
        finishCommittedConfig(id, target, cachedObj, cachedStaged, true);
        if (!publishConfigRecord(id, target)) return;
        signalFirstResult(id);
        onLoadSuccess();
        postUi(() -> {
            if (isActiveTask(id)) callback.success();
        });
        if (isActiveTask(id)) postEvent();

        try {
            if (!isActiveTask(id, target)) return;
            RemoteConfig remote = fetchRemoteJsonWithTag(target, httpTag);
            String fresh = remote.json();
            if (!isActiveTask(id, target)) return;
            if (!isEmptyText(fresh) && !md5String(fresh).equals(md5String(cached))) {
                JsonObject freshObj = parseAndValidateVodObject(fresh);
                if (freshObj.has("urls")) {
                    parseDepot(id, target, freshObj, true);
                    Config effective = getActiveTaskConfig(id);
                    if (effective != null && publishConfigRecord(id, effective)) {
                        onLoadSuccess();
                        postEvent();
                    }
                    return;
                }
                Object freshStaged = stageValidatedConfig(id, target, freshObj, true, httpTag);
                synchronized (stateLock) {
                    if (!isActiveTask(id, target)) return;
                    commitValidatedConfigLocked(target, freshObj, freshStaged);
                    if (!isEmptyText(remote.candidateKey())) acceptSubscriptionCredential(remote.candidateKey(), target);
                }
                finishCommittedConfig(id, target, freshObj, freshStaged, true);
                publishCacheIfActive(id, target, true, cacheFile, fresh);
                if (publishConfigRecord(id, target)) {
                    onLoadSuccess();
                    postEvent();
                }
            } else if (!isEmptyText(remote.candidateKey())) {
                synchronized (stateLock) {
                    if (isActiveTask(id, target)) acceptSubscriptionCredential(remote.candidateKey(), target);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    protected File configCacheDir() {
        return Path.files("config_cache");
    }

    private RemoteConfig fetchRemoteJsonWithTag(Config config, String httpTag) throws Throwable {
        RemoteRequest request = new RemoteRequest(httpTag);
        currentRequest.set(request);
        try {
            TmdbSourceCredentialIngress.Ingress ingress = TmdbSourceCredentialIngress.extractRootAndStrip(fetchRemoteJson(config));
            String json = ingress.getSanitizedJson();
            if (request.url != null) {
                json = CatSource.normalize(request.url, JsonParser.parseString(json)).toString();
            }
            return new RemoteConfig(json, ingress.getCandidateKey());
        } finally {
            currentRequest.remove();
        }
    }

    protected String fetchRemoteJson(Config config) throws Throwable {
        RemoteRequest request = currentRequest.get();
        // 猫源填的是 bundle 地址（.js.md5），要先在本机把 Node 服务跑起来，再读它的 /config
        String url;
        String json;
        if (isOriginPrivateLoad() && !CatSource.isBundle(config.getUrl()) && isLocalConfig(config.getUrl())) {
            // 原源 worker 禁主 Server，file:// 不能经 Server 转 HTTP：直接在私有进程内只读原文件。
            java.io.File file;
            try { file = new java.io.File(java.net.URI.create(config.getUrl())); }
            catch (IllegalArgumentException legacy) { file = com.github.catvod.utils.Path.local(config.getUrl()); }
            if (!file.isFile()) throw new java.io.FileNotFoundException(config.getUrl());
            url = file.toURI().toString();
            json = com.github.catvod.utils.Path.read(file);
        } else {
            url = CatSource.isBundle(config.getUrl()) ? CatSource.serve(config.getUrl()) : UrlUtil.convert(config.getUrl());
            json = Decoder.getJson(url, request == null ? TAG : request.tag);
        }
        if (request != null) request.url = url;
        return json;
    }

    /**
     * Stages network sub-fetches, Room DB lookups, and JSON parsing outside {@code stateLock}
     * so main-thread {@code clear()}/{@code config()}/{@code load()} calls never block on I/O.
     */
    protected Object stageValidatedConfig(int id, Config config, JsonObject object, boolean enforceGeneration, String httpTag) throws Throwable {
        JsonObject working = object.deepCopy();
        CustomCspSetting.inject(working);
        if (enforceGeneration && !isActiveTask(id, config)) throw new StaleConfigTaskException();
        List<Header> stagedHeaders = Header.arrayFrom(fetchArray(working, "headers", httpTag));
        if (enforceGeneration && !isActiveTask(id, config)) throw new StaleConfigTaskException();
        List<Proxy> stagedProxy = Proxy.arrayFrom(fetchArray(working, "proxy", httpTag));
        if (enforceGeneration && !isActiveTask(id, config)) throw new StaleConfigTaskException();
        List<Rule> stagedRules = Rule.arrayFrom(fetchArray(working, "rules", httpTag));
        if (enforceGeneration && !isActiveTask(id, config)) throw new StaleConfigTaskException();
        List<HlsAdRule> stagedHlsRules = HlsAdRule.arrayFrom(fetchArray(working, "hlsRules", httpTag));
        if (enforceGeneration && !isActiveTask(id, config)) throw new StaleConfigTaskException();
        List<GroupRule> stagedGroupRules = GroupRule.arrayFrom(fetchArray(working, "groupRules", httpTag));
        if (enforceGeneration && !isActiveTask(id, config)) throw new StaleConfigTaskException();
        List<Doh> stagedDoh = Doh.arrayFrom(fetchArray(working, "doh", httpTag));
        if (enforceGeneration && !isActiveTask(id, config)) throw new StaleConfigTaskException();
        List<String> stagedFlags = Json.safeListString(working, "flags");
        List<String> stagedHosts = Json.safeListString(working, "hosts");
        List<String> stagedAds = Json.safeListString(working, "ads");
        String spider = Json.safeString(working, "spider");
        List<Site> stagedSites = Json.safeListElement(working, "sites").stream()
                .map(e -> Site.objectFrom(e, spider))
                .distinct()
                .collect(Collectors.toCollection(ArrayList::new));
        Map<String, Site> dbSites = Site.findAll().stream().collect(Collectors.toMap(Site::getKey, Function.identity()));
        stagedSites.forEach(site -> site.sync(dbSites.get(site.getKey())));
        CustomCspSetting.Result custom = CustomCspSetting.inject(stagedSites);
        if (stagedSites.isEmpty()) throw new IllegalArgumentException("VOD sites is empty");
        Site stagedHome = !custom.home().isEmpty()
                ? custom.home()
                : stagedSites.stream()
                .filter(item -> item.getKey().equals(config.getHome()))
                .findFirst()
                .orElse(stagedSites.get(0));
        List<Parse> stagedParses = Json.safeListElement(working, "parses").stream()
                .map(Parse::objectFrom)
                .distinct()
                .collect(Collectors.toCollection(ArrayList::new));
        if (!stagedParses.isEmpty()) stagedParses.add(0, Parse.god());
        Parse stagedParse = stagedParses.isEmpty()
                ? new Parse()
                : stagedParses.stream()
                .filter(item -> item.getName().equals(config.getParse()))
                .findFirst()
                .orElse(stagedParses.get(0));
        boolean hasLives = !Json.isEmpty(working, "lives");
        Config liveCfg = hasLives ? Config.find(config, LIVE).save() : null;
        boolean hasWall = !Json.isEmpty(working, "wallpaper");
        String stagedWall = hasWall ? Json.safeString(working, "wallpaper") : null;
        Config wallCfg = hasWall ? Config.find(stagedWall, config.getName(), WALL).save() : null;
        if (enforceGeneration && !isActiveTask(id, config)) throw new StaleConfigTaskException();
        return new PreparedVodConfig(
                working,
                stagedHeaders,
                stagedProxy,
                stagedRules,
                stagedHlsRules,
                stagedGroupRules,
                stagedDoh,
                stagedFlags,
                stagedHosts,
                stagedAds,
                stagedSites,
                stagedHome,
                stagedParses,
                stagedParse,
                spider,
                stagedWall,
                Json.safeString(working, "logo"),
                Json.safeString(working, "notice"),
                Json.safeString(working, "danmaku"),
                hasLives,
                liveCfg,
                hasWall,
                wallCfg
        );
    }

    protected void commitValidatedConfigLocked(Config config, JsonObject object, Object staged) throws Throwable {
        if (!(staged instanceof PreparedVodConfig p)) {
            applyValidatedConfigLocked(config, object);
            return;
        }
        setHeaders(p.headers);
        setProxy(p.proxy);
        setRules(p.rules);
        setDoh(p.doh);
        setHlsRules(p.hlsRules);
        setGroupRules(p.groupRules);
        setFlags(p.flags);
        setHosts(p.hosts);
        setAds(p.ads);
        if (p.hasWall) this.wall = p.wall;
        this.sites = p.sites;
        setHome(config, p.home, false);
        this.parses = p.parses;
        setParse(config, p.parse, false);
        config.setLogo(p.logo);
        config.setNotice(p.notice);
        config.setDanmaku(p.danmaku);
        config.setService(p.service);
        p.preparedJarEpoch = !TextUtils.isEmpty(p.spider)
                ? BaseLoader.get().prepareRecentJar(p.spider)
                : BaseLoader.get().prepareRecentJar("");
    }

    protected void finishCommittedConfig(int id, Config config, JsonObject object, Object staged, boolean enforceGeneration) {
        if (!(staged instanceof PreparedVodConfig p)) return;
        if (enforceGeneration && !isActiveTask(id, config)) return;
        if (p.hasLives && p.liveConfig != null && LiveConfig.get().needSync(config.getUrl())) {
            LiveConfig.get().config(p.liveConfig.update()).parse(p.injectedObject);
        }
        if (enforceGeneration && !isActiveTask(id, config)) return;
        if (p.hasWall && p.wallConfig != null && WallConfig.get().needSync(p.wall)) {
            WallConfig.get().config(p.wallConfig.update());
        }
        if (enforceGeneration && !isActiveTask(id, config)) return;
        WebHomeExtensionRegistry.get().setGlobalSources(p.injectedObject.get("webHomeExtensions"), config.getUrl());
        if (!TextUtils.isEmpty(p.spider)) {
            prewarmJarAsync(p.preparedJarEpoch, p.spider);
        }
    }

    protected void applyValidatedConfigLocked(Config config, JsonObject object) throws Throwable {
        checkJson(config, object);
    }

    protected void onBeforeCacheLockAcquire(int id, Config config) {
    }

    protected void writeCache(File file, String json) throws IOException {
        writeConfigCacheAtomically(file, json);
    }

    File configCacheFile(String url) {
        if (isOriginPrivateLoad() || isEmptyText(url)) return null;
        // Bundle APIs are rebased against an ephemeral loopback port, not a reusable remote endpoint.
        String lower = url.trim().toLowerCase(java.util.Locale.ROOT);
        if (!(lower.startsWith("http://") || lower.startsWith("https://"))
                || lower.endsWith(".js.md5") || lower.endsWith("/index.js")) return null;
        String key = md5String(url);
        if (isEmptyText(key)) return null;
        return new File(configCacheDir(), "vod_" + key + ".json");
    }

    private void publishCacheIfActive(int id, Config expectedConfig, boolean enforceGeneration, File file, String json) {
        if (file == null || isEmptyText(json)) return;
        if (enforceGeneration && !isActiveTask(id, expectedConfig)) return;
        onBeforeCacheLockAcquire(id, expectedConfig);
        synchronized (cacheWriteLock) {
            if (enforceGeneration && !isActiveTask(id, expectedConfig)) return;
            String cacheKey = file.getAbsolutePath();
            Integer maxPublished = cacheMaxPublishedTaskId.get(cacheKey);
            if (id > 0 && maxPublished != null && id < maxPublished) return;
            BooleanSupplier guard = () -> !enforceGeneration || isActiveTask(id, expectedConfig);
            CACHE_COMMIT_GUARD.set(guard);
            try {
                writeCache(file, json);
                if (id > 0 && guard.getAsBoolean()) {
                    cacheMaxPublishedTaskId.merge(cacheKey, id, Math::max);
                }
            } catch (Throwable ignored) {
            } finally {
                CACHE_COMMIT_GUARD.remove();
            }
        }
    }

    /**
     * Parses a VOD/TVBox config payload while preserving compatibility with existing
     * lenient TVBox sources (comments, unquoted keys, single quotes), and validates
     * complete document consumption plus required business structure before caching.
     */
    static JsonObject parseAndValidateVodObject(String rawJson) throws Exception {
        if (isEmptyText(rawJson) || rawJson.trim().isEmpty()) {
            throw new IllegalArgumentException("Empty config json");
        }
        JsonElement element;
        try (JsonReader reader = new JsonReader(new StringReader(rawJson))) {
            reader.setStrictness(Strictness.LENIENT);
            element = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) {
                throw new IllegalArgumentException("Trailing content after JSON object");
            }
        }
        if (element == null || !element.isJsonObject()) {
            throw new IllegalArgumentException("Config is not a JSON object");
        }
        JsonObject object = element.getAsJsonObject();
        if (object.has("msg")) {
            JsonElement msg = object.get("msg");
            String text = msg != null && msg.isJsonPrimitive() ? msg.getAsString() : "Config error";
            throw new Exception(text.isEmpty() ? "Config error" : text);
        }
        if (object.has("urls")) {
            JsonElement urls = object.get("urls");
            if (urls == null || !urls.isJsonArray() || urls.getAsJsonArray().isEmpty()) {
                throw new Exception("Depot urls is empty");
            }
            for (JsonElement item : urls.getAsJsonArray()) {
                if (!item.isJsonObject() || !isNonBlankJsonString(item.getAsJsonObject().get("url"))) {
                    throw new Exception("Invalid depot urls entry");
                }
            }
            return object;
        }
        int meaningfulSections = 0;
        if (object.has("sites")) {
            meaningfulSections += validateObjectOrObjectArray(object.get("sites"), "sites");
        }
        if (object.has("parses")) {
            meaningfulSections += validateObjectOrObjectArray(object.get("parses"), "parses");
        }
        if (object.has("lives")) {
            JsonElement livesEl = object.get("lives");
            if (livesEl != null && !livesEl.isJsonNull()) {
                if (isJsonString(livesEl)) {
                    if (!livesEl.getAsString().trim().isEmpty()) {
                        throw new IllegalArgumentException("Invalid lives field");
                    }
                } else {
                    // Some TVBox configs use [{}] for no live sources. Do not trigger live sync for placeholders.
                    if (livesEl.isJsonArray()) {
                        livesEl.getAsJsonArray().asList().removeIf(item -> item.isJsonObject() && item.getAsJsonObject().isEmpty());
                    }
                    meaningfulSections += validateObjectArray(livesEl, "lives");
                }
            }
        }
        meaningfulSections += validateFetchableArraySection(object, "headers");
        meaningfulSections += validateFetchableArraySection(object, "proxy");
        meaningfulSections += validateFetchableArraySection(object, "rules");
        meaningfulSections += validateFetchableArraySection(object, "doh");
        for (String field : List.of("hosts", "ads", "flags")) {
            if (object.has(field)) meaningfulSections += validateStringArray(object.get(field), field);
        }
        meaningfulSections += validateOptionalStringSection(object, "spider");
        meaningfulSections += validateOptionalStringSection(object, "wallpaper");
        JsonElement extensions = object.get("webHomeExtensions");
        if (extensions != null && !extensions.isJsonNull()
                && !(isJsonString(extensions) && !isNonBlankJsonString(extensions))
                && !(extensions.isJsonArray() && extensions.getAsJsonArray().isEmpty())) {
            if (!isValidWebHomeExtensionsSource(extensions, 0)) {
                throw new IllegalArgumentException("Invalid webHomeExtensions field");
            }
            meaningfulSections++;
        }
        if (meaningfulSections == 0) {
            throw new IllegalArgumentException("Unrecognized VOD config payload");
        }
        return object;
    }

    private static boolean isJsonString(JsonElement el) {
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isString();
    }

    private static boolean isNonBlankJsonString(JsonElement el) {
        return isJsonString(el) && !el.getAsString().trim().isEmpty();
    }

    private static int validateObjectOrObjectArray(JsonElement el, String field) {
        if (el != null && el.isJsonObject() && !el.getAsJsonObject().isEmpty()) return 1;
        return validateObjectArray(el, field);
    }

    private static int validateObjectArray(JsonElement el, String field) {
        if (el == null || !el.isJsonArray()) {
            throw new IllegalArgumentException("Invalid " + field + " field");
        }
        JsonArray arr = el.getAsJsonArray();
        boolean hasNonEmptyObj = false;
        for (JsonElement item : arr) {
            if (item == null || !item.isJsonObject()) {
                throw new IllegalArgumentException("Invalid " + field + " entry");
            }
            if (!item.getAsJsonObject().isEmpty()) {
                hasNonEmptyObj = true;
            }
        }
        if (!arr.isEmpty() && !hasNonEmptyObj) {
            throw new IllegalArgumentException("Invalid " + field + " entries");
        }
        return hasNonEmptyObj ? 1 : 0;
    }

    private static int validateFetchableArraySection(JsonObject root, String field) {
        if (!root.has(field)) return 0;
        JsonElement el = root.get(field);
        if (el == null || el.isJsonNull()) return 0;
        if (isJsonString(el)) {
            return el.getAsString().trim().isEmpty() ? 0 : 1;
        }
        if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            boolean hasMeaningfulItem = false;
            for (JsonElement item : arr) {
                if (item != null && item.isJsonObject()) {
                    if (!item.getAsJsonObject().isEmpty()) hasMeaningfulItem = true;
                } else if (isJsonString(item)) {
                    if (!item.getAsString().trim().isEmpty()) hasMeaningfulItem = true;
                } else {
                    throw new IllegalArgumentException("Invalid " + field + " entry");
                }
            }
            if (!arr.isEmpty() && !hasMeaningfulItem) {
                throw new IllegalArgumentException("Invalid " + field + " entries");
            }
            return hasMeaningfulItem ? 1 : 0;
        }
        throw new IllegalArgumentException("Invalid " + field + " field");
    }

    private static int validateStringArray(JsonElement el, String field) {
        if (el == null || !el.isJsonArray()) {
            throw new IllegalArgumentException("Invalid " + field + " field");
        }
        boolean hasValue = false;
        for (JsonElement item : el.getAsJsonArray()) {
            if (!isJsonString(item)) {
                throw new IllegalArgumentException("Invalid " + field + " entry");
            }
            if (isNonBlankJsonString(item)) hasValue = true;
        }
        return hasValue ? 1 : 0;
    }

    private static int validateOptionalStringSection(JsonObject root, String field) {
        if (!root.has(field)) return 0;
        JsonElement el = root.get(field);
        if (el == null || el.isJsonNull()) return 0;
        if (!isJsonString(el)) {
            throw new IllegalArgumentException("Invalid " + field + " field");
        }
        return el.getAsString().trim().isEmpty() ? 0 : 1;
    }

    private static boolean isValidWebHomeExtensionsSource(JsonElement el, int depth) {
        if (el == null || el.isJsonNull() || depth > 8) return false;
        if (isNonBlankJsonString(el)) return true;
        if (el.isJsonArray()) {
            JsonArray arr = el.getAsJsonArray();
            for (JsonElement item : arr) {
                if (!isValidWebHomeExtensionEntry(item, depth + 1)) return false;
            }
            return !arr.isEmpty();
        }
        if (el.isJsonObject()) {
            return isValidWebHomeExtensionObject(el.getAsJsonObject(), depth + 1);
        }
        return false;
    }

    private static boolean isValidWebHomeExtensionEntry(JsonElement item, int depth) {
        if (item == null || item.isJsonNull() || depth > 8) return false;
        if (isNonBlankJsonString(item)) return true;
        if (item.isJsonObject()) return isValidWebHomeExtensionObject(item.getAsJsonObject(), depth + 1);
        return false;
    }

    private static boolean isValidWebHomeExtensionObject(JsonObject obj, int depth) {
        if (obj == null || obj.isEmpty() || depth > 8) return false;
        if (obj.has("extensions")) {
            return isValidWebHomeExtensionsSource(obj.get("extensions"), depth + 1);
        }
        if (obj.has("code") && !obj.get("code").isJsonNull() && !isJsonString(obj.get("code"))) return false;
        boolean hasValidJs = false;
        if (obj.has("js") && !obj.get("js").isJsonNull()) {
            JsonElement jsEl = obj.get("js");
            if (isNonBlankJsonString(jsEl)) {
                hasValidJs = true;
            } else if (jsEl != null && jsEl.isJsonArray()) {
                for (JsonElement j : jsEl.getAsJsonArray()) {
                    if (!isNonBlankJsonString(j)) return false;
                }
                hasValidJs = !jsEl.getAsJsonArray().isEmpty();
            } else {
                return false;
            }
        }
        boolean hasCode = isNonBlankJsonString(obj.get("code"));
        boolean hasRemoteUrl = isNonBlankJsonString(obj.get("manifestUrl"))
                || isNonBlankJsonString(obj.get("manifest"))
                || isNonBlankJsonString(obj.get("sourceUrl"))
                || isNonBlankJsonString(obj.get("url"));
        return hasValidJs || hasCode || hasRemoteUrl;
    }

    static void writeConfigCacheAtomically(File cacheFile, String validatedJson) throws IOException {
        if (cacheFile == null || isEmptyText(validatedJson)) return;
        BooleanSupplier guard = CACHE_COMMIT_GUARD.get();
        if (guard != null && !guard.getAsBoolean()) return;
        File parent = cacheFile.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
            throw new IOException("Failed to create cache dir: " + parent);
        }
        byte[] bytes = validatedJson.getBytes(StandardCharsets.UTF_8);
        File tmp = new File(parent, cacheFile.getName() + ".tmp." + Thread.currentThread().getId() + "." + CACHE_TMP_SEQ.incrementAndGet());
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(bytes);
            fos.flush();
            fos.getFD().sync();
        } catch (Throwable t) {
            tmp.delete();
            if (t instanceof IOException ioe) throw ioe;
            throw new IOException("Failed writing temp cache", t);
        }
        try {
            if (tmp.length() != bytes.length) {
                throw new IOException("Temp cache size mismatch");
            }
            if (guard != null && !guard.getAsBoolean()) {
                tmp.delete();
                return;
            }
            Download.moveAtomically(tmp, cacheFile);
        } catch (Throwable t) {
            tmp.delete();
            if (t instanceof IOException ioe) throw ioe;
            throw new IOException("Failed swapping config cache", t);
        }
    }

    private static String readUtf8(File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    static String md5String(String src) {
        if (isEmptyText(src)) return "";
        try {
            MessageDigest digest = MessageDigest.getInstance("MD5");
            byte[] bytes = digest.digest(src.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(32);
            for (byte b : bytes) sb.append(Integer.toString((b & 0xff) + 0x100, 16).substring(1));
            return sb.toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    @Override
    protected boolean isLoaded() {
        return !getSites().isEmpty();
    }

    /** 原源 worker 专用：私有加载模式，禁主 Server／失败切换／主进程副作用。 */
    public static void setOriginPrivateLoad(boolean enabled) {
        BaseConfig.setOriginPrivateLoad(enabled);
    }

    public static boolean isOriginPrivateLoad() {
        return BaseConfig.isOriginPrivateLoad();
    }

    @Override
    protected void beforeLoad() {
        CspWarmup.reset();
    }

    @Override
    protected void onLoadSuccess() {
        if (isOriginPrivateLoad()) return;
        CspWarmup.schedule("vod-config-loaded");
        InterfaceAdRuleLearningService.schedule(getConfig().getDesc(), getConfig().getUrl(), getAds(), getRules());
    }

    private void checkJson(Config config, JsonObject object) throws Throwable {
        if (object.has("msg")) {
            throw new Exception(object.get("msg").getAsString());
        } else if (object.has("urls")) {
            parseDepot(config, object);
        } else {
            parseConfig(config, object);
        }
    }

    private void parseDepot(int id, Config config, JsonObject object, boolean enforceGeneration) throws Throwable {
        List<Depot> items = Depot.arrayFrom(object.getAsJsonArray("urls").toString());
        List<Config> configs = new ArrayList<>();
        for (Depot item : items) configs.add(Config.find(item, VOD));
        if (configs.isEmpty()) throw new Exception("Depot urls is empty");
        Config child = configs.get(0);
        if (enforceGeneration) handoffTaskConfigLocked(id, config, child);
        else synchronized (stateLock) { this.config = child; }
        try {
            loadWithGeneration(id, child, enforceGeneration);
        } catch (Throwable t) {
            if (enforceGeneration) {
                restoreTaskConfigIfCurrentLocked(id, child, config);
            } else {
                synchronized (stateLock) {
                    if (child.equals(this.config)) this.config = config;
                }
            }
            throw t;
        }
        if (!enforceGeneration || isActiveTask(id, child)) {
            deleteDepotWrapper(config);
        }
    }

    private void parseDepot(Config config, JsonObject object) throws Throwable {
        parseDepot(0, config, object, false);
    }

    protected void deleteDepotWrapper(Config parentDepot) {
        Config.delete(parentDepot.getUrl());
    }

    private void parseConfig(Config config, JsonObject object) {
        CustomCspSetting.inject(object);
        initList(object);
        initLive(config, object);
        initWall(config, object);
        initSite(config, object);
        initParse(config, object);
        WebHomeExtensionRegistry.get().setGlobalSources(object.get("webHomeExtensions"), config.getUrl());
        config.setLogo(Json.safeString(object, "logo"));
        config.setNotice(Json.safeString(object, "notice"));
        config.setDanmaku(Json.safeString(object, "danmaku"));
        config.setService(Service.objectFrom(object.get("service")));
    }

    void onConfigFailure(Config config, Callback callback, Throwable error) {
        FailoverRound current = failoverRound;
        String message = Notify.getError(R.string.error_config_get, error);
        // 原源私有加载绝不接管当前配置的失败切换：加载失败就是 CONFIG_LOAD_FAILED。
        if (isOriginPrivateLoad()) {
            postUi(() -> callback.error(message));
            return;
        }
        if (current != null && callback == current.attemptCallback) {
            current.lastError = message;
            postUi(() -> onAttemptFailure(current));
            return;
        }

        int mode = Setting.getInterfaceFailoverMode();
        if (!InterfaceFailoverPolicy.shouldFailover(mode)) {
            postUi(() -> callback.error(message));
            return;
        }

        String originUrl = config.getUrl();
        List<String> addresses = config.getUrls();
        int limit = InterfaceFailoverPolicy.fallbackLimit(addresses.size());
        List<Config> remaining = new ArrayList<>();
        for (String address : addresses) {
            if (remaining.size() >= limit || TextUtils.equals(address, originUrl)) continue;
            remaining.add(copyWithUrl(config, address));
        }
        if (remaining.isEmpty()) {
            postUi(() -> callback.error(message));
            return;
        }

        FailoverRound round = new FailoverRound(config, config.getDesc(), remaining, callback, message,
                new InterfaceFailoverState(mode, originUrl, urls(remaining)));
        failoverRound = round;
        if (InterfaceFailoverPolicy.isConfirm(mode)) {
            postUi(() -> showConfirmDialog(round));
        } else {
            postUi(this::startNextAttempt);
        }
    }

    private void onAttemptFailure(FailoverRound round) {
        if (failoverRound != round) return;
        int mode = Setting.getInterfaceFailoverMode();
        if (!InterfaceFailoverPolicy.shouldFailover(mode) || !round.state.shouldContinueAfterFailure()) {
            finishFailure(round, round.lastError);
            return;
        }
        startNextAttempt();
    }

    private void startNextAttempt() {
        FailoverRound round = failoverRound;
        if (round == null) return;
        if (!InterfaceFailoverPolicy.shouldFailover(Setting.getInterfaceFailoverMode())) {
            finishFailure(round, round.lastError);
            return;
        }
        String nextUrl = round.state.nextAutomatic();
        if (nextUrl == null) {
            finishFailure(round, round.lastError);
            return;
        }
        Config next = findCandidate(round.candidates, nextUrl);
        if (next == null) {
            finishFailure(round, round.lastError);
            return;
        }
        Notify.show(ResUtil.getString(R.string.interface_failover_next, next.getDesc()));
        round.attemptCallback = new Callback() {
            @Override
            public void success() {
                if (round.attemptCallback != this) return;
                finishSuccess(round);
            }

            @Override
            public void error(String msg) {
                if (round.attemptCallback != this) return;
                round.lastError = msg;
                App.post(() -> {
                    if (round.attemptCallback == this) onAttemptFailure(round);
                });
            }
        };
        loadFailoverAttempt(next, round.attemptCallback);
    }

    private void startSelectedAttempt(FailoverRound round, int index) {
        if (failoverRound != round || index < 0 || index >= round.candidates.size()) return;
        if (!InterfaceFailoverPolicy.shouldFailover(Setting.getInterfaceFailoverMode())) {
            finishFailure(round, round.lastError);
            return;
        }
        Config selected = round.candidates.get(index);
        String selectedUrl = round.state.select(index);
        if (selectedUrl == null) {
            finishFailure(round, round.lastError);
            return;
        }
        Notify.show(ResUtil.getString(R.string.interface_failover_next, selected.getDesc()));
        round.attemptCallback = new Callback() {
            @Override
            public void success() {
                if (round.attemptCallback != this) return;
                finishSuccess(round);
            }

            @Override
            public void error(String msg) {
                if (round.attemptCallback != this) return;
                round.lastError = msg;
                App.post(() -> {
                    if (round.attemptCallback == this) onAttemptFailure(round);
                });
            }
        };
        loadFailoverAttempt(selected, round.attemptCallback);
    }

    private void showConfirmDialog(FailoverRound round) {
        if (failoverRound != round) return;
        android.app.Activity activity = App.activity();
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
            finishFailure(round, round.lastError);
            return;
        }
        CharSequence[] labels = new CharSequence[round.candidates.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = round.candidates.get(i).getDesc();
        final int[] selected = {0};
        AlertDialog dialog = new WebHtvAlertDialogBuilder(activity)
                .setTitle(R.string.interface_failover_title)
                .setMessage(ResUtil.getString(R.string.interface_failover_message, round.originDesc))
                .setSingleChoiceItems(labels, 0, (dialog1, which) -> selected[0] = which)
                .setPositiveButton(R.string.interface_failover_switch, (dialog1, which) -> startSelectedAttempt(round, selected[0]))
                .setNegativeButton(R.string.dialog_cancel, (dialog1, which) -> cancelFailover(round))
                .create();
        failoverDialog = dialog;
        dialog.setOnCancelListener(dialog1 -> cancelFailover(round));
        dialog.setOnDismissListener(dialog1 -> {
            if (failoverDialog == dialog) failoverDialog = null;
        });
        dialog.show();
    }

    private void cancelFailover(FailoverRound round) {
        if (failoverRound != round) return;
        cancelRound(round);
        Notify.show(R.string.interface_failover_cancelled);
    }

    private void stopFailover() {
        FailoverRound round = failoverRound;
        if (round == null) return;
        round.state.cancel();
        boolean loading = round.attemptCallback != null;
        if (loading) cancelLoad(true);
        failoverRound = null;
        AlertDialog dialog = failoverDialog;
        failoverDialog = null;
        if (dialog != null) dialog.dismiss();
        round.callback.error(errorMessage(round.lastError));
    }

    private void cancelRound(FailoverRound round) {
        if (failoverRound != round) return;
        round.state.cancel();
        if (round.attemptCallback != null) cancelLoad(true);
        failoverRound = null;
        AlertDialog dialog = failoverDialog;
        failoverDialog = null;
        if (dialog != null) dialog.dismiss();
        round.callback.error(errorMessage(round.lastError));
    }

    private void finishSuccess(FailoverRound round) {
        if (failoverRound != round) return;
        Config loaded = getConfig();
        if (loaded != null && round.origin != null && loaded.getId() == round.origin.getId()) {
            round.origin.url(loaded.getUrl()).update();
            config(round.origin);
        }
        failoverRound = null;
        super.postEvent();
        ConfigEvent.vod();
        round.callback.success();
    }

    private void finishFailure(FailoverRound round, String message) {
        if (failoverRound != round) return;
        failoverRound = null;
        super.postEvent();
        ConfigEvent.vod();
        round.callback.error(errorMessage(message));
    }

    private String errorMessage(String message) {
        return TextUtils.isEmpty(message) ? Notify.getError(R.string.error_config_get, new Exception("Configuration get failed")) : message;
    }

    private void abandonFailover() {
        if (failoverRound != null) {
            failoverRound.state.cancel();
            cancelLoad(false);
        }
        failoverRound = null;
        AlertDialog dialog = failoverDialog;
        failoverDialog = null;
        if (dialog != null) App.post(dialog::dismiss);
    }

    private List<String> urls(List<Config> configs) {
        List<String> urls = new ArrayList<>();
        for (Config config : configs) urls.add(config.getUrl());
        return urls;
    }

    private Config findCandidate(List<Config> configs, String url) {
        for (Config config : configs) if (TextUtils.equals(config.getUrl(), url)) return config;
        return null;
    }

    private Config copyWithUrl(Config source, String url) {
        Config copy = Config.objectFrom(source.toString());
        copy.setUrl(url);
        return copy;
    }

    private static final class FailoverRound {

        private final String originDesc;
        private final Config origin;
        private final List<Config> candidates;
        private final Callback callback;
        private final InterfaceFailoverState state;
        private String lastError;
        private Callback attemptCallback;

        private FailoverRound(Config origin, String originDesc, List<Config> candidates, Callback callback, String lastError,
                              InterfaceFailoverState state) {
            this.originDesc = originDesc;
            this.origin = origin;
            this.candidates = candidates;
            this.callback = callback;
            this.lastError = lastError;
            this.state = state;
        }
    }

    private void initList(JsonObject object) {
        setHeaders(Header.arrayFrom(fetchArray(object, "headers")));
        setProxy(Proxy.arrayFrom(fetchArray(object, "proxy")));
        setRules(Rule.arrayFrom(fetchArray(object, "rules")));
        setHlsRules(HlsAdRule.arrayFrom(fetchArray(object, "hlsRules")));
        setGroupRules(GroupRule.arrayFrom(fetchArray(object, "groupRules")));
        setDoh(Doh.arrayFrom(fetchArray(object, "doh")));
        setFlags(Json.safeListString(object, "flags"));
        setHosts(Json.safeListString(object, "hosts"));
        setAds(Json.safeListString(object, "ads"));
    }

    private void initLive(Config config, JsonObject object) {
        if (Json.isEmpty(object, "lives")) return;
        Config temp = Config.find(config, LIVE).save();
        boolean sync = LiveConfig.get().needSync(config.getUrl());
        if (sync) LiveConfig.get().config(temp.update()).parse(object);
    }

    private void initWall(Config config, JsonObject object) {
        if (Json.isEmpty(object, "wallpaper")) return;
        this.wall = Json.safeString(object, "wallpaper");
        Config temp = Config.find(wall, config.getName(), WALL).save();
        boolean sync = WallConfig.get().needSync(wall);
        if (sync) WallConfig.get().config(temp.update());
    }

    private void initSite(Config config, JsonObject object) {
        String spider = Json.safeString(object, "spider");
        if (!TextUtils.isEmpty(spider)) {
            int jarEpoch = BaseLoader.get().prepareRecentJar(spider);
            prewarmJarAsync(jarEpoch, spider);
        } else {
            BaseLoader.get().prepareRecentJar("");
        }
        setSites(Json.safeListElement(object, "sites").stream().map(e -> Site.objectFrom(e, spider)).distinct().collect(Collectors.toCollection(ArrayList::new)));
        Map<String, Site> items = Site.findAll().stream().collect(Collectors.toMap(Site::getKey, Function.identity()));
        getSites().forEach(site -> site.sync(items.get(site.getKey())));
        CustomCspSetting.Result custom = CustomCspSetting.inject(getSites());
        Site home = !custom.home().isEmpty() ? custom.home() : getSites().stream().filter(item -> item.getKey().equals(config.getHome())).findFirst().orElse(getSites().isEmpty() ? new Site() : getSites().get(0));
        setHome(config, home, false);
    }

    protected void prewarmJarAsync(int jarEpoch, String spider) {
        Task.execute(() -> BaseLoader.get().prewarmJar(jarEpoch, spider));
    }

    private void initParse(Config config, JsonObject object) {
        setParses(Json.safeListElement(object, "parses").stream().map(Parse::objectFrom).distinct().collect(Collectors.toCollection(ArrayList::new)));
        setParse(config, getParses().isEmpty() ? new Parse() : getParses().stream().filter(item -> item.getName().equals(config.getParse())).findFirst().orElse(getParses().get(0)), false);
    }

    public List<Site> getSites() {
        return sites == null ? Collections.emptyList() : sites;
    }

    private void setSites(List<Site> sites) {
        this.sites = sites;
    }

    public List<Parse> getParses() {
        return parses == null ? Collections.emptyList() : parses;
    }

    private void setParses(List<Parse> parses) {
        if (!parses.isEmpty()) parses.add(0, Parse.god());
        this.parses = parses;
    }

    public List<Doh> getDoh() {
        List<Doh> items = Doh.get(App.get());
        if (doh == null) return items;
        items.removeAll(doh);
        items.addAll(doh);
        return items;
    }

    private void setDoh(List<Doh> doh) {
        this.doh = doh;
    }

    public List<Rule> getRules() {
        return rules == null ? Collections.emptyList() : rules;
    }

    public List<HlsAdRule> getHlsRules() {
        return hlsRules == null ? Collections.emptyList() : hlsRules;
    }

    private void setHlsRules(List<HlsAdRule> rules) {
        this.hlsRules = rules;
        HlsRuleConfig.invalidate();
    }

    private void setGroupRules(List<GroupRule> rules) {
        GroupRuleConfig.setInterfaceRules(rules);
    }

    private void setRules(List<Rule> rules) {
        this.rules = rules;
        RuleConfig.get().invalidate();
    }

    public List<Parse> getParses(int type) {
        return getParses().stream().filter(item -> item.getType() == type).toList();
    }

    public List<Parse> getParses(int type, String flag) {
        List<Parse> items = getParses(type);
        List<Parse> filter = items.stream().filter(item -> item.getExt().getFlag().contains(flag)).toList();
        return filter.isEmpty() ? items : filter;
    }

    public List<String> getFlags() {
        return flags == null ? Collections.emptyList() : flags;
    }

    private void setFlags(List<String> flags) {
        this.flags = flags;
    }

    public List<String> getAds() {
        return ads == null ? Collections.emptyList() : ads;
    }

    private void setAds(List<String> ads) {
        this.ads = ads;
        RuleConfig.get().invalidate();
    }

    public Parse getParse() {
        return parse == null ? new Parse() : parse;
    }

    public void setParse(Parse parse) {
        setParse(getConfig(), parse, true);
    }

    public Site getHome() {
        return home == null ? new Site() : home;
    }

    public void setHome(Site site) {
        setHome(getConfig(), site, true);
        RefreshEvent.home();
    }

    public String getWall() {
        return TextUtils.isEmpty(wall) ? "" : wall;
    }

    public Parse getParse(String name) {
        return getParses().stream().filter(item -> item.getName().equals(name)).findFirst().orElse(new Parse());
    }

    public Site getSite(String key) {
        Site exact = getSites().stream().filter(item -> item.getKey().equals(key)).findFirst().orElse(null);
        if (exact != null) return exact;
        // Following and history identities intentionally normalize source keys to lowercase. Preserve
        // compatibility with saved routes when a current configuration changes only key case.
        return getSites().stream().filter(item -> item.getKey().equalsIgnoreCase(key)).findFirst().orElse(new Site());
    }

    private void setParse(Config config, Parse parse, boolean save) {
        this.parse = parse;
        this.parse.setSelected(true);
        config.setParse(parse.getName());
        getParses().forEach(item -> item.setSelected(parse));
        if (save) config.save();
    }

    private void setHome(Config config, Site site, boolean save) {
        home = site;
        home.setSelected(true);
        config.setHome(home.getKey());
        if (save) config.save();
        getSites().forEach(item -> item.setSelected(home));
    }

    private static class Loader {
        static volatile VodConfig INSTANCE = new VodConfig();
    }
}
