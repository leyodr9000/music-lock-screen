package com.os4.musiccover.pixel;

/** Sizes depend on focus only. Line length affects horizontal scrolling, never typography. */
final class LyricLayout {
    static final float FADE_START=.785f;

    // Live rows may use the whole region above the lowered focus, including
    // an extra row during a spring. Keep the symmetric window for timelines.
    static int radius(float height,float font,float step,boolean live,int limit) {
        float above=height*(live ? FADE_START : .5f);
        return Math.min(limit,2+(int)Math.ceil((above+font)/step));
    }

    // Live metadata has history but no upcoming rows. Center the available block
    // while keeping the active row (including any translation) above the fade.
    static float liveOffset(float height,float historyHeight,float activeHeight) {
        float room=height*(FADE_START-.5f)-activeHeight*.5f;
        return Math.max(0,Math.min(historyHeight*.5f,room));
    }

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

    // Blend the second focus into the preceding slot. Its height contributes half
    // to each adjacent gap, so both voices stay centered even with translations.
    static float focus(float offset,float spread) {
        return focus(offset)+spread*focus(offset+1);
    }

    static float distance(float offset,float spread,float current,float other,float gap,float lineHeight) {
        float base=distance(offset,current,other,gap,lineHeight);
        float extra=Math.max(-1,Math.min(1,offset+1))*(current-other)*lineHeight;
        return base+spread*.5f*(other*lineHeight+gap+extra);
    }

    static float scroll(float advance,float width,float available) {
        return Math.max(0,Math.min(width-available,advance-available*.55f));
    }
}
