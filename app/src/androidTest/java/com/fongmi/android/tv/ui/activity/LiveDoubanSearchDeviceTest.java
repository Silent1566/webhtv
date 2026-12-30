package com.fongmi.android.tv.ui.activity;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.TextView;

import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.DialogMetadataMatchBinding;
import com.fongmi.android.tv.metadata.DetailMetadata.*;
import com.fongmi.android.tv.metadata.MetadataAccess;
import com.fongmi.android.tv.metadata.MetadataRepository;
import com.fongmi.android.tv.metadata.provider.DoubanMetadataProvider;
import com.fongmi.android.tv.service.PersonalRecommendationService;
import com.fongmi.android.tv.ui.dialog.MetadataMatchDialog;
import com.fongmi.android.tv.ui.helper.MetadataMatchState;
import com.fongmi.android.tv.utils.Util;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

/** Opt in with -e liveDoubanSearch true. Real requests and picker; never persist a selection. */
@RunWith(AndroidJUnit4.class)
public class LiveDoubanSearchDeviceTest {
    private static final String FILM = "克里夫·布斯的惊险再冒险 The Further Mis-Adventures of Cliff Booth";
    private final Instrumentation ins = InstrumentationRegistry.getInstrumentation();

    private static class ObservedService extends PersonalRecommendationService {
        volatile String route = "not started";

        @Override public String loadDoubanMetadataSuggestions(String title) {
            String result = super.loadDoubanMetadataSuggestions(title);
            route = result.isEmpty() ? "unavailable" : "[]".equals(result) ? "empty" : "suggest";
            return result;
        }

        @Override public com.google.gson.JsonArray loadDoubanMetadataSearchPage(String title) {
            route += " -> search_page";
            return super.loadDoubanMetadataSearchPage(title);
        }
    }

    @Test public void bilingualMovie() throws Exception {
        check(new Query(FILM, 2026, MediaType.MOVIE, "zh-CN"),
                List.of(new Expected("37296243", FILM, 2026)));
    }

    @Test public void annualSeries() throws Exception {
        check(new Query("牧神记", 2024, MediaType.TV, "zh-CN"), List.of(
                new Expected("36576581", "牧神记 年番1", 2024),
                new Expected("37449251", "牧神记 年番2", 2025),
                new Expected("37463721", "牧神记 年番3", 2026)));
    }

    private record Expected(String id, String title, int year) {}

    private void check(Query query, List<Expected> expected) throws Exception {
        assumeTrue("explicit network opt-in required",
                "true".equals(InstrumentationRegistry.getArguments().getString("liveDoubanSearch")));
        assumeTrue("TV dialog", Util.isLeanback());
        Resource resource = MetadataAccess.currentResource("douban-search-test", "temporary");
        assertTrue("Select a VOD configuration first", resource.valid());
        ObservedService service = new ObservedService();
        var constructor = DoubanMetadataProvider.class.getDeclaredConstructor(PersonalRecommendationService.class);
        constructor.setAccessible(true);
        MetadataRepository repository = new MetadataRepository(List.of(constructor.newInstance(service)),
                new MetadataRepository.Bindings() {
                    @Override public Identity get(Resource resource) { return null; }
                    @Override public void put(Resource resource, Identity id) { fail("unexpected pin"); }
                    @Override public void clear(Resource resource) { fail("unexpected reset"); }
                }, source -> source == Source.DOUBAN, Clock.systemUTC());
        Intent intent = new Intent().setClassName(ins.getTargetContext(),
                "com.fongmi.android.tv.theme.TmdbScrimHostActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        FragmentActivity host = (FragmentActivity) ins.startActivitySync(intent);
        try {
            MetadataMatchDialog picker = ui(() -> MetadataMatchDialog.show(host, repository, resource, query,
                    () -> fail("unexpected selection"), null));
            try {
                var binding = field(picker, "binding", DialogMetadataMatchBinding.class);
                var state = field(picker, "state", MetadataMatchState.class);
                ui(() -> {
                    assertTrue(binding.sourceDouban.performClick());
                    assertEquals(query.title(), binding.query.getText().toString());
                    assertTrue(binding.querySearch.isEnabled());
                    assertTrue(binding.querySearch.performClick());
                    return null;
                });
                long end = SystemClock.elapsedRealtime() + 45000;
                MetadataMatchState.Snapshot result;
                do {
                    SystemClock.sleep(125);
                    result = ui(() -> state.get(Source.DOUBAN));
                    if (result != null && result.status() != MetadataMatchState.Status.SEARCHING) break;
                } while (SystemClock.elapsedRealtime() < end);
                assertNotNull(service.route, result);
                assertEquals(service.route, MetadataMatchState.Status.RESULTS, result.status());
                List<Candidate> rows = result.results();
                StringBuilder report = new StringBuilder(service.route).append(" count=").append(rows.size());
                for (Expected wanted : expected) {
                    int index = -1;
                    for (int i = 0; i < rows.size(); i++) {
                        if (wanted.id().equals(rows.get(i).identity().id())) index = i;
                    }
                    assertTrue("missing " + wanted.id(), index >= 0);
                    Candidate row = rows.get(index);
                    assertEquals(query.type(), row.identity().type());
                    assertEquals(wanted.title(), row.title());
                    assertEquals(wanted.year(), row.year());
                    verifyRendered(binding.recycler, index, row);
                    report.append(" shown=").append(wanted.id()).append("/").append(row.year());
                }
                Bundle evidence = new Bundle();
                evidence.putString("doubanSearch", report.toString());
                ins.sendStatus(2, evidence);
            } finally { ui(() -> { picker.dismiss(); return null; }); }
        } finally { ui(() -> { host.finish(); return null; }); }
    }

    private void verifyRendered(RecyclerView list, int index, Candidate row) throws Exception {
        ui(() -> { list.scrollToPosition(index); return null; });
        long end = SystemClock.elapsedRealtime() + 5000;
        do {
            if (ui(() -> {
                RecyclerView.ViewHolder holder = list.findViewHolderForAdapterPosition(index);
                if (holder == null || !holder.itemView.isShown()) return false;
                TextView title = holder.itemView.findViewById(R.id.title);
                TextView subtitle = holder.itemView.findViewById(R.id.subtitle);
                return title.isShown() && subtitle.isShown() && row.title().contentEquals(title.getText())
                        && subtitle.getText().toString().contains(String.valueOf(row.year()));
            })) return;
            SystemClock.sleep(100);
        } while (SystemClock.elapsedRealtime() < end);
        fail("missing rendered row for " + row.identity().id());
    }

    private <T> T ui(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        ins.runOnMainSync(task);
        return task.get();
    }

    private static <T> T field(MetadataMatchDialog picker, String name, Class<T> type) throws Exception {
        Field field = MetadataMatchDialog.class.getDeclaredField(name);
        field.setAccessible(true);
        return type.cast(field.get(picker));
    }
}
