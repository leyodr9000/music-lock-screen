package com.os4.musiccover.lyrics;

/** Only compare consecutive playback frames of a visibly presented timed lyric. */
final class LyricFrames {
    private int count,changes,gaps,maxGap;
    private int last=-2;
    private long lastTime,lastPosition;

    // Coarse polling is fine between lines. Hand off to vsync just before
    // a timed boundary so the first spring frame is not a whole poll late.
    static long delay(long position,long next,float speed) {
        if (next<=position || !(speed>0) || !Float.isFinite(speed)) return 40;
        return Math.min(40,Math.max(0,(long)((next-position)/speed)-32));
    }

    void reset() { last=-2; }
    String sample(int row,boolean playing,long now,long position) {
        if (!playing) { reset(); return null; }
        count++;
        String result=null;
        if (last!=-2) {
            long gap=now-lastTime;
            boolean change=row!=last;
            boolean stall=gap>=80 && gap<1500;
            if (change) changes++;
            if (stall) { gaps++; maxGap=Math.max(maxGap,(int)gap); }
            if (change || stall && (gaps<=3 || gaps%10==0))
                result="row="+row+" previous="+last+" drawGap="+gap+"ms deltaPos="+(position-lastPosition)+"ms";
        }
        last=row;
        lastTime=now;
        lastPosition=position;
        return result;
    }
    String status() { return "render frames="+count+" changes="+changes+" gaps80="+gaps+" maxGapMs="+maxGap; }
}
