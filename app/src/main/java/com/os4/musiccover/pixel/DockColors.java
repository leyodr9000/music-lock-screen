package com.os4.musiccover.pixel;

/** Opaque tonal roles. Keep album hue independent of the source image's brightness. */
final class DockColors {
    final int surface,ink,badge,glyph,arrow,rim;
    static final int NEUTRAL=0xff3a3a3a;
    static final int DEFAULT_CLOCK=0xffdde2e6;

    DockColors(int surface,int ink,int badge,int glyph,int arrow,int rim) {
        this.surface=surface; this.ink=ink; this.badge=badge;
        this.glyph=glyph; this.arrow=arrow; this.rim=rim;
    }
    // The selected content and the notification row toggle do not end the music page.
    static boolean tintShortcuts(boolean albumPage,boolean artworkEnabled,float shadePull) {
        return albumPage && artworkEnabled && shadePull<.24f;
    }

    static boolean sceneFace(String name) {
        return name.equals("com.android.systemui.shared.clocks.view.FlexClockViewGroup")
                || name.equals("com.android.systemui.shared.clocks.view.FlexClockTextView")
                || name.equals("com.android.systemui.customization.clocks.view.DigitalClockTextView")
                || pluginFace(name);
    }

    static boolean pluginFace(String name) {
        if (name.startsWith("org.uwuaosp.clock.")
                && (name.endsWith("Renderer") || name.endsWith("View"))) return true;
        return name.startsWith("com.android.systemui.clocks.") &&
                (name.endsWith("ClockViewGroup") || name.endsWith("ClockSmallViewGroup")
                || name.endsWith(".CustomDigitalTextView") || name.endsWith(".LottieDigitalTextView"));
    }

    // Pixel BigNum has no clock class or resource name. The small face is
    // the generated #2 square with four stacked ImageViews in the clock row.
    static boolean dial(int id,int w,int h,int top,int screen) {
        return id==2 && w>0 && Math.abs(w-h)<=1 && top>=0 && top<screen*.35f;
    }

    static int blend(int a,int b,float t) {
        int r=Math.round(((a>>16)&255)*(1-t)+((b>>16)&255)*t);
        int g=Math.round(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
        int blue=Math.round((a&255)*(1-t)+(b&255)*t);
        return 0xff000000 | r<<16 | g<<8 | blue;
    }
    static double luminance(int c) {
        return .2126*linear(c>>16&255)+.7152*linear(c>>8&255)+.0722*linear(c&255);
    }
    private static double linear(int channel) {
        double n=channel/255.0;
        return n<=.04045?n/12.92:Math.pow((n+.055)/1.055,2.4);
    }
    // An achromatic cover should not borrow a saturated wallpaper hue. The
    // native clock color is still the fallback when the session has no art.
    static int fallback(boolean artwork,int system) {
        return artwork ? 0xffe6e6e6 : system;
    }
    static int albumClock(int album,int fallback) {
        if (album==NEUTRAL) return fallback;
        // albumTone maps each hue channel to [39,78]. Reuse that exact hue
        // at a much lighter tone for the digits on the music backdrop.
        int accent=0xff000000;
        for (int shift=0;shift<=16;shift+=8) {
            int channel=(album>>shift)&255;
            int level=Math.max(0,Math.min(39,channel-39));
            accent|=(174+level*2)<<shift;
        }
        while (luminance(accent)<.60) accent=blend(accent,0xffffffff,.1f);
        return accent;
    }

    // Collapsing the player restores the system clock, not the media controls.
    static DockColors controls(int album,int clock) {
        return from(album,albumClock(album,clock));
    }

    static DockColors from(int album,int clock) {
        int accent=clock>>>24==0 ? DEFAULT_CLOCK : clock|0xff000000;
        // The actual clock is normally already light. Keep its hue even with a dark theme.
        while (luminance(accent)<.48) accent=blend(accent,0xffffffff,.16f);
        int bg=blend(album,accent,album==NEUTRAL?.09f:.035f);
        int text=blend(0xffffffff,bg,.075f);
        int mark=blend(0xff07090d,bg,.26f);
        return new DockColors(bg,text,accent,mark,blend(text,bg,.19f),blend(bg,text,.17f));
    }

    // Bin by hue instead of averaging complementary colors into gray. Neighboring bins
    // vote together, so a color close to a bucket boundary does not split its vote.
    static int albumTone(int[] pixels) {
        int bins=24;
        double[] weight=new double[bins],rs=new double[bins],gs=new double[bins],bs=new double[bins];
        for(int argb:pixels) {
            if ((argb>>>24)<192) continue;
            int r=argb>>16&255,g=argb>>8&255,b=argb&255;
            int high=Math.max(r,Math.max(g,b)),low=Math.min(r,Math.min(g,b)),span=high-low;
            if (span<14 || high<18 || low>227) continue;
            double sector=high==r?(g-b)/(double)span:high==g?2+(b-r)/(double)span:4+(r-g)/(double)span;
            int bin=((int)Math.round(sector*4)+bins)%bins;
            double w=Math.sqrt(span)*(.35+.65*span/high);
            weight[bin]+=w;
            rs[bin]+=w*(r-low)/span; gs[bin]+=w*(g-low)/span; bs[bin]+=w*(b-low)/span;
        }
        double best=0;
        int center=0;
        for(int i=0;i<bins;i++) {
            double v=vote(weight,i);
            if(v>best) { best=v;center=i; }
        }
        if (best<pixels.length*.047 || best==0) return NEUTRAL;
        int r=tone(vote(rs,center)/best),g=tone(vote(gs,center)/best),b=tone(vote(bs,center)/best);
        return 0xff000000 | r<<16 | g<<8 | b;
    }
    private static double vote(double[] values,int i) {
        int n=values.length;
        return values[i]+.58*(values[(i+n-1)%n]+values[(i+1)%n]);
    }
    private static int tone(double fraction) { return 39+(int)Math.round(39*fraction); }
}
