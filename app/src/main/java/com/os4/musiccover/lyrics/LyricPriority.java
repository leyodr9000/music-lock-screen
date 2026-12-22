package com.os4.musiccover.lyrics;

/** Preferences only apply within one binding. A song, session or settings change clears it. */
final class LyricPriority {
    static final String APPLE="com.apple.android.music";
    static boolean needsProvider(int source) {
        return source!=LyricSource.SRC_LYRICON && source!=LyricSource.SRC_SUPERLYRIC
                && source!=LyricSource.SRC_LOCAL && source!=LyricSource.SRC_LYRIC_INFO;
    }

    private static int rank(int source) {
        return switch(source) {
            case LyricSource.SRC_LYRICON -> 6;
            case LyricSource.SRC_LYRIC_INFO -> 5;
            case LyricSource.SRC_SUPERLYRIC -> 4;
            case LyricSource.SRC_DATABASE, LyricSource.SRC_HUB -> 3;
            case LyricSource.SRC_NONE -> 0;
            default -> 1;
        };
    }
    static boolean replace(String pkg,int current,int next) {
        return !APPLE.equals(pkg) || rank(next)>=rank(current);
    }
}
