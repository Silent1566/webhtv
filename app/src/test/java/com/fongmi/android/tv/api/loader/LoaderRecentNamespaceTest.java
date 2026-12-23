package com.fongmi.android.tv.api.loader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import com.github.catvod.crawler.Spider;

import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code ?do=js} / {@code ?do=py} 子路由的 **真实行为** 覆盖。
 *
 * <p>这两个子路由的请求由站源脚本自己生成（quickjs 的 {@code ?do=js}、chaquo 的 {@code ?do=py}
 * 都不带 siteKey/configKey），消费端 {@code BaseLoader.proxy} 只能靠 loader 的 {@code recent}
 * 定位 spider。{@code spiders} 表按 {@link BaseLoader#slot(String, String)} 建键，所以 recent
 * 也必须是槽位键；否则桥接配置（非激活配置）的脚本请求要么查不到自己（proxy 返回 null →
 * HTTP INVALID_RESPONSE），要么命中激活配置里同名站源的实例（B2 同类串源）。
 *
 * <p>只替换脚本工厂，避免启动 QuickJS / Python。按 active、alpha、beta 的顺序调用真实的
 * {@code getSpider}，除了命名空间外所有参数相同，再通过 {@code setRecent} 和 {@code proxy}
 * 验证无标签请求命中的实例。
 */
public class LoaderRecentNamespaceTest {

    @Test
    public void jsProxyResolvesRecentToTheNamespacedSlot() throws Exception {
        JsLoader loader = jsLoader();
        loader.getSpider("", "same", "same.js", "{}", "");
        loader.getSpider("cfgAlpha", "same", "same.js", "{}", "");
        loader.getSpider("cfgBeta", "same", "same.js", "{}", "");

        // 桥接配置 cfgAlpha 的 ?do=js：必须命中自己的槽位。
        loader.setRecent("cfgAlpha", "same");
        assertEquals("桥接配置的 ?do=js 必须命中自己的槽位，不能命中激活配置的同名站源", "alpha", proxy(loader));
        // 桥接配置 cfgBeta 的 ?do=js：必须命中自己的槽位。
        loader.setRecent("cfgBeta", "same");
        assertEquals("不同命名空间下的同名 siteKey 必须互不干扰", "beta", proxy(loader));
        // 激活配置（空命名空间）走单参 setRecent：与改动前逐字节等价。
        loader.setRecent("same");
        assertEquals("空命名空间的 recent 必须仍是裸 siteKey（激活配置路径逐字节不变）", "active", proxy(loader));
        loader.setRecent(null, "same");
        assertEquals("null 命名空间等价于空命名空间", "active", proxy(loader));
    }

    @Test
    public void pyProxyResolvesRecentToTheNamespacedSlot() throws Exception {
        PyLoader loader = pyLoader();
        loader.getSpider("", "same", "same.py", "{}");
        loader.getSpider("cfgAlpha", "same", "same.py", "{}");
        loader.getSpider("cfgBeta", "same", "same.py", "{}");

        loader.setRecent("cfgAlpha", "same");
        assertEquals("桥接配置的 ?do=py 必须命中自己的槽位，不能命中激活配置的同名站源", "alpha", proxy(loader));
        loader.setRecent("cfgBeta", "same");
        assertEquals("不同命名空间下的同名 siteKey 必须互不干扰", "beta", proxy(loader));
        loader.setRecent("same");
        assertEquals("空命名空间的 recent 必须仍是裸 siteKey（激活配置路径逐字节不变）", "active", proxy(loader));
        loader.setRecent(null, "same");
        assertEquals("null 命名空间等价于空命名空间", "active", proxy(loader));
    }

    /**
     * 反证用例：recent 若退回裸 siteKey，本用例必然变红。
     *
     * <p>只预置激活配置（裸键）的 fake，然后把 recent 指向另一条配置的同名站源：
     * 槽位键正确时 {@code spiders.get("cfgBeta@@@same")} 落空 → proxy 返回 null；
     * 一旦最近记录退回裸键 {@code "same"}，就会命中激活配置的 fake 并返回非 null，
     * 即「用激活配置的 spider 服务非激活配置的请求」这一串源现场。
     */
    @Test
    public void jsProxyReturnsNullWhenRecentBelongsToAnotherNamespace() throws Exception {
        JsLoader loader = jsLoader();
        loader.getSpider("", "same", "same.js", "{}", "");
        loader.setRecent("cfgBeta", "same");

        assertNull("recent 属于另一条配置时必须落空；命中激活配置的实例即为串源", loader.proxy(params()));
        loader.setRecent("same");
        assertNotNull("同一张表的裸键必须仍然可取（对照，证明上面的 null 不是表本身空）", loader.proxy(params()));
    }

    @Test
    public void pyProxyReturnsNullWhenRecentBelongsToAnotherNamespace() throws Exception {
        PyLoader loader = pyLoader();
        loader.getSpider("", "same", "same.py", "{}");
        loader.setRecent("cfgBeta", "same");

        assertNull("recent 属于另一条配置时必须落空；命中激活配置的实例即为串源", loader.proxy(params()));
        loader.setRecent("same");
        assertNotNull("同一张表的裸键必须仍然可取（对照，证明上面的 null 不是表本身空）", loader.proxy(params()));
    }

    private static Map<String, String> params() {
        Map<String, String> params = new HashMap<>();
        params.put("do", "js");
        params.put("url", "https://example.invalid/v");
        return params;
    }

    private static Spider fake(String tag) {
        return new Spider() {
            @Override
            public Object[] proxy(Map<String, String> params) {
                return new Object[]{tag, params.get("url")};
            }
        };
    }

    private static Object proxy(Object loader) throws Exception {
        Map<String, String> params = params();
        if (loader instanceof JsLoader) return ((JsLoader) loader).proxy(params)[0];
        return ((PyLoader) loader).proxy(params)[0];
    }

    private static JsLoader jsLoader() {
        var tags = List.of("active", "alpha", "beta").iterator();
        return new JsLoader(null) {
            @Override
            protected Spider createSpider(String key, String api, String ext, String jar) {
                return fake(tags.next());
            }
        };
    }

    private static PyLoader pyLoader() {
        var tags = List.of("active", "alpha", "beta").iterator();
        return new PyLoader(null) {
            @Override
            protected Spider createSpider(String key, String api, String ext) {
                return fake(tags.next());
            }
        };
    }
}
