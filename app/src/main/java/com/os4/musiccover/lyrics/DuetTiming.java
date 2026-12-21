package com.os4.musiccover.lyrics;

import java.util.Collections;
import java.util.List;

/** An index over the two voices, independent of playback direction and seek history. */
final class DuetTiming {
    static final DuetTiming EMPTY = new DuetTiming(Collections.emptyList(), 0);
    final int rightCount;
    private final List<LyricLine> lines;
    private final int[] previousOther, nextStart;

    static DuetTiming of(List<LyricLine> lines) {
        int right = 0;
        for (LyricLine row : lines) if (row.opposite) right++;
        return right == 0 ? EMPTY : new DuetTiming(lines, right);
    }

    private DuetTiming(List<LyricLine> lines, int right) {
        this.lines = lines;
        rightCount = right;
        int n = lines.size();
        previousOther = new int[n];
        nextStart = new int[n];
        int leftIndex = -1, rightIndex = -1;
        for (int i = 0; i < n; i++) {
            LyricLine row = lines.get(i);
            previousOther[i] = row.opposite ? leftIndex : rightIndex;
            int previous = row.opposite ? rightIndex : leftIndex;
            if (previous >= 0) nextStart[previous] = row.start;
            if (row.opposite) rightIndex = i;
            else leftIndex = i;
            nextStart[i] = -1;
        }
        // Untimed rows end at the next distinct onset. Equal starts can still form a pair.
        int next = -1;
        for (int i = n - 1; i >= 0; i--) {
            LyricLine row = lines.get(i);
            if (i + 1 < n && lines.get(i + 1).start > row.start) next = lines.get(i + 1).start;
            if (row.leadEnd <= row.start) nextStart[i] = next;
        }
    }

    boolean enabled() { return rightCount > 0 && rightCount < lines.size(); }

    int alignment(int i, int fallback) {
        if (!enabled() || i < 0 || i >= lines.size()) return fallback;
        return lines.get(i).opposite ? 2 : 0;
    }

    boolean singing(int i, long ms) {
        if (i < 0 || i >= lines.size()) return false;
        LyricLine row = lines.get(i);
        int end = row.leadEnd > row.start ? row.leadEnd : nextStart[i];
        return ms >= row.start && (end < 0 || ms < end)
                && (nextStart[i] < 0 || ms < nextStart[i]);
    }

    int otherVoice(int latest, long ms) {
        if (!enabled() || latest < 0 || latest >= lines.size()) return -1;
        int other = previousOther[latest];
        return singing(other, ms) ? other : -1;
    }

    float highlight(int i, long ms) {
        LyricLine row = lines.get(i);
        return LiveLyrics.highlight(row, ms, nextStart[i], row.leadEnd);
    }
}
