package com.fongmi.android.tv.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.bean.Result;
import com.fongmi.android.tv.bean.Site;
import com.github.catvod.crawler.Spider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, application = SearchTaskTest.TestApp.class)
public class SearchTaskTest {
    private static final String EMPTY = "{\"list\":[]}";
    private static final String HIT = "{\"list\":[{\"vod_id\":\"1\",\"vod_name\":\"哪吒之魔童闹海\"}]}";

    public static class TestApp extends App {
        @Override public void onCreate() { }
    }

    private static class RecordingSite extends Site {
        final List<String> requests = new ArrayList<>();
        final Spider spider;

        RecordingSite(String key, Function<String, String> reply) {
            setKey(key);
            setType(3);
            setQuickSearch(1);
            spider = new Spider() {
                @Override public String searchContent(String word, boolean quick) {
                    return searchContent(word, quick, "1");
                }

                @Override public String searchContent(String word, boolean quick, String page) {
                    requests.add(word + ":" + quick + ":" + page);
                    return reply.apply(word);
                }
            };
        }

        @Override public Spider spider() { return spider; }
    }

    @Test
    public void preservesNezhaInFirstRequestAndStopsOnHit() throws Exception {
        RecordingSite site = new RecordingSite("original", word -> "哪吒之魔童闹海".equals(word) ? HIT : EMPTY);
        Result result = SearchTask.create(site, "哪吒之魔童闹海", false).call();
        assertEquals(List.of("哪吒之魔童闹海:false:1"), site.requests);
        assertEquals(1, result.getList().size());
    }

    @Test
    public void retriesOnlyChangedEmptyQueryAndPreservesQuickMode() throws Exception {
        RecordingSite site = new RecordingSite("simplified", word -> "电影".equals(word) ? HIT : EMPTY);
        Result result = SearchTask.create(site, "電影", true).call();
        assertEquals(List.of("電影:true:1", "电影:true:1"), site.requests);
        assertEquals(1, result.getList().size());
    }

    @Test
    public void emptyUnchangedQueryAndLaterPagesDoNotExpand() throws Exception {
        RecordingSite site = new RecordingSite("empty", word -> EMPTY);
        SearchTask.create(site, "哈利波特与魔法石", false).call();
        SearchTask.create(site, "電影", false, "2").call();
        assertEquals(List.of("哈利波特与魔法石:false:1", "電影:false:2"), site.requests);
    }

    @Test
    public void cancelledSearchCannotStartFallback() throws Exception {
        AtomicBoolean cancelled = new AtomicBoolean();
        RecordingSite site = new RecordingSite("cancel", word -> {
            cancelled.set(true);
            return EMPTY;
        });
        SearchTask.create(site, "電影", false, "1", cancelled::get).call();
        assertEquals(List.of("電影:false:1"), site.requests);
    }

    @Test
    public void errorsAreNotEmptyResults() {
        RecordingSite site = new RecordingSite("failure", word -> { throw new IllegalStateException("failed"); });
        assertThrows(IllegalStateException.class, () -> SearchTask.create(site, "電影", false).call());
        assertEquals(List.of("電影:false:1"), site.requests);
    }

    @Test
    public void paginationFollowsEachSitesHitUntilNextSearch() throws Exception {
        BlockingQueue<Runnable> callbacks = new LinkedBlockingQueue<>();
        SiteViewModel vm = new SiteViewModel(callbacks::add, site -> Result.empty(), message -> { }) {
            @Override protected void recordSearch(Site site, boolean success, int count, long cost, String error) { }
        };
        RecordingSite original = new RecordingSite("original", word -> HIT);
        RecordingSite simplified = new RecordingSite("simplified", word -> "电影".equals(word) ? HIT : EMPTY);
        try {
            vm.searchContent(List.of(original, simplified), "電影", false);
            drain(callbacks, 5); // start + result and progress for each site
            assertTrue(vm.getSearchProgress().getValue().finished());
            vm.stopSearch(); // Entering playback stops workers but keeps the results page.
            vm.searchContent(original, "電影", false, "2");
            drain(callbacks, 1);
            vm.searchContent(simplified, "電影", false, "2");
            drain(callbacks, 1);
            assertEquals(List.of("電影:false:1", "電影:false:2"), original.requests);
            assertEquals(List.of("電影:false:1", "电影:false:1", "电影:false:2"), simplified.requests);

            RecordingSite fresh = new RecordingSite("simplified", word -> HIT);
            vm.searchContent(List.of(fresh), "電影", false);
            drain(callbacks, 3);
            vm.searchContent(fresh, "電影", false, "2");
            drain(callbacks, 1);
            assertEquals(List.of("電影:false:1", "電影:false:2"), fresh.requests);
        } finally {
            vm.onCleared();
        }
    }

    private static void drain(BlockingQueue<Runnable> callbacks, int count) throws InterruptedException {
        for (int i = 0; i < count; i++) {
            Runnable action = callbacks.poll(3, TimeUnit.SECONDS);
            assertNotNull(action);
            action.run();
        }
    }
}
