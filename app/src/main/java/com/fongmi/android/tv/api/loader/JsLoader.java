package com.fongmi.android.tv.api.loader;

import com.fongmi.quickjs.crawler.Loader;
import com.fongmi.quickjs.utils.Module;
import com.github.catvod.crawler.Spider;
import com.github.catvod.crawler.SpiderDebug;

import java.util.Map;

public class JsLoader {

    private final BaseLoader.ScriptSpiders spiders = new BaseLoader.ScriptSpiders("js", com.fongmi.quickjs.crawler.Spider.class);
    private final Loader loader;
    private final Module module;
    private final JarLoader jars;

    public JsLoader() {
        this(new Loader());
    }

    JsLoader(Loader loader) {
        this(loader, null);
    }

    JsLoader(JarLoader jars, JsLoader previous) {
        this(previous == null ? new Loader() : previous.loader, jars);
    }

    private JsLoader(Loader loader, JarLoader jars) {
        this.jars = jars;
        this.loader = loader;
        module = loader == null ? null : new Module();
    }

    Runnable retire() {
        Runnable cleanup = spiders.retire();
        return () -> { try { cleanup.run(); } finally { clearModules(); } };
    }

    Runnable clearNowAndReturnCleanup() { return retire(); }

    protected void clearModules() {
        if (module != null) module.clear();
    }

    public void clear() { retire().run(); }

    public void setRecent(String recent) {
        setRecent("", recent);
    }

    /**
     * recent 必须与 {@link #getSpider(String, String, String, String, String)} 的槽位键同形：
     * spiders 按 {@link BaseLoader#slot(String, String)} 建键，而 {@link #proxy} 又拿 recent 去查
     * 同一张表。recent 若仍是裸 siteKey，桥接配置的 ?do=js 要么查不到自己（调用方拿到 500），
     * 要么命中激活配置里同名站源的实例。空命名空间等于改动前的裸 key。
     */
    public void setRecent(String namespace, String key) {
        spiders.setRecent(BaseLoader.slot(namespace, key));
    }

    /** 缓存键可能带命名空间前缀；对外的"活动插件"仍按脚本自己的 key 报告。 */
    public java.util.Set<String> activeKeys() {
        return BaseLoader.baseKeys(spiders.activeKeys());
    }

    public Spider getSpider(String key, String api, String ext, String jar) {
        return getSpider("", key, api, ext, jar);
    }

    /**
     * 按 (命名空间, siteKey) 取 spider：桥接解析非激活配置时不能写进激活配置的槽位，
     * 否则 A、B 两个配置的同名站点会互相串源。空命名空间等于原来的行为。
     */
    public Spider getSpider(String namespace, String key, String api, String ext, String jar) {
        String slot = BaseLoader.slot(namespace, key);
        SpiderCache.Key identity = new SpiderCache.Key(slot, api, ext, jar);
        return spiders.get(identity, key, () -> createSpider(key, api, ext, jar), e -> {
            SpiderDebug.log("JsLoader", "JS spider init failed: key=%s api=%s", key, api);
            SpiderDebug.log("JsLoader", e);
            e.printStackTrace();
        });
    }

    protected Spider createSpider(String key, String api, String ext, String jar) throws Exception {
        return loader.spider(api, jars != null ? jars.dex(jar) : BaseLoader.get().dex(jar), module);
    }

    public Object[] proxy(Map<String, String> params) throws Exception {
        return spiders.proxy(params);
    }
}
