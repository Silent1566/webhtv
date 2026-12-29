package com.fongmi.android.tv.ui.custom;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.KeyEvent;
import android.view.View;

import androidx.leanback.widget.ArrayObjectAdapter;
import androidx.leanback.widget.HorizontalGridView;
import androidx.leanback.widget.ItemBridgeAdapter;
import androidx.leanback.widget.ListRow;
import androidx.leanback.widget.ListRowPresenter;
import androidx.leanback.widget.VerticalGridView;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Product;
import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Style;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.ui.presenter.VodPresenter;
import com.fongmi.android.tv.utils.ResUtil;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.shadows.ShadowLooper;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = App.class, qualifiers = "w960dp-h540dp-land-xhdpi")
@ConscryptMode(ConscryptMode.Mode.OFF)
public class VodRowFocusTest {

    private View host;
    private VerticalGridView vertical;
    private CustomRowPresenter rows;
    private boolean reachedEnd;

    @Before
    public void setUp() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setTheme(R.style.Theme_App);
        host = activity.getLayoutInflater().inflate(R.layout.fragment_type, null);
        activity.setContentView(host);
        vertical = host.findViewById(R.id.recycler);
        vertical.setVerticalSpacing(ResUtil.dp2px(16));
        rows = new CustomRowPresenter(ResUtil.dpOf(R.dimen.webhtv_size_tv_card_gap), end -> reachedEnd = end);
    }

    @Test
    public void downKeepsLastColumnAcrossFullRowsAndStopsAtLastAvailablePoster() {
        PlayerSetting.putSize(3);
        focusLastPoster(Style.rect(), 4, 4, 4, 3);
        downTo(1, 3);
        downTo(2, 3);
        downTo(3, 2);
    }

    @Test
    public void downKeepsLastColumnAcrossPosterStylesAndSizes() {
        for (Style style : new Style[]{Style.rect(), Style.get(1, 0, 1.33f), Style.get(0, 1, 1f)}) {
            for (int size = 0; size <= 3; size++) {
                PlayerSetting.putSize(size);
                int columns = Product.getColumn(style);
                focusLastPoster(style, columns, columns);
                downTo(1, columns - 1);
            }
        }
    }

    @Test
    // 1.7 倍密度下，两侧 24dp 各占 41px，合并后截断却只有 81px。
    @Config(qualifiers = "w960dp-h540dp-land-272dpi")
    public void fractionalDensityKeepsLastPosterFullyFocusable() {
        PlayerSetting.putSize(2);
        focusLastPoster(Style.rect(), 5, 5);
        downTo(1, 4);
        focusLastPoster(Style.get(0, 1, 1f), 5, 5);
        downTo(1, 4);
    }

    @Test
    public void rightAtLastPosterStillReachesCategoryEdge() {
        PlayerSetting.putSize(2);
        focusLastPoster(Style.rect(), 5);
        assertTrue(vertical.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT)));
        assertTrue(reachedEnd);
    }

    private void focusLastPoster(Style style, int... counts) {
        ArrayObjectAdapter adapter = new ArrayObjectAdapter(rows);
        VodPresenter posters = new VodPresenter(null, style);
        for (int count : counts) {
            ArrayObjectAdapter row = new ArrayObjectAdapter(posters);
            for (int i = 0; i < count; i++) {
                Vod vod = new Vod();
                vod.setName("Poster " + (adapter.size() + 1) + "-" + (i + 1));
                row.add(vod);
            }
            adapter.add(new ListRow(row));
        }
        vertical.setAdapter(new ItemBridgeAdapter(adapter));
        vertical.setSelectedPosition(0);
        layout();
        View last = grid(0).findViewHolderForAdapterPosition(counts[0] - 1).itemView;
        assertTrue(last.requestFocus());
        layout();
    }

    private void downTo(int row, int column) {
        View next = host.findFocus().focusSearch(View.FOCUS_DOWN);
        assertNotNull(next);
        assertTrue(next.requestFocus());
        layout();
        HorizontalGridView grid = grid(row);
        assertEquals("row " + row, column, grid.getSelectedPosition());
        assertTrue(grid.hasFocus());
        assertTrue(next.hasFocus());
        assertTrue(grid.findViewHolderForAdapterPosition(0).itemView.getLeft() >= 0);
        assertTrue(next.getRight() <= grid.getWidth());
    }

    private HorizontalGridView grid(int position) {
        ItemBridgeAdapter.ViewHolder bridge = (ItemBridgeAdapter.ViewHolder) vertical.findViewHolderForAdapterPosition(position);
        assertNotNull("row " + position, bridge);
        return ((ListRowPresenter.ViewHolder) rows.getRowViewHolder(bridge.getViewHolder())).getGridView();
    }

    private void layout() {
        ShadowLooper.idleMainLooper();
        int width = ResUtil.getScreenWidth();
        int height = ResUtil.getScreenHeight();
        host.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        host.layout(0, 0, width, height);
    }
}
