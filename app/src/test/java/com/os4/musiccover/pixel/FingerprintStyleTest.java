package com.os4.musiccover.pixel;

import org.junit.Test;
import android.R.attr;
import com.os4.musiccover.pixel.FingerprintStyle.Icon;
import static org.junit.Assert.*;

public class FingerprintStyleTest {
    @Test public void musicNotificationsKeepEveryVisibleGlyphOnTheAlbumPalette() {
        for (boolean view : new boolean[]{true,false}) {
            boolean expanded=FingerprintStyle.onAlbum(false,true,view,0);
            assertFalse(expanded);
            for (Icon icon : new Icon[]{Icon.LOCK,Icon.FINGERPRINT,Icon.UNLOCK}) {
                for (int preference=0;preference<=2;preference++) {
                    int rows=FingerprintStyle.resolve("stock",preference,expanded,true);
                    assertEquals(0,rows);
                    assertTrue(FingerprintStyle.canTintIcon("stock",rows,icon));
                    int album=FingerprintStyle.resolve("stock",preference,true,true);
                    assertEquals(preference!=2,FingerprintStyle.canTintIcon("stock",album,icon));
                }
            }
        }
        assertFalse(FingerprintStyle.canTintIcon("stock",0,Icon.NONE));
        assertFalse(FingerprintStyle.canTintIcon("drawable",0,Icon.UNLOCK));
    }

    @Test public void notificationPageTintsRestoredBackgroundRegardlessOfAlbumPreference() {
        for (int preference=0;preference<=2;preference++) {
            int album=FingerprintStyle.resolve("stock",preference,true,true);
            int rows=FingerprintStyle.resolve("stock",preference,false,true);
            assertEquals(preference==0,FingerprintStyle.tintBackground("stock",album,true));
            assertTrue(FingerprintStyle.tintBackground("stock",rows,true));
            assertFalse(FingerprintStyle.tintBackground("stock",rows,false));
            assertFalse(FingerprintStyle.tintBackground("drawable",rows,true));
        }
    }
    @Test public void externalStylesWinEvenWhenOurSelectionWasSavedEarlier() {
        String[] states={
            FingerprintStyle.classify(0,255,false,false,true,true),
            FingerprintStyle.classify(0,0,false,false,true,true),
            FingerprintStyle.classify(255,255,false,true,true,true),
            FingerprintStyle.classify(255,255,true,false,true,true),
            FingerprintStyle.classify(255,255,false,false,true,false),
            FingerprintStyle.classify(255,255,false,false,false,false)
        };
        assertArrayEquals(new String[]{"alpha","alpha","size","transform","drawable","unknown"},states);
        for (String state:states) for (int mode=0;mode<=2;mode++)
            assertEquals(0,FingerprintStyle.resolve(state,mode,true,true));
    }

    @Test public void allEntryGlyphsFollowBothStylesOnTheAlbum() {
        int[] glyphs={attr.state_first,attr.state_middle,attr.state_last};
        Icon[] icons={Icon.LOCK,Icon.FINGERPRINT,Icon.UNLOCK};
        for (int i=0;i<glyphs.length;i++) {
            int[] states={glyphs[i],-attr.state_single};
            Icon icon=FingerprintStyle.icon(states,true);
            assertEquals(icons[i],icon);
            assertEquals(icon,FingerprintStyle.icon(states,false));
            for (int mode=0;mode<=2;mode++) {
                assertEquals(mode,FingerprintStyle.resolve("stock",mode,true,icon!=Icon.NONE));
                assertEquals(0,FingerprintStyle.resolve("stock",mode,false,icon!=Icon.NONE));
                assertEquals(0,FingerprintStyle.resolve("drawable",mode,true,icon!=Icon.NONE));
            }
        }
    }

    @Test public void ambientStaysNativeUntilTheAlbumIsAwake() {
        for (int glyph:new int[]{attr.state_first,attr.state_middle,attr.state_last}) {
            int[] ambient={glyph,attr.state_single};
            assertEquals(Icon.NONE,FingerprintStyle.icon(ambient,false));
            assertEquals(Icon.NONE,FingerprintStyle.icon(new int[]{attr.state_single,glyph},false));
            assertEquals(FingerprintStyle.icon(new int[]{glyph},true),FingerprintStyle.icon(ambient,true));
        }
    }

    @Test public void unknownAndAmbiguousStatesStayUntouched() {
        for (int[] states:new int[][]{{},{0},{attr.state_single},{attr.state_enabled,-attr.state_last},
                {attr.state_first,attr.state_middle}}) {
            assertEquals(Icon.NONE,FingerprintStyle.icon(states,true));
            assertEquals(Icon.NONE,FingerprintStyle.icon(states,false));
        }
    }

    @Test public void draggingAndReversingDoNotReopenThePlayerCutout() {
        for (float pull:new float[]{0,.01f,.06f,.13f,.2f,.41f,.07f,.01f,0}) {
            assertTrue(FingerprintStyle.onAlbum(false,false,true,pull));
            assertFalse(FingerprintStyle.onAlbum(true,false,true,pull));
            assertFalse(FingerprintStyle.onAlbum(false,true,true,pull));
        }
        assertFalse(FingerprintStyle.onAlbum(false,false,true,ShadeMotion.HANDOFF));
        assertFalse(FingerprintStyle.onAlbum(false,false,false,.01f));
        assertTrue(FingerprintStyle.onAlbum(false,false,false,0));
    }

    @Test public void cancelledUnlockKeepsOnlyAlbumStylesUntilSystemHandoff() {
        for (int selected:new int[]{1,2}) {
            boolean held=FingerprintStyle.carryCredential(true,true,true,false,selected);
            assertTrue(held);
            for (int frame=0;frame<180;frame++) {
                held=FingerprintStyle.carryCredential(true,false,false,held,selected);
                assertTrue(held);
                assertEquals(selected,FingerprintStyle.resolve("stock",selected,held,true));
                assertEquals(0,FingerprintStyle.resolve("alpha",selected,held,true));
                assertEquals(0,FingerprintStyle.resolve("stock",selected,held,false));
            }
            assertFalse(FingerprintStyle.carryCredential(false,false,false,held,selected));
        }
    }

    @Test public void credentialsCannotStartAStyleOverNotificationsOrStockLock() {
        assertFalse(FingerprintStyle.carryCredential(true,true,true,false,0));
        assertFalse(FingerprintStyle.carryCredential(true,true,false,false,1));
        assertFalse(FingerprintStyle.carryCredential(true,false,true,false,1));
        assertFalse(FingerprintStyle.carryCredential(false,true,true,true,2));
    }

    @Test public void onlyExpandedEntryIconAcceptsAValidChoice() {
        String stock=FingerprintStyle.classify(255,255,false,false,true,true);
        assertEquals("stock",stock);
        for (int mode=1;mode<=2;mode++) {
            assertEquals(mode,FingerprintStyle.resolve(stock,mode,true,true));
            assertEquals(0,FingerprintStyle.resolve(stock,mode,false,true));
            assertEquals(0,FingerprintStyle.resolve(stock,mode,true,false));
        }
        assertEquals(0,FingerprintStyle.resolve(stock,44,true,true));
    }
}
