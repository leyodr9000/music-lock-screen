package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class DockColorsTest {
    private static double contrast(int a,int b) {
        double x=DockColors.luminance(a), y=DockColors.luminance(b);
        return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);
    }

    @Test public void noColorInTransparentOrGrayArt() {
        assertEquals(DockColors.NEUTRAL,DockColors.albumTone(new int[]{0xffffffff,0xff121212,0xffc4c5c8,0x00ff1122}));
        assertEquals(DockColors.NEUTRAL,DockColors.albumTone(new int[]{}));
    }
    @Test public void warmArtAndCoolClockStayDistinct() {
        int tone=DockColors.albumTone(new int[]{0xffd36427,0xffea6633,0xffab522c,0xff3366bb});
        DockColors c=DockColors.from(tone,0xffaaedff);
        assertTrue((c.surface>>16&255)>(c.surface&255));
        assertEquals(0xffaaedff,c.badge);
        assertEquals(c.surface,DockColors.blend(c.surface,c.badge,0));
        assertEquals(c.badge,DockColors.blend(c.surface,c.badge,1));
    }
    @Test public void collapsingRestoresClockWithoutChangingMediaAccent() {
        int tone=DockColors.albumTone(new int[]{0xffca2916,0xffc72f1c,0xffc72913});
        int system=DockColors.DEFAULT_CLOCK;
        DockColors open=DockColors.controls(tone,DockColors.albumClock(tone,system));
        DockColors mini=DockColors.controls(tone,system);
        assertNotEquals(system,mini.badge);
        assertEquals(open.badge,mini.badge);
        assertEquals(open.glyph,mini.glyph);
        assertEquals(open.surface,mini.surface);
        assertEquals(system,DockColors.controls(DockColors.NEUTRAL,system).badge);
    }
    @Test public void sharedAccentFollowsArtworkAcrossWarmGrayAndCoolTracks() {
        int monet=0xffa9eef8;
        for (int pixel:new int[]{0xffed8833,0xffeeeeee,0xff2255cc,0xff131313,0xffed8833}) {
            int tone=DockColors.albumTone(new int[]{pixel});
            int fallback=DockColors.fallback(true,monet);
            DockColors palette=DockColors.controls(tone,fallback);
            assertEquals(DockColors.albumClock(tone,fallback),palette.badge);
            assertNotEquals(monet,palette.badge);
            if (tone==DockColors.NEUTRAL) assertEquals(0xffe6e6e6,palette.badge);
            assertTrue(contrast(palette.badge,palette.surface)>4.5);
            assertTrue(contrast(palette.badge,palette.glyph)>4.5);
        }
        assertEquals(monet,DockColors.fallback(false,monet));
    }
    @Test public void lowLightAndLegibilityAcrossColorRange() {
        for(int r=0;r<256;r+=51) for(int g=0;g<256;g+=51) for(int b=0;b<256;b+=51) {
            int tone=DockColors.albumTone(new int[]{0xff000000|r<<16|g<<8|b});
            for (int clock:new int[]{0xffffffff,0xff010101,0xffaaefff,0xffffe066,0xffff0000,0xff2222dd}) {
                DockColors c=DockColors.from(tone,clock);
                assertEquals(255,c.surface>>>24);
                assertTrue(DockColors.luminance(c.surface)<.105);
                assertTrue(contrast(c.badge,c.glyph)>4.5);
                for(float lift:new float[]{0,.075f}) {
                    int fill=DockColors.blend(c.surface,c.badge,lift);
                    assertTrue(contrast(fill,c.ink)>4.5);
                    assertTrue(contrast(fill,c.arrow)>3);
                    assertTrue(contrast(fill,c.badge)>3);
                }
            }
        }
    }
    @Test public void albumClockKeepsAlbumHueAndFallsBackToSystemForGray() {
        int original=0xffa9eef9;
        assertEquals(original,DockColors.albumClock(DockColors.NEUTRAL,original));
        for (int channel:new int[]{0,8,16}) {
            int tone=DockColors.albumTone(new int[]{0xff000000|(240<<channel)});
            int clock=DockColors.albumClock(tone,original);
            assertTrue(((clock>>channel)&255)>((clock>>((channel+8)%24))&255));
            assertTrue(DockColors.luminance(clock)>=.60);
            assertTrue(contrast(clock,tone)>6);
        }
    }
}
