package com.fongmi.android.tv.ui.activity;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * 契约测试：播放详情页线路/画质/集数/分段/片尾芯片对齐 FongMi/TV 上游 selector_item 底色体系。
 *
 * 背景（用户 TV 截图确认）：这些芯片此前用 selector_video_item（深蓝黑 #E616202A 填充），
 * 当前生效项只剩黄色文字、亮色壁纸上看不到任何底色。上游 FongMi/TV（fongmi 分支）的
 * adapter_flag/adapter_quality/adapter_episode 统一用 selector_item：
 * focused → shape_item_focused、selected → shape_item_activated、默认 → shape_item_normal，
 * 选中底 40% 黑、常态底 20% 黑，直接可见。
 */
public class DetailChipSelectorContractTest {

    private static final String SELECTOR = "src/leanback/res/drawable/selector_item.xml";

    /** 用户点名 + 同屏可见的五个芯片 layout：线路、画质、集数、倒序/分段、片尾花絮。 */
    private static final String[] CHIP_LAYOUTS = {
            "src/leanback/res/layout/adapter_flag.xml",
            "src/leanback/res/layout/adapter_quality.xml",
            "src/leanback/res/layout/adapter_episode.xml",
            "src/leanback/res/layout/adapter_array.xml",
            "src/leanback/res/layout/adapter_part.xml",
    };

    @Test
    public void chipLayoutsUseUpstreamSelectorItem() throws Exception {
        for (String path : CHIP_LAYOUTS) {
            String layout = read(path);
            assertTrue(path + " 必须使用 selector_item（对齐 FongMi/TV 上游）",
                    layout.contains("android:background=\"@drawable/selector_item\""));
            assertFalse(path + " 不得再使用 selector_video_item（深蓝黑底在壁纸上不可见）",
                    layout.contains("selector_video_item"));
        }
    }

    @Test
    public void selectorItemCoversActivatedState() throws Exception {
        String selector = read(SELECTOR);
        // FlagAdapter/EpisodeAdapter/ArrayAdapter 以 setActivated() 标记当前生效，
        // QualityAdapter 走 setSelected()；两条状态都必须落到 shape_item_activated。
        assertTrue("selector_item 必须有 state_activated 分支（当前线路/当前集数用 activated 标记）",
                selector.contains("android:state_activated=\"true\""));
        assertTrue("selector_item 必须有 state_selected 分支（画质行用 selected 标记）",
                selector.contains("android:state_selected=\"true\""));
        assertTrue("activated 与 selected 必须同落 shape_item_activated",
                selector.contains("@drawable/shape_item_activated"));
        assertTrue("焦点态必须指向 shape_item_focused",
                selector.contains("android:state_focused=\"true\"")
                        && selector.contains("@drawable/shape_item_focused"));
    }

    @Test
    public void activatedShapeUsesItemOverlaySlotLikeUpstream() throws Exception {
        String shape = read("src/leanback/res/drawable/shape_item_activated.xml");
        // 上游 shape_item_activated 编译期填充是 @color/black_40；本项目已本地化为
        // ?attr/webhtvColorItemOverlay（默认值同为 black_40），由 ThemeBinder 随主题槽改写。
        assertTrue("选中底必须走条目遮罩槽（默认 40% 黑，对齐上游 black_40）",
                shape.contains("?attr/webhtvColorItemOverlay"));
        String focused = read("src/leanback/res/drawable/shape_item_focused.xml");
        assertTrue("焦点底同样走条目遮罩槽", focused.contains("?attr/webhtvColorItemOverlay"));
        assertTrue("焦点环必须走统一 tvFocusRing（本项目白环规范）",
                focused.contains("?attr/tvFocusRing"));
    }

    @Test
    public void adapterStateSemanticsUnchanged() throws Exception {
        // 底色切换不得改变当前生效的标记语义：三处 setActivated/setSelected 必须保留。
        assertTrue(read("src/leanback/java/com/fongmi/android/tv/ui/adapter/FlagAdapter.java")
                .contains("holder.binding.text.setActivated(item.isSelected());"));
        assertTrue(read("src/leanback/java/com/fongmi/android/tv/ui/adapter/EpisodeAdapter.java")
                .contains("holder.textView.setActivated(active);"));
        assertTrue(read("src/leanback/java/com/fongmi/android/tv/ui/adapter/QualityAdapter.java")
                .contains("holder.binding.text.setSelected(result.getUrl().getPosition() == position);"));
        assertTrue(read("src/leanback/java/com/fongmi/android/tv/ui/adapter/ArrayAdapter.java")
                .contains("holder.binding.text.setActivated(position == selectedPosition);"));
    }

    private static String read(String relative) throws Exception {
        Path root = Files.exists(Path.of("src")) ? Path.of("") : Path.of("app");
        return Files.readString(root.resolve(relative), StandardCharsets.UTF_8);
    }
}
