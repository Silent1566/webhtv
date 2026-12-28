package com.fongmi.android.tv.model;

import androidx.arch.core.executor.ArchTaskExecutor;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.Constant;
import com.fongmi.android.tv.api.SiteApi;
import com.fongmi.android.tv.api.config.VodConfig;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.fongmi.android.tv.bean.Vod;
import com.fongmi.android.tv.event.RefreshEvent;
import com.fongmi.android.tv.exception.ExtractException;
import com.fongmi.android.tv.playback.PlaybackResult;
import com.fongmi.android.tv.playback.vod.VodDetailRecovery;
import com.fongmi.android.tv.playback.vod.VodPlayRequest;
import com.fongmi.android.tv.playback.vod.VodPlaybackController;
import com.fongmi.android.tv.player.Source;
import com.fongmi.android.tv.player.extractor.Thunder;
import com.fongmi.android.tv.player.karaoke.KaraokeResult;
import com.fongmi.android.tv.setting.PlayerSetting;
import com.fongmi.android.tv.setting.Setting;
import com.fongmi.android.tv.setting.SiteBlockSetting;
import com.fongmi.android.tv.setting.SiteHealthStore;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.Task;
import com.google.common.util.concurrent.FluentFuture;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.common.util.concurrent.ListeningExecutorService;
import com.google.common.util.concurrent.MoreExecutors;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class SiteViewModel extends ViewModel {

    private final MutableLiveData<Result> result;
    private final MutableLiveData<Result> player;
    private final MutableLiveData<Result> search;
    private final MutableLiveData<SearchProgress> searchProgress;
    private final MutableLiveData<Result> action;

    private final Map<TaskType, ListenableFuture<?>> futures;
    private final Map<TaskType, AtomicInteger> taskIds;
    private final List<Future<?>> searchFuture;
    private final ListeningExecutorService playerExecutor;
    private final ListeningExecutorService isolatedPlayerExecutor;
    private final VodPlaybackController playback = new VodPlaybackController();
    private Thunder.Request pendingSource;
    private Result torrentSource;
    private final AtomicInteger searchEpoch;
    private final Object searchLock;
    private record SearchPageKey(String siteKey, String keyword, boolean quick) { }
    private final Map<SearchPageKey, String> searchPageKeywords = new HashMap<>();
    private final Object isolatedPlayerLock;
    private final AtomicInteger isolatedPlayerId;
    private ListeningExecutorService searchExecutor;
    private ListenableFuture<Result> isolatedPlayerFuture;
    private final Executor callbackExecutor;
    private final HomeLoader homeLoader;
    private final Consumer<String> errorNotifier;
    private boolean loadingHome;
    private final Object playerLifecycleLock;
    private final AtomicLong activePlayerSourceOwner;
    private final AtomicLong boundPlayerSourceOwner;
    private volatile int activePlayerResultId;
    private KaraokeResult karaokeResult;
    private int karaokeResultAction;
    /**
     * onCleared() 会用 shutdownNow() 终止两个串行执行器。此后任何 submit 都会抛
     * RejectedExecutionException，并顺着宿主（播放页、阅读器）的调用栈冒出去打崩 App。
     * 清理后的提交一律降级为「本次请求作废」：调用方拿到取消结果或直接不发请求，
     * 宿主不再需要为 ViewModel 的生命周期兜异常。
     */
    private volatile boolean cleared;

    interface HomeLoader {
        Result load(Site site) throws Exception;
    }

    public SiteViewModel() {
        this(App::post, SiteApi::homeContent, Notify::show);
    }

    SiteViewModel(Executor callbackExecutor, HomeLoader homeLoader, Consumer<String> errorNotifier) {
        result = new MutableLiveData<>();
        player = new MutableLiveData<>();
        search = new MutableLiveData<>();
        searchProgress = new MutableLiveData<>();
        action = new MutableLiveData<>();
        searchEpoch = new AtomicInteger(0);
        playerLifecycleLock = new Object();
        activePlayerSourceOwner = new AtomicLong(0L);
        boundPlayerSourceOwner = new AtomicLong(0L);
        searchFuture = new CopyOnWriteArrayList<>();
        searchLock = new Object();
        this.callbackExecutor = Objects.requireNonNull(callbackExecutor);
        this.homeLoader = Objects.requireNonNull(homeLoader);
        this.errorNotifier = Objects.requireNonNull(errorNotifier);
        // Player spiders can share a loopback proxy and may ignore interruption.
        // Keep resolutions serial so a canceled source fully exits before the next starts.
        playerExecutor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
        // The queue resolver must not share the foreground PLAYER slot: a late next-item
        // result must never replace or cancel the item the user explicitly selected.
        isolatedPlayerExecutor = MoreExecutors.listeningDecorator(Executors.newSingleThreadExecutor());
        isolatedPlayerLock = new Object();
        isolatedPlayerId = new AtomicInteger(0);
        futures = new EnumMap<>(TaskType.class);
        taskIds = new EnumMap<>(TaskType.class);
        for (TaskType type : TaskType.values()) taskIds.put(type, new AtomicInteger(0));
    }

    public LiveData<Result> getResult() {
        return result;
    }

    public LiveData<Result> getPlayer() {
        return player;
    }

    public LiveData<Result> getSearch() {
        return search;
    }

    public LiveData<SearchProgress> getSearchProgress() {
        return searchProgress;
    }

    public LiveData<Result> getAction() {
        return action;
    }

    public KaraokeResult getKaraokeResult() {
        return karaokeResult;
    }

    public int getKaraokeResultAction() {
        return karaokeResultAction;
    }

    public void setKaraokeResult(KaraokeResult result, int action) {
        karaokeResult = result;
        karaokeResultAction = action;
    }

    public void clearKaraokeResult() {
        karaokeResult = null;
        karaokeResultAction = 0;
    }

    public SiteViewModel init() {
        search.setValue(null);
        searchProgress.setValue(null);
        cancelDetailContent();
        result.setValue(null);
        cancelPlayerContent();
        action.setValue(null);
        return this;
    }

    public void homeContent() {
        loadingHome = true;
        loadHomeContent(VodConfig.get().getHome(), false);
    }

    public void refreshHomeContent(Site site) {
        if (site != null && !site.isEmpty()) loadHomeContent(site, true);
    }

    private void loadHomeContent(Site site, boolean notifyCategories) {
        if (cleared) return;
        AtomicInteger taskId = Objects.requireNonNull(taskIds.get(TaskType.RESULT));
        int currentId = taskId.incrementAndGet();
        ListenableFuture<?> old = futures.get(TaskType.RESULT);
        if (old != null) old.cancel(true);
        String siteKey = site == null ? "" : site.getKey();
        FluentFuture<Result> future = FluentFuture.from(Task.executor().submit(() -> homeLoader.load(site)))
                .withTimeout(Constant.TIMEOUT_VOD, TimeUnit.MILLISECONDS, Task.scheduler());
        futures.put(TaskType.RESULT, future);
        future.addCallback(Task.callback(
                value -> {
                    if (taskId.get() == currentId) onHomeContent(siteKey, value, notifyCategories);
                },
                error -> {
                    if (error instanceof CancellationException) return;
                    if (taskId.get() == currentId) handleHomeError(error);
                }
        ), callbackExecutor);
    }

    private void onHomeContent(String siteKey, Result value, boolean notifyCategories) {
        Result safe = value == null ? Result.empty() : value;
        boolean success = safe.getCode() == 0;
        if (!loadingHome && !success) return;
        loadingHome = false;
        result.setValue(safe);
        if (notifyCategories && success) RefreshEvent.homeContentLoaded(siteKey, safe);
    }

    private void handleHomeError(Throwable error) {
        boolean publish = loadingHome;
        loadingHome = false;
        String message = error instanceof ExtractException ? error.getMessage() : null;
        if (publish) result.setValue(message != null ? Result.error(message) : Result.empty());
        if (message != null) errorNotifier.accept(message);
        error.printStackTrace();
    }

    public void categoryContent(String key, String tid, String page, boolean filter, HashMap<String, String> extend) {
        execute(TaskType.RESULT, result, () -> SiteApi.categoryContent(key, tid, page, filter, extend));
    }

    public void action(String key, String act) {
        execute(TaskType.ACTION, action, () -> SiteApi.action(key, act));
    }

    // A failed detail is not a player failure. Keep the current intent intact until a
    // candidate has passed its own detail check. Only a live foreground request may deliver.
    private DetailLookup detailLookup;

    public void cancelDetailRecovery() {
        DetailLookup lookup = detailLookup;
        detailLookup = null;
        if (lookup != null) lookup.cancel();
    }

    public void recoverDetail(String key, String id, String name, String year,
                              BiConsumer<Vod, Result> callback) {
        cancelDetailRecovery();
        List<Site> sites = new ArrayList<>();
        for (Site site : VodConfig.get().getSites()) {
            if (site.isChangeable() && site.isSearchable() && site.isQuickSearch()
                    && !SiteApi.PUSH.equals(site.getKey())) sites.add(site);
        }
        SiteHealthStore.sortSites(sites);
        detailLookup = new DetailLookup(new VodDetailRecovery(name, year, key, id), callback);
        detailLookup.start(sites, name);
    }

    private final class DetailLookup {
        final VodDetailRecovery candidates;
        final BiConsumer<Vod, Result> callback;
        final List<Future<?>> jobs = new ArrayList<>();
        final Runnable timeout = () -> finish(null, null);
        int searching;
        boolean probing;

        DetailLookup(VodDetailRecovery candidates, BiConsumer<Vod, Result> callback) {
            this.candidates = candidates;
            this.callback = callback;
        }

        void start(List<Site> sites, String title) {
            int count = Math.min(8, sites.size());
            searching = count;
            App.post(timeout, 10000);
            if (searching == 0) {
                finish(null, null);
                return;
            }
            for (int i = 0; i < count; i++) {
                SearchTask search = SearchTask.create(sites.get(i), title, true);
                run(Task.largeExecutor(), search, 5, result -> {
                    searching--;
                    if (result != null) for (Vod vod : result.getList()) candidates.offer(vod);
                    advance();
                });
            }
        }

        void advance() {
            if (probing) return;
            Vod next = candidates.next();
            if (next == null) {
                if (searching == 0 || candidates.exhausted()) finish(null, null);
                return;
            }
            probing = true;
            run(Task.executor(), () -> SiteApi.detailContent(next.getSiteKey(), next.getId()), 3, detail -> {
                probing = false;
                Vod item = detail == null || detail.getList().isEmpty() ? null : detail.getVod();
                if (candidates.accepts(next, item)) finish(next, detail);
                else advance();
            });
        }

        void run(ListeningExecutorService executor, Callable<Result> task, int seconds, Consumer<Result> receive) {
            FluentFuture<Result> future = FluentFuture.from(executor.submit(task))
                    .withTimeout(seconds, TimeUnit.SECONDS, Task.scheduler());
            jobs.add(future);
            Consumer<Result> deliver = value -> postToMain(() -> {
                if (detailLookup == this) receive.accept(value);
            });
            future.addCallback(Task.callback(deliver::accept, failure -> deliver.accept(null)),
                    MoreExecutors.directExecutor());
        }

        void finish(Vod candidate, Result detail) {
            if (detailLookup != this) return;
            cancelDetailRecovery();
            callback.accept(candidate, detail);
        }

        void cancel() {
            App.removeCallbacks(timeout);
            for (Future<?> job : jobs) job.cancel(true);
        }
    }

    public void detailContent(String key, String id) {
        detailContent(key, id, false);
    }

    public void detailContent(String key, String id, boolean refresh) {
        execute(TaskType.RESULT, result, () -> {
            try {
                return SiteApi.detailContent(key, id, refresh);
            } catch (Exception e) {
                if (VodDetailRecovery.isDns(e)) return Result.empty().markDetailDnsFailure();
                throw e;
            }
        });
    }

    public void cancelDetailContent() {
        cancelDetailRecovery();
        Objects.requireNonNull(taskIds.get(TaskType.RESULT)).incrementAndGet();
        ListenableFuture<?> future = futures.remove(TaskType.RESULT);
        if (future != null) future.cancel(true);
    }

    public int getCurrentTaskIdForResult() {
        return Objects.requireNonNull(taskIds.get(TaskType.RESULT)).get();
    }

    public int getCurrentPlayerTaskId() {
        return Objects.requireNonNull(taskIds.get(TaskType.PLAYER)).get();
    }

    public Result getActivePlayerValue() {
        int currentId = getCurrentPlayerTaskId();
        return activePlayerResultId != 0 && activePlayerResultId == currentId ? player.getValue() : null;
    }

    public void stopPlayer() {
        long pendingOwner;
        long boundOwner;
        synchronized (playerLifecycleLock) {
            pendingOwner = activePlayerSourceOwner.getAndSet(0L);
            boundOwner = boundPlayerSourceOwner.getAndSet(0L);
            resetPlayerTaskLocked();
            torrentSource = null;
        }
        if (boundOwner > 0 || pendingOwner > 0) {
            Task.execute(() -> {
                if (boundOwner > 0) stopSource(boundOwner);
                if (pendingOwner > 0 && pendingOwner != boundOwner) stopSource(pendingOwner);
            });
        }
    }

    public void playerContent(String key, String flag, String id) {
        playerContent(key, flag, id, null);
    }

    public void playerContent(String key, String flag, String id, SiteApi.PreparedVodPlayer prepared) {
        playerContent(key, flag, id, PlayerSetting.getActivePlayer(), prepared);
    }

    public void playerContent(String key, String flag, String id, int playerType, SiteApi.PreparedVodPlayer prepared) {
        if (cleared || playerExecutor.isShutdown()) return;
        AtomicInteger epoch = Objects.requireNonNull(taskIds.get(TaskType.PLAYER));
        int generation = epoch.incrementAndGet();
        Runnable submit = () -> {
            if (cleared || playerExecutor.isShutdown() || epoch.get() != generation) return;
            playerContentOnMainThread(key, flag, id, playerType, prepared);
        };
        if (ArchTaskExecutor.getInstance().isMainThread()) submit.run();
        else callbackExecutor.execute(submit);
    }

    private void playerContentOnMainThread(String key, String flag, String id, int playerType,
                                           SiteApi.PreparedVodPlayer prepared) {
        if (cleared || playerExecutor.isShutdown()) return;
        VodPlayRequest request = VodPlayRequest.create(key, flag, id);
        synchronized (playerLifecycleLock) {
            if (cleared || playerExecutor.isShutdown()) return;
            int currentId = resetPlayerTaskLocked();
            playback.requestPlayer(request);
            Result previous = player.getValue();
            if (previous != null) torrentSource = previous.getTorrentFile() == null ? null : previous;
            Result cached = torrentSource;
            Callable<Result> task = ownedPlayerTask(currentId, () -> {
                Thunder.Request source;
                synchronized (playerLifecycleLock) {
                    if (getCurrentPlayerTaskId() != currentId) throw new CancellationException();
                    source = pendingSource = Source.get().begin();
                }
                Result next = cached == null || prepared != null ? null : cached.continueTorrent(key, flag, id);
                if (next == null) return SiteApi.resolvePlayer(Source.get(), source, key, flag, id, playerType, prepared);
                Source.get().prepareVodPlayback(source);
                next.setUrl(Source.get().resolve(source, next, id, playerType, true));
                return next;
            });
            FluentFuture<Result> future;
            try {
                future = FluentFuture.from(playerExecutor.submit(task))
                        .withTimeout(Constant.TIMEOUT_VOD, TimeUnit.MILLISECONDS, Task.scheduler());
            } catch (RejectedExecutionException clearedExecutor) {
                playback.invalidate();
                return;
            }
            futures.put(TaskType.PLAYER, future);
            future.addCallback(Task.callback(
                    result -> publishPlayer(currentId, new PlaybackResult<>(request, result), null),
                    error -> {
                        Result failure = error instanceof ExtractException ? Result.error(error.getMessage()) : Result.empty();
                        publishPlayer(currentId, new PlaybackResult<>(request, failure), error);
                    }
            ), MoreExecutors.directExecutor());
        }
        player.setValue(null);
    }

    public void adoptVodPlaylistResult(Result result, com.fongmi.android.tv.playback.vod.VodEpisodeQueue.SourceHandoff handoff) {
        if (handoff == null) return;
        synchronized (playerLifecycleLock) {
            if (cleared || playerExecutor.isShutdown()) return;
            int currentId = resetPlayerTaskLocked();
            torrentSource = null;
            try {
                futures.put(TaskType.PLAYER, playerExecutor.submit(ownedPlayerTask(currentId, () -> {
                    SiteApi.commitExoPlaylistSource(handoff);
                    return null;
                })));
            } catch (RejectedExecutionException clearedExecutor) {
                return;
            }
            activePlayerResultId = currentId;
        }
        player.setValue(result);
    }

    public void adoptOffsetPreloadResult(Result result) {
        if (result == null) return;
        synchronized (playerLifecycleLock) {
            if (cleared) return;
            torrentSource = null;
            activePlayerResultId = resetPlayerTaskLocked();
        }
        player.setValue(result);
    }

    public void cancelPlayerContent() {
        synchronized (playerLifecycleLock) {
            resetPlayerTaskLocked();
            torrentSource = null;
        }
        player.setValue(null);
    }

    // Cancel only pending work here: Thunder keeps the playing stream until its replacement is published.
    private int resetPlayerTaskLocked() {
        int currentId = Objects.requireNonNull(taskIds.get(TaskType.PLAYER)).incrementAndGet();
        activePlayerResultId = 0;
        playback.invalidate();
        if (pendingSource != null) Source.get().cancel(pendingSource);
        pendingSource = null;
        ListenableFuture<?> future = futures.remove(TaskType.PLAYER);
        if (future != null) future.cancel(true);
        return currentId;
    }

    private void publishPlayer(int currentId, PlaybackResult<VodPlayRequest> result, Throwable error) {
        Thunder.Request source;
        synchronized (playerLifecycleLock) {
            if (getCurrentPlayerTaskId() != currentId) return;
            source = pendingSource;
            if (error instanceof CancellationException) {
                if (source != null) Source.get().cancel(source);
                pendingSource = null;
                return;
            }
            if (error != null && source != null) Source.get().fail(source);
        }
        postToMain(() -> {
            if (getCurrentPlayerTaskId() != currentId) return;
            playback.applyPlayback(result, value -> {
                try {
                    if (error == null) {
                        Source.get().publish(source, value);
                        torrentSource = value.getTorrentFile() == null ? null : value;
                    } else {
                        if (source != null && !Source.get().isCurrent(source)) return;
                        error.printStackTrace();
                    }
                } catch (CancellationException obsolete) {
                    return;
                } finally {
                    if (error != null && source != null) Source.get().cancel(source);
                    if (pendingSource == source) pendingSource = null;
                }
                activePlayerResultId = currentId;
                player.setValue(value);
            });
        });
    }

    protected void postToMain(Runnable action) {
        callbackExecutor.execute(action);
    }

    protected long nextSourceOwner() {
        return Source.get().nextOwner();
    }

    protected void bindSourceOwner(long owner) {
        Source.get().bindOwner(owner);
    }

    protected void clearSourceOwnerBinding() {
        Source.get().clearOwnerBinding();
    }

    protected boolean stopSource(long owner) {
        return Source.get().stopIfOwner(owner);
    }

    protected void recordSearch(Site site, boolean success, int count, long cost, String error) {
        SiteHealthStore.recordSearch(site, success, count, cost, error);
    }

    /** 按指定内核取播放地址：取址要按内核区分线路，所以内核必须显式传入而不是读全局默认。 */
    public void playerContent(String key, String flag, String id, int playerType) {
        playerContent(key, flag, id, playerType, null);
    }

    /**
     * Resolves one future episode without touching the foreground PLAYER LiveData/future.
     *
     * <p>There is deliberately only one isolated request at a time.  Spider implementations
     * may share a loopback proxy and may not stop immediately on interruption, so a dedicated
     * serial executor gives cancellation a safe boundary without allowing it to interfere with
     * the user's current selection.</p>
     */
    public ListenableFuture<Result> playerContentIsolated(
            String key,
            String flag,
            String id,
            int playerType,
            Consumer<Result> onSuccess,
            Consumer<Throwable> onError) {
        if (cleared) return cancelledFuture();
        int requestId = isolatedPlayerId.incrementAndGet();
        cancelIsolatedFuture();
        FluentFuture<Result> future;
        try {
            future = FluentFuture.from(isolatedPlayerExecutor.submit(
                    () -> SiteApi.playerContentIsolated(key, flag, id, playerType)))
                    .withTimeout(Constant.TIMEOUT_VOD, TimeUnit.MILLISECONDS, Task.scheduler());
        } catch (RejectedExecutionException e) {
            // 与 onCleared() 的竞态窗口：执行器已终止，本次请求作废即可。
            return cancelledFuture();
        }
        synchronized (isolatedPlayerLock) {
            isolatedPlayerFuture = future;
        }
        future.addCallback(Task.callback(
                value -> App.post(() -> {
                    if (!isCurrentIsolatedRequest(requestId, future)) return;
                    if (onSuccess != null) onSuccess.accept(value);
                    clearIsolatedFuture(requestId, future);
                }),
                error -> {
                    if (error instanceof CancellationException) return;
                    App.post(() -> {
                        if (!isCurrentIsolatedRequest(requestId, future)) return;
                        if (onError != null) onError.accept(error);
                        clearIsolatedFuture(requestId, future);
                    });
                }
        ), MoreExecutors.directExecutor());
        return future;
    }

    /** 已取消的占位 future：让「ViewModel 已清理」与「请求已作废」在调用方看来是同一件事。 */
    private ListenableFuture<Result> cancelledFuture() {
        return Futures.immediateCancelledFuture();
    }

    /** Cancels only the outstanding next-item resolver, leaving the foreground PLAYER request intact. */
    public void cancelPlayerContentIsolated() {
        isolatedPlayerId.incrementAndGet();
        cancelIsolatedFuture();
    }

    private void cancelIsolatedFuture() {
        ListenableFuture<Result> future;
        synchronized (isolatedPlayerLock) {
            future = isolatedPlayerFuture;
            isolatedPlayerFuture = null;
        }
        if (future != null) future.cancel(true);
    }

    private boolean isCurrentIsolatedRequest(int requestId, ListenableFuture<Result> future) {
        synchronized (isolatedPlayerLock) {
            return isolatedPlayerId.get() == requestId && isolatedPlayerFuture == future;
        }
    }

    private void clearIsolatedFuture(int requestId, ListenableFuture<Result> future) {
        synchronized (isolatedPlayerLock) {
            if (isolatedPlayerId.get() == requestId && isolatedPlayerFuture == future) isolatedPlayerFuture = null;
        }
    }

    public void searchContent(Site site, String keyword, boolean quick, String page) {
        SearchPageKey key = new SearchPageKey(site.getKey(), keyword, quick);
        SearchTask task;
        int epoch;
        synchronized (searchLock) {
            epoch = searchEpoch.get();
            if ("1".equals(page)) searchPageKeywords.remove(key);
            task = SearchTask.create(site, searchPageKeywords.getOrDefault(key, keyword), quick, page);
        }
        execute(TaskType.RESULT, result, task,
                value -> {
                    rememberSearchKeyword(epoch, task);
                    if (task.hasStarted()) recordSearch(site, true, value.getList().size(), task.elapsedMillis(), "");
                },
                error -> {
                    if (task.hasStarted()) recordSearch(site, false, 0, task.elapsedMillis(), error.getMessage());
                });
    }

    private void rememberSearchKeyword(int epoch, SearchTask task) {
        if (task.fallbackKeyword() == null) return;
        synchronized (searchLock) {
            if (searchEpoch.get() != epoch) return;
            SearchPageKey key = new SearchPageKey(task.site().getKey(), task.keyword(), task.quick());
            searchPageKeywords.put(key, task.fallbackKeyword());
        }
    }

    public void searchContent(List<Site> sites, String keyword, boolean quick) {
        synchronized (searchLock) {
            // 清理后不再新建搜索执行器：否则会为已死的 ViewModel 起一批无人接收的搜索。
            if (cleared) return;
            int epoch = stopSearchLocked();
            // 进入播放也会 stopSearch，返回列表仍需沿用各站首屏命中的词。
            searchPageKeywords.clear();
            List<Site> tasks = new ArrayList<>();
            for (Site site : sites) {
                if (quick && !site.isQuickSearch()) continue;
                tasks.add(site);
            }
            int total = tasks.size();
            AtomicInteger completed = new AtomicInteger();
            postSearchProgressStart(epoch, total);
            long outerTimeoutMs = Math.max(TimeUnit.SECONDS.toMillis(45), Constant.TIMEOUT_SEARCH_SITE * 3);
            // A site spider may ignore interruption after its timeout. Isolate every
            // generation so an uncooperative old worker cannot starve the next search;
            // shutdownNow() remains best-effort because the JVM cannot forcibly stop it.
            ListeningExecutorService executor = searchExecutor = Task.newSearchExecutor(Setting.getSearchThread());
            for (Site site : tasks) {
                SearchTask task = SearchTask.create(site, keyword, quick, "1", () -> searchEpoch.get() != epoch || Thread.currentThread().isInterrupted());
                FluentFuture<Result> future = FluentFuture.from(executor.submit(task)).withTimeout(outerTimeoutMs, TimeUnit.MILLISECONDS, Task.scheduler());
                searchFuture.add(future);
                future.addCallback(Task.callback(
                        result -> {
                            if (searchEpoch.get() != epoch) return;
                            rememberSearchKeyword(epoch, task);
                            if (task.hasStarted()) {
                                recordSearch(site, true, result.getList().size(), task.elapsedMillis(), "");
                            }
                            postSearchResult(epoch, result);
                            postSearchProgress(epoch, completed, total);
                        },
                        error -> {
                            if (searchEpoch.get() != epoch) return;
                            if (error instanceof CancellationException) return;
                            if (task.hasStarted()) {
                                recordSearch(site, false, 0, task.elapsedMillis(), error.getMessage());
                            }
                            postSearchProgress(epoch, completed, total);
                            error.printStackTrace();
                        }
                ), MoreExecutors.directExecutor());
            }
        }
    }

    private void postSearchResult(int epoch, Result result) {
        postToMain(() -> {
            if (searchEpoch.get() == epoch) search.setValue(result);
        });
    }

    void postSearchProgressStart(int epoch, int total) {
        postToMain(() -> {
            if (searchEpoch.get() == epoch) searchProgress.setValue(SearchProgress.start(total));
        });
    }

    void postSearchProgress(int epoch, AtomicInteger completed, int total) {
        if (searchEpoch.get() != epoch) return;
        completed.incrementAndGet();
        postToMain(() -> {
            if (searchEpoch.get() == epoch) searchProgress.setValue(SearchProgress.of(completed.get(), total));
        });
    }

    int currentSearchEpochForTest() {
        return searchEpoch.get();
    }

    private void execute(TaskType type, MutableLiveData<Result> liveData, Callable<Result> callable) {
        execute(type, liveData, callable, null, null);
    }

    protected void execute(TaskType type, MutableLiveData<Result> liveData, Callable<Result> callable, Consumer<Result> onSuccess, Consumer<Throwable> onError) {
        if (cleared) return;
        AtomicInteger taskId = Objects.requireNonNull(taskIds.get(type));
        if (type == TaskType.PLAYER) {
            synchronized (playerLifecycleLock) {
                int currentId = resetPlayerTaskLocked();
                submitTask(type, taskId, currentId, liveData, ownedPlayerTask(currentId, callable), onSuccess, onError);
            }
            return;
        }
        int currentId = taskId.incrementAndGet();
        ListenableFuture<?> old = futures.get(type);
        if (old != null) old.cancel(true);
        submitTask(type, taskId, currentId, liveData, callable, onSuccess, onError);
    }

    private Callable<Result> ownedPlayerTask(int currentId, Callable<Result> callable) {
        long sourceOwner = nextSourceOwner();
        activePlayerSourceOwner.set(sourceOwner);
        return () -> {
            synchronized (playerLifecycleLock) {
                if (getCurrentPlayerTaskId() != currentId || activePlayerSourceOwner.get() != sourceOwner) {
                    throw new CancellationException("Playback task superseded");
                }
                bindSourceOwner(sourceOwner);
                boundPlayerSourceOwner.set(sourceOwner);
            }
            try {
                return callable.call();
            } finally {
                clearSourceOwnerBinding();
            }
        };
    }

    private void submitTask(TaskType type, AtomicInteger taskId, int currentId, MutableLiveData<Result> liveData, Callable<Result> callable, Consumer<Result> onSuccess, Consumer<Throwable> onError) {
        ListeningExecutorService executor = type == TaskType.PLAYER ? playerExecutor : Task.executor();
        FluentFuture<Result> future;
        try {
            future = FluentFuture.from(executor.submit(callable)).withTimeout(Constant.TIMEOUT_VOD, TimeUnit.MILLISECONDS, Task.scheduler());
        } catch (RejectedExecutionException e) {
            // 与 onCleared() 的竞态窗口：执行器已终止，本次请求作废即可。
            return;
        }
        futures.put(type, future);
        future.addCallback(Task.callback(
                result -> {
                    if (taskId.get() != currentId) return;
                    if (onSuccess != null) onSuccess.accept(result);
                    deliverResult(type, taskId, currentId, liveData, result);
                },
                error -> {
                    if (taskId.get() != currentId) return;
                    if (error instanceof CancellationException) return;
                    if (onError != null) onError.accept(error);
                    Result errorResult = error instanceof ExtractException ? Result.error(error.getMessage()) : Result.empty();
                    deliverResult(type, taskId, currentId, liveData, errorResult);
                    error.printStackTrace();
                }
        ), MoreExecutors.directExecutor());
    }

    private void deliverResult(TaskType type, AtomicInteger taskId, int currentId, MutableLiveData<Result> liveData, Result value) {
        postToMain(() -> {
            if (taskId.get() != currentId) return;
            if (type == TaskType.PLAYER) activePlayerResultId = currentId;
            liveData.setValue(value);
        });
    }

    void submitPlayerTaskForTest(Callable<Result> callable) {
        execute(TaskType.PLAYER, player, callable, null, null);
    }

    void awaitPlayerExecutorIdleForTest() throws Exception {
        playerExecutor.submit(() -> null).get(3, TimeUnit.SECONDS);
    }

    public int stopSearch() {
        synchronized (searchLock) {
            return stopSearchLocked();
        }
    }

    private int stopSearchLocked() {
        int epoch = searchEpoch.incrementAndGet();
        searchFuture.forEach(future -> future.cancel(true));
        searchFuture.clear();
        if (searchExecutor != null) {
            searchExecutor.shutdownNow();
            searchExecutor = null;
        }
        return epoch;
    }

    @Override
    protected void onCleared() {
        cancelDetailRecovery();
        super.onCleared();
        // 必须先置位再关池：反过来会留下「池已终止但 cleared=false」的窗口。
        cleared = true;
        stopSearch();
        stopPlayer();
        cancelPlayerContentIsolated();
        for (TaskType type : TaskType.values()) {
            if (type == TaskType.PLAYER) continue;
            Objects.requireNonNull(taskIds.get(type)).incrementAndGet();
            ListenableFuture<?> future = futures.remove(type);
            if (future != null) future.cancel(true);
        }
        playerExecutor.shutdownNow();
        isolatedPlayerExecutor.shutdownNow();
    }

    protected enum TaskType {RESULT, PLAYER, ACTION}
}
