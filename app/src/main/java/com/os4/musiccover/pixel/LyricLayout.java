package com.os4.musiccover.pixel;

/** Sizes depend on focus only. Line length affects horizontal scrolling, never typography. */
final class LyricLayout {
    // Both covers fade into the full-screen lyric wash using the same page transition.
    static float backdropWeight(boolean square,float progress) {
        float cover=square?.36f:.82f;
        float lyrics=.82f*(1-.58f);
        return cover*(1-progress)+lyrics*progress;
    }

    static float focus(float offset) {
        return Math.max(0,1-Math.abs(offset));
    }

    static float size(float current,float other,float focus) {
        return other+(current-other)*focus;
    }

    // A pair of adjacent rows needs half of each row's height and exactly one gap.
    // Interpolate their centers while focus moves between them, even if the smaller
    // font is the current one. Translation space stays reserved across the track.
    static float distance(float offset,float current,float other,float gap,float lineHeight) {
        float near=Math.max(-1,Math.min(1,offset));
        return offset*(other*lineHeight+gap)+near*(current-other)*lineHeight*.5f;
    }

    static float scroll(float advance,float width,float available) {
        return Math.max(0,Math.min(width-available,advance-available*.55f));
    }
}
