package com.os4.musiccover.lyrics;

/** A short display history, never inserted into the song cache or exported as timed lyrics. */
final class LiveLyrics {
    private final String[] rows=new String[3];
    private final String[] translations=new String[rows.length];
    private int index=-1;
    private long start;
    private float msPerChar=295;
    private int duration;

    void clear() {
        java.util.Arrays.fill(rows,null);
        java.util.Arrays.fill(translations,null);
        index=-1;
        msPerChar=295;
    }

    void update(String line,long position) { update(line,"",position); }

    String translation(int i) {
        return text(i).isEmpty() ? "" : translations[i%rows.length];
    }

    boolean translated() {
        for (String value:translations) if (value!=null && !value.isBlank()) return true;
        return false;
    }

    void update(String line,String sub,long position) {
        if (line==null || line.isBlank()) {
            if (index>=0) clear();
            return;
        }
        if (index>=0) {
            long elapsed=position-start;
            String last=text(index);
            if (elapsed< -300 || elapsed>15000) clear();
            else if (line.equals(last)) {
                if (!sub.isBlank()) translations[index%rows.length]=sub;
                return;
            }
            else if (elapsed>=850 && elapsed<=7500) {
                float pace=elapsed/(float)Math.max(1,last.codePointCount(0,last.length()));
                msPerChar=.7f*msPerChar+.3f*Math.max(120,Math.min(500,pace));
            }
        }
        rows[++index%rows.length]=line;
        translations[index%rows.length]=sub;
        start=position;
        duration=Math.max(1100,Math.min(6500,Math.round(msPerChar*line.codePointCount(0,line.length()))));
    }

    int index() { return index; }
    String text(int i) {
        return i<0 || i>index || index-i>=rows.length ? "" : rows[i%rows.length];
    }
    float highlight(long position) {
        return sweep(text(index),position-start,duration);
    }
    // Estimate in Unicode code points, then map the playhead back to UTF-16 for TextPaint.
    // Never apply this estimate to a line with real syllable times.
    private static float sweep(String text,long elapsed,long duration) {
        if (elapsed<=0 || text.isEmpty()) return 0;
        if (elapsed>=duration) return text.length();
        int count=text.codePointCount(0,text.length());
        float progress=count*(elapsed/(float)duration);
        if (progress>=count) return text.length();
        if (count==text.length()) return progress;
        int whole=(int)progress;
        int start=text.offsetByCodePoints(0,whole);
        return start+(progress-whole)*Character.charCount(text.codePointAt(start));
    }
    static float highlight(LyricLine line,long position,long nextStart) {
        return highlight(line,position,nextStart,line.end);
    }
    static float highlight(LyricLine line,long position,long nextStart,long leadEnd) {
        if (line.hasWords()) return line.sungChars((int)Math.max(0,Math.min(Integer.MAX_VALUE,position)));
        long end=leadEnd>line.start ? leadEnd : nextStart;
        if (nextStart>line.start && nextStart<end) end=nextStart;
        long span=end-line.start;
        if (span<=0 || span>9500) span=Math.max(1100,Math.min(6500,line.text.codePointCount(0,line.text.length())*295));
        return sweep(line.text,position-line.start,span);
    }
}
