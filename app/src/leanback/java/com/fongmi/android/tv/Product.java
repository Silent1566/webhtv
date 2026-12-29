package com.fongmi.android.tv;

import com.fongmi.android.tv.bean.Style;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.utils.ResUtil;

public class Product {

    public static int getDeviceType() {
        return 0;
    }

    /** 阅读器判定内容不归自己管时，回退到本 flavor 的播放流程。 */
    public static void registerReaderFallback() {
        com.fongmi.android.tv.ui.novel.NovelRouter.fallbackLauncher = (activity, key, id, name, pic, mark) ->
                com.fongmi.android.tv.ui.activity.VideoActivity.startSkippingDispatch(activity, key, id, name, pic, mark, false, false, null, null, null, System.currentTimeMillis());
    }

    public static int getColumn() {
        return Math.abs(PlayerSetting.getSize() - 7);
    }

    public static int getColumn(Style style) {
        return style.isLand() ? getColumn() - 1 : getColumn();
    }

    public static int[] getSpec(Style style) {
        int column = getColumn(style);
        // 末列溢出哪怕 1px，Leanback 跨行找焦点时也会跳过它。间距按 CustomRowPresenter 转换，
        // 两侧留白和圆形海报的外边距则与 XML 一样逐边取整。
        int gapPx = ResUtil.dp2px(ResUtil.dpOf(R.dimen.webhtv_size_tv_card_gap));
        float density = ResUtil.getDisplayMetrics().density;
        int space = 2 * Math.round(24 * density) + gapPx * (column - 1);
        if (style.isOval()) space += column * 2 * Math.round(8 * density);
        return getSpec(space, column, style);
    }

    public static int[] getSpec(int space, int column, Style style) {
        int base = ResUtil.getScreenWidth() - space;
        int width = base / column;
        int height = (int) (width / style.getRatio());
        return new int[]{width, height};
    }

    public static int getEms() {
        return Math.min(Math.round((float) ResUtil.getScreenWidth() / ResUtil.sp2px(24)), 35);
    }
}
