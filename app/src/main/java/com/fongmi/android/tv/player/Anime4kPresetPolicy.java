package com.fongmi.android.tv.player;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Anime4K v4.0.1 实时超分着色器档位与完整性白名单策略（借鉴 WebHTV-PC anime4k.dart）。
 * 固定白名单，不提供任意着色器文件加载能力。
 */
public final class Anime4kPresetPolicy {

    public enum Preset {
        OFF("off", "关闭", Collections.emptyList()),
        PERFORMANCE("performance", "性能", Arrays.asList(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_S.glsl")),
        BALANCED("balanced", "均衡", Arrays.asList(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_M.glsl",
                "Anime4K_Upscale_CNN_x2_S.glsl")),
        HIGH_QUALITY("highQuality", "高画质", Arrays.asList(
                "Anime4K_Clamp_Highlights.glsl",
                "Anime4K_Restore_CNN_VL.glsl",
                "Anime4K_Upscale_CNN_x2_M.glsl"));

        public final String id;
        public final String label;
        public final List<String> shaderFiles;

        Preset(String id, String label, List<String> shaderFiles) {
            this.id = id;
            this.label = label;
            this.shaderFiles = shaderFiles;
        }

        public static Preset fromId(@Nullable String value) {
            if (value != null) {
                for (Preset p : values()) {
                    if (p.id.equals(value)) return p;
                }
            }
            return OFF;
        }
    }

    public static final Map<String, String> SHA256_DIGESTS;

    static {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("Anime4K_Clamp_Highlights.glsl", "8c5fb67c76bed3021f8a27b050c3b97a6ac1b284f9ce91c04189015c354c0217");
        m.put("Anime4K_Restore_CNN_S.glsl", "97c24dc370ab300c108bfaa09db7f175aeff343674842c299cf3940a3d330427");
        m.put("Anime4K_Restore_CNN_M.glsl", "67ea3ed26539e8de3b7d307688535d2ff17e8d147e11dda0247da7770dbecf41");
        m.put("Anime4K_Restore_CNN_VL.glsl", "35036722733305cd4d4e57660b883bbe2569ba2914033c254327107d7b77e35e");
        m.put("Anime4K_Upscale_CNN_x2_S.glsl", "4c53ec2e287908f7ee7bcb266b0170421626d663576468b7d7dafc62962649a4");
        m.put("Anime4K_Upscale_CNN_x2_M.glsl", "716e02098a68f0d648761f2b96b4dd139e1cb09b174bb369fca3aa34328fff7e");
        SHA256_DIGESTS = Collections.unmodifiableMap(m);
    }

    private static final Pattern SHADER_ERROR_PATTERN = Pattern.compile(
            "anime4k|user.?shader|shader.*(fail|error)|(fail|error).*shader|" +
            "hook tried (changing size of unscalable|to align unresizable) texture|" +
            "error: (framebuffer completeness check failed|texture could not be created)|" +
            "failed creating uniform buffer!", Pattern.CASE_INSENSITIVE);

    private Anime4kPresetPolicy() {
    }

    public static boolean isAllowedBasename(@Nullable String name) {
        return name != null && SHA256_DIGESTS.containsKey(name);
    }

    /**
     * 构造 mpv glsl-shaders 选项参数（POSIX 以冒号分隔并转义冒号）。
     * 任何非内置文件名或非法字符路径均抛出 IllegalArgumentException。
     */
    public static String buildShaderArgument(@Nullable List<String> paths, boolean windows) {
        if (paths == null) return "";
        String sep = windows ? ";" : ":";
        List<String> escaped = new ArrayList<>(paths.size());
        for (String path : paths) {
            if (path == null || !isAbsolutePath(path, windows)) {
                throw new IllegalArgumentException("仅允许内置 Anime4K 文件的绝对路径");
            }
            if (path.indexOf('\0') >= 0 || path.indexOf('\r') >= 0 || path.indexOf('\n') >= 0) {
                throw new IllegalArgumentException("仅允许内置 Anime4K 文件的绝对路径");
            }
            String base = basename(path, windows);
            if (!isAllowedBasename(base)) {
                throw new IllegalArgumentException("仅允许内置 Anime4K 文件的绝对路径");
            }
            escaped.add(path.replace(sep, "\\" + sep));
        }
        return join(escaped, sep);
    }

    public static boolean isShaderError(@Nullable String message) {
        return message != null && SHADER_ERROR_PATTERN.matcher(message).find();
    }

    private static boolean isAbsolutePath(String path, boolean windows) {
        if (windows) {
            return path.length() >= 3 && Character.isLetter(path.charAt(0)) && path.charAt(1) == ':' && (path.charAt(2) == '\\' || path.charAt(2) == '/');
        }
        return path.startsWith("/");
    }

    private static String basename(String path, boolean windows) {
        int i = Math.max(path.lastIndexOf('/'), windows ? path.lastIndexOf('\\') : -1);
        return i >= 0 ? path.substring(i + 1) : path;
    }

    private static String join(List<String> items, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(items.get(i));
        }
        return sb.toString();
    }
}
