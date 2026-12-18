package com.fongmi.android.tv.ui.dialog;

import android.app.Dialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.leanback.widget.BaseGridView;
import androidx.leanback.widget.OnChildViewHolderSelectedListener;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.bean.Episode;
import com.fongmi.android.tv.bean.Flag;
import com.fongmi.android.tv.databinding.DialogEpisodeListBinding;
import com.fongmi.android.tv.ui.adapter.ArrayAdapter;
import com.fongmi.android.tv.ui.adapter.EpisodeAdapter;
import com.fongmi.android.tv.ui.adapter.FlagAdapter;
import com.fongmi.android.tv.ui.helper.EpisodeRangePolicy;
import com.fongmi.android.tv.ui.helper.EpisodeSeasonSegments;
import com.fongmi.android.tv.ui.helper.TmdbEpisodeGridPolicy;
import com.fongmi.android.tv.utils.KeyUtil;
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class EpisodeListDialog extends BaseAlertDialog implements FlagAdapter.OnClickListener, ArrayAdapter.OnClickListener, EpisodeAdapter.OnClickListener {

    private static final int TEXT_EPISODE_ROW_HEIGHT_DP = 40;

    private final List<Integer> segmentStarts;
    private final List<Integer> segmentEnds;
    private final List<Episode> allEpisodes;

    private DialogEpisodeListBinding binding;
    private EpisodeAdapter episodeAdapter;
    private ArrayAdapter arrayAdapter;
    private ArrayAdapter seasonAdapter;
    private FlagAdapter flagAdapter;
    private DialogInterface.OnDismissListener dismissListener;
    private List<Flag> flags;
    private int panelWidth;
    private boolean tmdbCard;
    private String fallbackStillUrl = "";
    private List<Integer> tmdbSeasons = List.of();
    private Map<Integer, Integer> tmdbSeasonCounts = Map.of();
    private List<EpisodeSeasonSegments.Segment> seasonSegments = List.of();
    private int selectedSeason = Integer.MIN_VALUE;
    private int selectedSegment;
    private int loadedEpisodeEnd;
    private boolean segmentAppendGuard;
    private boolean forceFirstSegment;

    public EpisodeListDialog() {
        segmentStarts = new ArrayList<>();
        segmentEnds = new ArrayList<>();
        allEpisodes = new ArrayList<>();
    }

    public static EpisodeListDialog create() {
        return new EpisodeListDialog();
    }

    public EpisodeListDialog flags(List<Flag> flags) {
        this.flags = flags;
        return this;
    }

    public EpisodeListDialog tmdbCard(boolean tmdbCard) {
        this.tmdbCard = tmdbCard;
        return this;
    }

    public EpisodeListDialog fallbackStill(String fallbackStillUrl) {
        this.fallbackStillUrl = fallbackStillUrl;
        return this;
    }

    public EpisodeListDialog seasons(List<Integer> seasons, Map<Integer, Integer> seasonCounts) {
        this.tmdbSeasons = seasons == null ? List.of() : seasons;
        this.tmdbSeasonCounts = seasonCounts == null ? Map.of() : seasonCounts;
        return this;
    }

    public EpisodeListDialog dismissListener(DialogInterface.OnDismissListener dismissListener) {
        this.dismissListener = dismissListener;
        return this;
    }

    /** 上次从全屏选集弹层按返回退出后，下次打开固定从 1-20 开始。 */
    public EpisodeListDialog startAtFirstSegment(boolean forceFirstSegment) {
        this.forceFirstSegment = forceFirstSegment;
        return this;
    }

    public void show(FragmentActivity activity) {
        for (Fragment fragment : activity.getSupportFragmentManager().getFragments()) if (fragment instanceof EpisodeListDialog) return;
        show(activity.getSupportFragmentManager(), null);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogEpisodeListBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        return builder().setView(getBinding().getRoot());
    }

    @Override
    protected void initView() {
        panelWidth = getPanelWidth();
        if (tmdbCard) {
            // TMDB 卡片模式：全屏显示，深色半透明背景，适中内边距
            binding.getRoot().setBackgroundColor(0x80111820);
            binding.getRoot().setPadding(ResUtil.dp2px(24), ResUtil.dp2px(20), ResUtil.dp2px(24), ResUtil.dp2px(16));
        }
        setRecyclerView();
        flagAdapter.addAll(flags == null ? new ArrayList<>() : flags);
        setEpisodes(getSelectedFlag());
        binding.flag.setSelectedPosition(flagAdapter.getPosition());
    }

    private void setRecyclerView() {
        int spacing = ResUtil.dp2px(8);
        // 全屏选集面板位置固定：屏蔽触摸/鼠标拖拽与滚轮平移，只允许遥控上下左右移动焦点并翻页。
        // 只拦手动输入，不影响 setSelectedPosition/scrollToPosition 的焦点驱动滚动。
        lockManualScroll(binding.flag);
        lockManualScroll(binding.season);
        lockManualScroll(binding.array);
        lockManualScroll(binding.episode);
        binding.flag.setHorizontalSpacing(spacing);
        binding.flag.setRowHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
        binding.flag.setAdapter(flagAdapter = new FlagAdapter(this));
        flagAdapter.setOnKeyListener((view, keyCode, event) -> onFlagKey(event));
        binding.array.setHorizontalSpacing(spacing);
        binding.array.setRowHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
        binding.array.setAdapter(arrayAdapter = new ArrayAdapter(this));
        arrayAdapter.setOnKeyListener((view, keyCode, event) -> onArrayKey(event));
        binding.array.setOnKeyListener((view, keyCode, event) -> onArrayKey(event));
        binding.season.setHorizontalSpacing(spacing);
        binding.season.setRowHeight(ViewGroup.LayoutParams.WRAP_CONTENT);
        // 复用分段按钮的 adapter/布局，季度按钮与分段按钮样式自然一致；
        // 只取 onSegmentClick 当"选季"，其余回调（换序/正反播）与季度无关。
        binding.season.setAdapter(seasonAdapter = new ArrayAdapter(new ArrayAdapter.OnClickListener() {
            @Override
            public void onRevSort() {
            }

            @Override
            public void onRevPlay(TextView view) {
            }

            @Override
            public void onSegmentClick(int position) {
                onSeasonClick(position);
            }

            @Override
            public void onSegmentFocus(int position) {
            }
        }));
        seasonAdapter.setOnKeyListener((view, keyCode, event) -> onSeasonKey(event));
        binding.season.setOnKeyListener((view, keyCode, event) -> onSeasonKey(event));
        binding.episode.setHorizontalSpacing(spacing);
        binding.episode.setVerticalSpacing(spacing);
        // 面板顶部（线路/季度/分段）固定不滚动，只让集数列表自身滚动：
        // 根布局已改为 LinearLayoutCompat，不能再关闭列表自身滚动把滚动交给父容器。
        binding.episode.setNestedScrollingEnabled(true);
        if (tmdbCard) binding.episode.setFocusScrollStrategy(BaseGridView.FOCUS_SCROLL_ITEM);
        binding.episode.setAdapter(episodeAdapter = new EpisodeAdapter(this, getEpisodeContentWidth()));
        episodeAdapter.setUseTmdbCard(tmdbCard);
        // 弹层自建 adapter，不共享播放页那个实例；不设兜底图的话无 TMDB 数据的集永远是无图卡片
        episodeAdapter.setFallbackStillUrl(fallbackStillUrl);
        episodeAdapter.setOnKeyListener((view, keyCode, event) -> onEpisodeKey(event));
        binding.episode.setOnKeyListener((view, keyCode, event) -> onEpisodeKey(event));
        binding.flag.setOnKeyListener((view, keyCode, event) -> onFlagKey(event));
        binding.array.addOnChildViewHolderSelectedListener(new OnChildViewHolderSelectedListener() {
            @Override
            public void onChildViewHolderSelected(@NonNull RecyclerView parent, @Nullable RecyclerView.ViewHolder child, int position, int subposition) {
                if (child != null) selectSegment(position, true);
            }
        });
        binding.episode.addOnChildViewHolderSelectedListener(new OnChildViewHolderSelectedListener() {
            @Override
            public void onChildViewHolderSelected(@NonNull RecyclerView parent, @Nullable RecyclerView.ViewHolder child, int position, int subposition) {
                if (child != null) alignEpisodeScroll(position);
            }
        });
    }

    /**
     * 全屏选集面板位置固定：拦手指/鼠标拖拽平移，但保留点击（点一下选中目标集、再点播放）。
     * 只把"超过阈值的拖动"判定为拖拽并消费；DOWN 与轻微移动照常交给 RecyclerView，
     * 点击才能落到卡片上触发选中/播放。鼠标滚轮、空中鼠标的通用运动事件仍全部拦截。
     * 遥控按键走 dispatchKeyEvent、焦点滚动走 setSelectedPosition/scrollToPosition，均不受影响。
     * 注意不能无条件 return true —— 那会在 RecyclerView.dispatchTouchEvent 之前消费 DOWN，
     * 子 View 永远收不到点击，表现为"列表卡死、手指选集无反应"。
     */
    private void lockManualScroll(BaseGridView grid) {
        // 用系统 touch slop（与 RecyclerView 判定滚动的阈值一致），保证拖动刚越阈值就被拦，
        // 列表来不及平移；同时低于该阈值的手指抖动仍算点击，不误伤选集。
        int slop = ViewConfiguration.get(requireContext()).getScaledTouchSlop();
        grid.setOnTouchInterceptListener(new BaseGridView.OnTouchInterceptListener() {
            private float downX;
            private float downY;
            private boolean dragging;

            @Override
            public boolean onInterceptTouchEvent(MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = event.getX();
                        downY = event.getY();
                        dragging = false;
                        return false;
                    case MotionEvent.ACTION_MOVE:
                        if (!dragging && Math.abs(event.getX() - downX) + Math.abs(event.getY() - downY) > slop) {
                            dragging = true;
                            clearPressed(grid);
                        }
                        return dragging;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        boolean wasDragging = dragging;
                        dragging = false;
                        return wasDragging;
                    default:
                        return false;
                }
            }
        });
        grid.setOnMotionInterceptListener(event -> true);
    }

    private void clearPressed(BaseGridView grid) {
        for (int i = 0; i < grid.getChildCount(); i++) grid.getChildAt(i).setPressed(false);
    }

    private int getPanelWidth() {
        // 文本与卡片模式统一使用全屏宽度，避免长剧名在右侧窄抽屉中被截断
        return ResUtil.getScreenWidth(requireContext());
    }

    private int getEpisodeContentWidth() {
        return panelWidth - ResUtil.dp2px(40);
    }

    private Flag getSelectedFlag() {
        if (flagAdapter == null || flagAdapter.getItemCount() == 0) return null;
        return flagAdapter.get(flagAdapter.getPosition());
    }

    private void setEpisodes(Flag flag) {
        if (flag == null) return;
        List<Episode> sourceEpisodes = flag.getEpisodes();
        seasonSegments = EpisodeSeasonSegments.build(sourceEpisodes.size(), tmdbSeasons, tmdbSeasonCounts);
        selectedSeason = defaultSeason(sourceEpisodes);
        renderSeasons();
        bindEpisodesForSeason(sourceEpisodes);
    }

    /** 默认落在当前播放集所属的季，让弹层一打开就停在用户正在看的地方。 */
    private int defaultSeason(List<Episode> sourceEpisodes) {
        if (seasonSegments.isEmpty()) return Integer.MIN_VALUE;
        int index = EpisodeSeasonSegments.indexOf(seasonSegments, getSelectedEpisodePosition(sourceEpisodes));
        return seasonSegments.get(index < 0 ? 0 : index).season();
    }

    private void renderSeasons() {
        boolean hasSeasons = !seasonSegments.isEmpty();
        binding.seasonLabel.setVisibility(hasSeasons ? View.VISIBLE : View.GONE);
        binding.season.setVisibility(hasSeasons ? View.VISIBLE : View.GONE);
        if (!hasSeasons) {
            seasonAdapter.clear();
            return;
        }
        List<String> labels = new ArrayList<>();
        int selectedIndex = 0;
        for (int i = 0; i < seasonSegments.size(); i++) {
            int season = seasonSegments.get(i).season();
            labels.add(seasonLabel(season));
            if (season == selectedSeason) selectedIndex = i;
        }
        seasonAdapter.addAll(labels);
        seasonAdapter.setSelectedPosition(selectedIndex);
        // 向下的焦点目标要看分段行是否显示，这里还不知道；统一由随后的 setSegments 设置。
        binding.season.setSelectedPosition(selectedIndex);
    }

    private String seasonLabel(int season) {
        return EpisodeSeasonSegments.isOther(season)
                ? getString(R.string.detail_season_other)
                : getString(R.string.detail_season_format, season);
    }

    private void onSeasonClick(int position) {
        if (position < 0 || position >= seasonSegments.size()) return;
        int season = seasonSegments.get(position).season();
        if (season == selectedSeason) return;
        selectedSeason = season;
        seasonAdapter.setSelectedPosition(position);
        Flag flag = getSelectedFlag();
        if (flag != null) bindEpisodesForSeason(flag.getEpisodes());
    }

    /** 按当前季切出子列表，再据此重建分段按钮与选集网格。 */
    private void bindEpisodesForSeason(List<Episode> sourceEpisodes) {
        List<Episode> episodes = visibleEpisodes(sourceEpisodes);
        allEpisodes.clear();
        allEpisodes.addAll(episodes);
        int column = tmdbCard ? getTmdbCardColumn() : getTextColumn(episodes);
        binding.episode.setNumColumns(column);
        if (!tmdbCard) binding.episode.setColumnWidth(getTextColumnWidth(column));
        episodeAdapter.setUseTmdbCard(tmdbCard);
        episodeAdapter.setGridMode(tmdbCard);
        episodeAdapter.setVerticalGridMode(true);
        episodeAdapter.setColumn(column);
        setSegments(episodes.size());
        setSegmentEpisodes(selectedSegment);
        if (forceFirstSegment) scrollToEpisode(0, false);
        else scrollToSelectedEpisode();
    }

    private List<Episode> visibleEpisodes(List<Episode> sourceEpisodes) {
        if (seasonSegments.isEmpty()) return sourceEpisodes;
        List<Episode> sliced = EpisodeSeasonSegments.slice(sourceEpisodes, seasonSegments, selectedSeason);
        if (!sliced.isEmpty()) return sliced;
        // 源列表在 segments 快照之后被改短时切不出内容，回退成完整列表。必须同步清掉选中季，
        // 否则 seasonOffset() 仍返回该季起点，会在已是全局编号的列表上再叠一次偏移。
        selectedSeason = Integer.MIN_VALUE;
        return sourceEpisodes;
    }

    /** 当前季在源列表里的起始下标；用于把分段标签还原成全局集号。 */
    private int seasonOffset() {
        if (seasonSegments.isEmpty()) return 0;
        for (EpisodeSeasonSegments.Segment segment : seasonSegments) {
            if (segment.season() == selectedSeason) return segment.start();
        }
        return 0;
    }

    private void setSegments(int size) {
        int segment = tmdbCard ? getTmdbEpisodeSegmentSize(size) : getEpisodeSegmentSize(size);
        List<String> items = new ArrayList<>();
        int selectedEpisode = getSelectedEpisodePosition(allEpisodes);
        segmentStarts.clear();
        segmentEnds.clear();
        // 分段标签加上季偏移，显示全局集号（第 7 季 = 196-215），与详情页编号一致
        int offset = seasonOffset();
        // 修复：对于 tmdbCard 模式，始终创建分段（即使 size <= segment），避免一次性加载所有剧集
        if (tmdbCard) {
            for (int i = 0; i < size; i += segment) {
                segmentStarts.add(i);
                int end = Math.min(i + segment, size);
                segmentEnds.add(end);
                items.add((offset + i + 1) + "-" + (offset + end));
            }
        } else if (size > segment) {
            for (int i = 0; i < size; i += segment) {
                segmentStarts.add(i);
                int end = Math.min(i + segment, size);
                segmentEnds.add(end);
                items.add((offset + i + 1) + "-" + (offset + end));
            }
        }
        selectedSegment = forceFirstSegment ? 0 : resolveSelectedSegment(selectedEpisode);
        arrayAdapter.setSegmentSize(segment);
        arrayAdapter.addAll(items);
        binding.array.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
        // 焦点链：线路 -> 季度(有则) -> 分段(有则) -> 选集，声明式 ID 与按键处理必须一致
        boolean hasSeason = !seasonSegments.isEmpty();
        flagAdapter.setNextFocusDown(hasSeason ? R.id.season : items.isEmpty() ? R.id.episode : R.id.array);
        if (hasSeason) seasonAdapter.setNextFocus(R.id.flag, items.isEmpty() ? R.id.episode : R.id.array);
        arrayAdapter.setNextFocus(hasSeason ? R.id.season : R.id.flag, R.id.episode);
        episodeAdapter.setNextFocusUp(items.isEmpty() ? hasSeason ? R.id.season : R.id.flag : R.id.array);
        episodeAdapter.setNextFocusDown(0);
    }

    private int getTextColumn(List<Episode> episodes) {
        return Math.min(2, EpisodeAdapter.getColumn(episodes, getEpisodeContentWidth()));
    }

    private int getTextColumnWidth(int column) {
        return (getEpisodeContentWidth() - ResUtil.dp2px(8) * (Math.max(1, column) - 1)) / Math.max(1, column);
    }

    private int resolveSelectedSegment(int episodePosition) {
        if (segmentStarts.isEmpty()) return 0;
        for (int i = 0; i < segmentStarts.size(); i++) {
            if (episodePosition >= segmentStarts.get(i) && episodePosition < segmentEnds.get(i)) return i;
        }
        return 0;
    }

    private void selectSegment(int position, boolean keepSegmentFocus) {
        if (segmentAppendGuard) return;
        if (position < 0 || position >= segmentStarts.size() || position == selectedSegment) return;
        selectedSegment = position;
        setSegmentEpisodes(position);
        if (keepSegmentFocus) keepArrayFocus(position);
    }

    private void setSegmentEpisodes(int position) {
        if (segmentStarts.isEmpty()) {
            episodeAdapter.addAll(allEpisodes);
            loadedEpisodeEnd = allEpisodes.size();
            updateEpisodeContentHeight();
            return;
        }
        position = Math.max(0, Math.min(position, segmentStarts.size() - 1));
        int start = segmentStarts.get(position);
        int end = segmentEnds.get(position);
        episodeAdapter.addAll(EpisodeRangePolicy.slice(allEpisodes, new EpisodeRangePolicy.Range("", start, end, position == selectedSegment)));
        loadedEpisodeEnd = end;
        updateEpisodeContentHeight();
    }

    private void updateEpisodeContentHeight() {
        // 面板高度由布局的 layout_weight 决定：顶部线路/季度/分段固定，集数列表占据剩余空间。
        // 早期这里按内容行数撑高列表、再滚根容器，会把顶部行挤出屏幕；现在只刷新布局，不改高度。
        if (binding == null) return;
        binding.episode.requestLayout();
    }

    private int getEpisodeContentHeight() {
        int count = Math.max(0, episodeAdapter.getItemCount());
        if (count == 0) return ViewGroup.LayoutParams.WRAP_CONTENT;
        int column = Math.max(1, episodeAdapter.getColumn());
        int rows = Math.max(1, (count + column - 1) / column);
        int spacing = ResUtil.dp2px(8);
        int rowHeight = getEpisodeRowHeight();
        return rowHeight * rows + spacing * Math.max(0, rows - 1) + binding.episode.getPaddingTop() + binding.episode.getPaddingBottom();
    }

    private int getEpisodeRowHeight() {
        return tmdbCard
                ? ResUtil.dp2px(EpisodeAdapter.GRID_CARD_HEIGHT_DP + EpisodeAdapter.GRID_CARD_BOTTOM_MARGIN_DP)
                : ResUtil.dp2px(TEXT_EPISODE_ROW_HEIGHT_DP);
    }

    private void alignEpisodeScroll(int position) {
        if (position == RecyclerView.NO_POSITION || episodeAdapter == null) return;
        // 焦点行由 VerticalGridView 自身滚动定位（配合 focusScrollStrategy），
        // 不再滚动根容器——那会把顶部的线路/季度/分段行一起推出屏幕。
        // 这里只做兜底：目标行不在可视区时把列表滚到该行首。
        int column = Math.max(1, episodeAdapter.getColumn());
        int rowStart = Math.max(0, position - position % column);
        binding.episode.post(() -> {
            if (binding == null) return;
            RecyclerView.ViewHolder holder = binding.episode.findViewHolderForAdapterPosition(position);
            if (holder == null) binding.episode.scrollToPosition(rowStart);
        });
    }

    private void keepArrayFocus(int position) {
        binding.array.post(() -> {
            if (binding == null) return;
            binding.array.setSelectedPosition(position);
            RecyclerView.ViewHolder holder = binding.array.findViewHolderForAdapterPosition(position);
            if (holder != null) holder.itemView.requestFocus();
            else binding.array.requestFocus();
        });
    }

    private boolean onFlagKey(KeyEvent event) {
        if (!KeyUtil.isActionDown(event) || !KeyUtil.isDownKey(event)) return false;
        focusLowerFromFlag();
        return true;
    }

    private boolean onSeasonKey(KeyEvent event) {
        if (!KeyUtil.isActionDown(event)) return false;
        if (KeyUtil.isUpKey(event)) {
            focusFlag();
            return true;
        }
        if (KeyUtil.isDownKey(event)) {
            if (isVisible(binding.array) && arrayAdapter.getItemCount() > 0) focusArray();
            else focusPosition(binding.episode, episodeAdapter.getPosition());
            return true;
        }
        return false;
    }

    private boolean onArrayKey(KeyEvent event) {
        if (!KeyUtil.isActionDown(event)) return false;
        if (KeyUtil.isUpKey(event)) {
            focusUpperFromArray();
            return true;
        }
        if (KeyUtil.isDownKey(event)) {
            focusEpisodeFromArray();
            return true;
        }
        return false;
    }

    private boolean onEpisodeKey(KeyEvent event) {
        if (!KeyUtil.isActionDown(event)) return false;
        if (KeyUtil.isDownKey(event)) return focusLowerFromEpisode();
        if (KeyUtil.isLeftKey(event) || KeyUtil.isRightKey(event)) {
            int position = getFocusedPosition(binding.episode);
            if (position == RecyclerView.NO_POSITION) return false;
            int column = Math.max(1, episodeAdapter.getColumn());
            int target = TmdbEpisodeGridPolicy.horizontalFocusTarget(position, column, episodeAdapter.getItemCount(), KeyUtil.isRightKey(event));
            if (target != TmdbEpisodeGridPolicy.NO_FOCUS_TARGET) return focusPosition(binding.episode, target);
            // 行首向左 / 行尾向右才替换翻页；上下键只负责追加。
            int absolute = absoluteEpisodePosition(position);
            return turnEpisodePage(KeyUtil.isRightKey(event) ? 1 : -1, absolute);
        }
        if (!KeyUtil.isUpKey(event)) return false;
        int position = getFocusedPosition(binding.episode);
        int column = Math.max(1, episodeAdapter.getColumn());
        if (position == RecyclerView.NO_POSITION || position >= column) return false;
        focusUpperFromEpisode();
        return true;
    }

    private boolean focusLowerFromEpisode() {
        int position = getFocusedPosition(binding.episode);
        int column = Math.max(1, episodeAdapter.getColumn());
        int count = episodeAdapter.getItemCount();
        // 正下方有卡片时交给 Leanback 原生逐行移动；撞底才追加下一段。
        if (position == RecyclerView.NO_POSITION || position + column < count) return false;
        int target = TmdbEpisodeGridPolicy.verticalFocusTarget(position, column, count, true);
        if (target != TmdbEpisodeGridPolicy.NO_FOCUS_TARGET) return focusPosition(binding.episode, target);
        return appendNextEpisodeSegment();
    }

    /** 已显示位置在整季集数里的真实下标，追加多段后左右翻页仍按它算目标段。 */
    private int absoluteEpisodePosition(int adapterPosition) {
        List<Episode> shown = episodeAdapter.getItems();
        if (shown == null || adapterPosition < 0 || adapterPosition >= shown.size()) return getSelectedEpisodePosition(allEpisodes);
        int index = allEpisodes.indexOf(shown.get(adapterPosition));
        return index >= 0 ? index : getSelectedEpisodePosition(allEpisodes);
    }

    /** 下键撞底：追加下一段，保持已显示的旧段不动。 */
    private boolean appendNextEpisodeSegment() {
        if (segmentAppendGuard || segmentStarts.isEmpty() || allEpisodes.isEmpty()) return false;
        if (loadedEpisodeEnd >= allEpisodes.size()) return false;
        int segment = -1;
        for (int i = 0; i < segmentStarts.size(); i++) if (segmentStarts.get(i) == loadedEpisodeEnd) { segment = i; break; }
        if (segment < 0) return false;
        int start = segmentStarts.get(segment);
        int end = segmentEnds.get(segment);
        if (start >= end) return false;
        int focusIndex = episodeAdapter.getItemCount();
        segmentAppendGuard = true;
        try {
            episodeAdapter.append(EpisodeRangePolicy.slice(allEpisodes, new EpisodeRangePolicy.Range("", start, end, false)));
            loadedEpisodeEnd = end;
            selectedSegment = segment;
            arrayAdapter.setSelectedPosition(segment);
            binding.array.setSelectedPosition(segment);
            updateEpisodeContentHeight();
            return focusPosition(binding.episode, focusIndex);
        } finally {
            binding.episode.post(() -> segmentAppendGuard = false);
        }
    }

    /** 左右键撞行边界：替换成上/下一段，焦点接新段末集/首集。 */
    private boolean turnEpisodePage(int direction, int absolutePosition) {
        if (segmentAppendGuard || segmentStarts.isEmpty() || allEpisodes.isEmpty()) return false;
        int current = 0;
        for (int i = 0; i < segmentStarts.size(); i++) {
            if (absolutePosition >= segmentStarts.get(i) && absolutePosition < segmentEnds.get(i)) { current = i; break; }
        }
        int target = current + direction;
        if (target < 0 || target >= segmentStarts.size()) return false;
        segmentAppendGuard = true;
        try {
            selectedSegment = target;
            setSegmentEpisodes(target);
            arrayAdapter.setSelectedPosition(target);
            binding.array.setSelectedPosition(target);
            int focusIndex = direction > 0 ? 0 : Math.max(0, episodeAdapter.getItemCount() - 1);
            return focusPosition(binding.episode, focusIndex);
        } finally {
            binding.episode.post(() -> segmentAppendGuard = false);
        }
    }

    private void focusUpperFromEpisode() {
        if (isVisible(binding.array) && arrayAdapter.getItemCount() > 0) focusArray();
        else focusUpperFromArray();
    }

    /** 分段行往上：有季度行就落季度，否则落线路。 */
    private void focusUpperFromArray() {
        if (isVisible(binding.season) && seasonAdapter.getItemCount() > 0) focusSeason();
        else focusFlag();
    }

    private void focusLowerFromFlag() {
        if (isVisible(binding.season) && seasonAdapter.getItemCount() > 0) focusSeason();
        else if (isVisible(binding.array) && arrayAdapter.getItemCount() > 0) focusArray();
        else focusPosition(binding.episode, episodeAdapter.getPosition());
    }

    private void focusEpisodeFromArray() {
        int position = binding.array.getSelectedPosition();
        selectSegment(position, false);
        focusPosition(binding.episode, getSegmentFocusPosition(position));
    }

    private int getSegmentFocusPosition(int position) {
        if (position < 0 || position >= segmentStarts.size()) return episodeAdapter.getPosition();
        int selectedEpisode = getSelectedEpisodePosition(allEpisodes);
        int start = segmentStarts.get(position);
        int end = segmentEnds.get(position);
        return selectedEpisode >= start && selectedEpisode < end ? selectedEpisode - start : 0;
    }

    private void focusFlag() {
        focusPosition(binding.flag, flagAdapter.getPosition());
    }

    private void focusArray() {
        int position = Math.max(0, binding.array.getSelectedPosition());
        focusPosition(binding.array, position);
    }

    private void focusFlagRow() {
        int position = Math.max(0, binding.flag.getSelectedPosition());
        focusPosition(binding.flag, position);
    }

    private void focusSeason() {
        int position = Math.max(0, binding.season.getSelectedPosition());
        focusPosition(binding.season, position);
    }

    private int getFocusedPosition(RecyclerView recycler) {
        View child = recycler.getFocusedChild();
        return child == null ? RecyclerView.NO_POSITION : recycler.getChildAdapterPosition(child);
    }

    private boolean focusPosition(BaseGridView grid, int position) {
        if (grid.getAdapter() == null || grid.getAdapter().getItemCount() == 0) return false;
        int target = Math.max(0, Math.min(position, grid.getAdapter().getItemCount() - 1));
        RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(target);
        if (holder != null) return holder.itemView.requestFocus();
        // 目标在屏幕外：setSelectedPosition 的 attach 回调在部分设备上不触发，按键会被吞掉。
        // 补一条主动滚动 + 延迟重试的路径，确保焦点一定落到目标行；重试有上限。
        grid.setSelectedPosition(target, attached -> attached.itemView.requestFocus());
        grid.scrollToPosition(target);
        grid.postDelayed(() -> {
            if (isFocusInside(grid)) return;
            RecyclerView.ViewHolder next = grid.findViewHolderForAdapterPosition(target);
            if (next != null) next.itemView.requestFocus();
        }, 64);
        return true;
    }

    private boolean isVisible(View view) {
        return view.getVisibility() == View.VISIBLE;
    }

    private boolean isFocusInside(View view) {
        View focus = getDialog() == null ? null : getDialog().getCurrentFocus();
        if (focus == null) focus = requireActivity().getCurrentFocus();
        while (focus != null) {
            if (focus == view) return true;
            android.view.ViewParent parent = focus.getParent();
            focus = parent instanceof View ? (View) parent : null;
        }
        return false;
    }

    private int getEpisodeSegmentSize(int size) {
        return size <= 60 ? 20 : 40;
    }

    private int getTmdbEpisodeSegmentSize(int size) {
        // 强制使用固定分段大小，避免一次性加载过多剧集导致卡顿
        if (size <= 30) return size;  // 30集以下不分段
        if (size <= 100) return 30;   // 31-100集，每段30集
        return 40;                    // 100集以上，每段40集
    }

    private int getTmdbCardColumn() {
        return TmdbEpisodeGridPolicy.tvAdaptiveSpanCount(getResources().getConfiguration().screenWidthDp);
    }

    private void scrollToSelectedEpisode() {
        int position = getSelectedEpisodePosition(allEpisodes);
        scrollToSegment(position);
        scrollToEpisode(position - getSegmentStart(selectedSegment), true);
    }

    private void scrollToSegment(int episodePosition) {
        if (segmentStarts.isEmpty()) return;
        selectedSegment = resolveSelectedSegment(episodePosition);
        binding.array.setSelectedPosition(selectedSegment);
        binding.array.scrollToPosition(selectedSegment);
    }

    private int getSegmentStart(int position) {
        if (position < 0 || position >= segmentStarts.size()) return 0;
        return segmentStarts.get(position);
    }

    private int getSelectedEpisodePosition(List<Episode> episodes) {
        if (episodes == null || episodes.isEmpty()) return 0;
        for (int i = 0; i < episodes.size(); i++) if (episodes.get(i).isSelected()) return i;
        return 0;
    }

    private void scrollToEpisode(int position, boolean requestFocus) {
        if (position < 0 || position >= episodeAdapter.getItemCount()) return;
        binding.episode.post(() -> {
            if (binding == null) return;
            binding.episode.setSelectedPosition(position);
            if (requestFocus) focusPosition(binding.episode, position);
            alignEpisodeScroll(position);
        });
    }

    @Override
    public void onItemClick(Flag item) {
        ((FlagAdapter.OnClickListener) requireActivity()).onItemClick(item);
        flagAdapter.notifyItemRangeChanged(0, flagAdapter.getItemCount());
        setEpisodes(item);
    }

    @Override
    public void onItemClick(Episode item) {
        ((EpisodeAdapter.OnClickListener) requireActivity()).onItemClick(item);
        dismiss();
    }

    @Override
    public void onRevSort() {
    }

    @Override
    public void onRevPlay(TextView view) {
    }

    @Override
    public void onSegmentClick(int position) {
        selectSegment(position, true);
    }

    @Override
    public void onSegmentFocus(int position) {
        selectSegment(position, true);
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (dismissListener != null) dismissListener.onDismiss(dialog);
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable android.os.Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        // 全屏选集面板：第一次返回先把焦点送回「1-20」分页 chip，第二次才关闭弹层。
        // 个别线路集数不足一个分段时分段行整块 GONE：此时返回键回退到面板顶端行
        // （季 → 线路），同样先聚焦再按一次才关闭，避免遥控直接退出集数列表。
        dialog.setOnKeyListener((d, keyCode, event) -> {
            if (keyCode != KeyEvent.KEYCODE_BACK || event.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (binding == null) return false;
            boolean arrayUsable = isVisible(binding.array) && arrayAdapter != null && arrayAdapter.getItemCount() > 0;
            if (arrayUsable) {
                if (isFocusInside(binding.array)) return false;
                focusArray();
                return true;
            }
            if (!isFocusInside(binding.episode)) return false;
            if (isVisible(binding.season) && seasonAdapter != null && seasonAdapter.getItemCount() > 0) {
                focusSeason();
                return true;
            }
            if (isVisible(binding.flag) && flagAdapter != null && flagAdapter.getItemCount() > 0) {
                focusFlagRow();
                return true;
            }
            return false;
        });
        Window window = dialog.getWindow();
        if (window != null) {
            window.setWindowAnimations(0);
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(0f);
        }
        return dialog;
    }

    @Override
    public void onStart() {
        super.onStart();
        Window window = getDialog() == null ? null : getDialog().getWindow();
        if (window == null || binding == null) return;
        window.getDecorView().setPadding(0, 0, 0, 0);
        clearParentPaddingAndFillHeight();
        // 选集对话框统一全屏居中显示，文本模式不再使用右侧侧抽屉
        int gravity = Gravity.CENTER;
        int width = WindowManager.LayoutParams.MATCH_PARENT;
        window.setGravity(gravity);
        WindowManager.LayoutParams params = window.getAttributes();
        params.width = width;
        params.height = WindowManager.LayoutParams.MATCH_PARENT;
        params.gravity = gravity;
        params.x = 0;
        params.y = 0;
        window.setAttributes(params);
        window.setLayout(width, WindowManager.LayoutParams.MATCH_PARENT);
        binding.getRoot().post(() -> {
            clearParentPaddingAndFillHeight();
            window.setLayout(width, WindowManager.LayoutParams.MATCH_PARENT);
        });
    }

    private void clearParentPaddingAndFillHeight() {
        View view = binding.getRoot();
        fillHeight(view);
        while (view.getParent() instanceof View parent) {
            if (parent instanceof ViewGroup group) group.setPadding(0, 0, 0, 0);
            fillHeight(parent);
            view = parent;
        }
    }

    private void fillHeight(View view) {
        ViewGroup.LayoutParams params = view.getLayoutParams();
        if (params != null) {
            params.width = ViewGroup.LayoutParams.MATCH_PARENT;
            params.height = ViewGroup.LayoutParams.MATCH_PARENT;
            view.setLayoutParams(params);
        }
        view.setMinimumHeight(ResUtil.getScreenHeight(requireContext()));
    }
}
