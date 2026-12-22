package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class AlbumCredentialTest {
    @Test public void cancelledSwipesFromViewLogFadeBackWithoutShowingStockLayout() {
        ShadeMotion.AlbumCredential a=new ShadeMotion.AlbumCredential();
        for (long start : new long[]{81129,83008}) {
            long end=start==81129 ? 81562 : 83537;
            assertTrue(a.frame(true,false,start));
            assertEquals(1f,a.alpha,0);
            assertFalse(a.frame(true,false,start+180));
            assertEquals(0f,a.alpha,0);
            assertFalse(a.frame(true,false,end-6));
            assertTrue(a.frame(false,true,end));
            assertEquals(0f,a.alpha,0);
            assertTrue(a.frame(false,true,end+60));
            assertTrue(a.alpha>0 && a.alpha<1);
            assertFalse(a.frame(false,true,end+125));
            assertEquals(1f,a.alpha,0);
        }
    }

    @Test public void veryShortReversalsStartFromCurrentAlpha() {
        ShadeMotion.AlbumCredential a=new ShadeMotion.AlbumCredential();
        a.frame(true,false,0);
        a.frame(true,false,64);
        float alpha=a.alpha;
        assertTrue(alpha>0 && alpha<1);
        a.frame(false,true,65);
        assertEquals(alpha,a.alpha,.0001);
        a.frame(false,true,100);
        float returning=a.alpha;
        assertTrue(returning>alpha);
        a.frame(true,false,110);
        assertEquals(returning,a.alpha,.0001);
        assertFalse(a.frame(false,false,111));
        assertEquals(1f,a.alpha,0);
    }

    @Test public void rebindGraceIsBoundedAndCannotStartWithoutActiveTransition() {
        ShadeMotion.AlbumCredential a=new ShadeMotion.AlbumCredential();
        assertFalse(a.bridge(true,0));
        a.frame(true,false,5);
        assertTrue(a.bridge(true,500));
        assertTrue(a.bridge(true,679));
        assertFalse(a.bridge(true,680));
        assertFalse(a.frame(false,false,680));
        assertFalse(a.bridge(true,681));
        a.frame(true,false,900);
        assertFalse(a.bridge(false,910));
        a.frame(false,false,910);
        assertFalse(a.bridge(true,915));
    }
}
