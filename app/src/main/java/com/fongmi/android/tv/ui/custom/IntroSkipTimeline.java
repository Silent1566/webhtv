package com.fongmi.android.tv.ui.custom;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;

import com.fongmi.android.tv.player.IntroSkipSegmentColors;
import com.fongmi.android.tv.service.IntroSkipService.IntroSkipPlan;
import com.fongmi.android.tv.service.IntroSkipService.Segment;
import com.fongmi.android.tv.service.IntroSkipService.Segment.Kind;

import java.util.ArrayList;
import java.util.List;

/** Display-only intervals. Never feed these ranges back into the skip decision. */
final class IntroSkipTimeline {
    private record Range(Kind kind, long start, long end, int color) {
        long left(long duration) { return start < 0 ? Math.max(0, duration + start) : start; }
        long right(long duration) { return Math.min(duration, end); }
    }

    private final List<Range> ranges = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    void update(IntroSkipPlan plan, long opening, long ending) {
        ranges.clear();
        for (Segment segment : plan.getAll()) {
            Kind kind = segment.getKind();
            if ((kind == Kind.INTRO && opening > 0) || (kind == Kind.OUTRO && ending > 0)) continue;
            long end = segment.isOpenEnded() ? Long.MAX_VALUE : segment.getEndMs();
            add(kind, Math.max(0, segment.getStartMs()), end);
        }
        if (opening > 0) add(Kind.INTRO, 0, opening);
        // History stores a duration from the end, not an absolute timestamp.
        if (ending > 0) add(Kind.OUTRO, -ending, Long.MAX_VALUE);
    }

    private void add(Kind kind, long start, long end) {
        if (end > start) ranges.add(new Range(kind, start, end, IntroSkipSegmentColors.get(kind)));
    }

    Kind kindAt(long position, long duration) {
        if (duration <= 0) return null;
        // Hit-test in reverse paint order, including overlapping manual overrides.
        for (int i = ranges.size() - 1; i >= 0; i--) {
            Range range = ranges.get(i);
            if (position >= range.left(duration) && position < range.right(duration)) return range.kind();
        }
        return null;
    }

    void draw(Canvas canvas, Rect track, long duration, float density) {
        if (duration <= 0 || track.width() <= 0) return;
        // Separate rail above the bar keeps played, buffered and thumb layers readable.
        float y = track.exactCenterY() - 7 * density;
        for (int i = 0; i < ranges.size(); i++) {
            Range range = ranges.get(i);
            long start = range.left(duration), end = range.right(duration);
            if (start >= end) continue;
            float left = track.left + track.width() * (start / (float) duration);
            float right = track.left + track.width() * (end / (float) duration);
            paint.setColor(range.color());
            canvas.drawRect(Math.min(left, track.right - 1), y - 1.5f * density,
                    Math.min(track.right, Math.max(left + 1, right)), y + 1.5f * density, paint);
        }
    }
}
