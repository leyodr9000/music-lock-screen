package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class FingerprintStyleTest {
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

    @Test public void lateAmbientFlagCannotReopenTheCutoutOnAnAwakePlayer() {
        assertTrue(FingerprintStyle.fingerprint(true,true,true));
        assertFalse(FingerprintStyle.fingerprint(true,true,false));
        assertTrue(FingerprintStyle.fingerprint(true,false,false));
        assertFalse(FingerprintStyle.fingerprint(false,true,true));
        assertFalse(FingerprintStyle.fingerprint(false,false,true));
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

    @Test public void onlyExpandedFingerprintAcceptsAValidChoice() {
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
