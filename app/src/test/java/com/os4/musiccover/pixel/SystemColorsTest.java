package com.os4.musiccover.pixel;

import org.junit.Test;
import static com.os4.musiccover.SystemColors.*;
import static org.junit.Assert.*;

public class SystemColorsTest {
    @Test public void eachControlHasAnIndependentStableBit() {
        int all=0;
        for (int part:new int[]{PILL,LOCK,UNLOCK,FINGERPRINT,LEFT,RIGHT,SHELF,CLOCK,PLAYER,SWITCH,NOTIFICATION}) {
            assertEquals(1,Integer.bitCount(part));
            assertEquals(0,all&part);
            all|=part;
        }
        assertEquals(ALL,all);
        assertEquals(0,valid(-1));
        assertEquals(0,valid(0));
        assertEquals(PILL,valid(PILL|0x1000000));
    }

    @Test public void originalPillChoiceMigratesOnceAndNewStatesStayIndependent() {
        assertEquals(0,fromSaved(-1,false));
        assertEquals(0,fromSaved(0,false));
        for (int old=0;old<NOTIFICATION;old++) {
            int migrated=fromSaved(old,false);
            assertEquals(old,migrated&~NOTIFICATION);
            assertEquals((old&PILL)!=0,(migrated&NOTIFICATION)!=0);
            assertEquals(migrated,fromSaved(migrated,true));
        }
        for (int saved=0;saved<=ALL;saved++) assertEquals(saved,fromSaved(saved,true));
    }

    @Test public void everyCombinationSeparatesEntryStatesAndPhysicalShortcuts() {
        for (int mask=0;mask<=ALL;mask++) {
            assertEquals((mask&LOCK)!=0,FingerprintStyle.keepColor(mask,FingerprintStyle.Icon.LOCK));
            assertEquals((mask&UNLOCK)!=0,FingerprintStyle.keepColor(mask,FingerprintStyle.Icon.UNLOCK));
            assertEquals((mask&FINGERPRINT)!=0,FingerprintStyle.keepColor(mask,FingerprintStyle.Icon.FINGERPRINT));
            assertEquals((mask&(LOCK|UNLOCK|FINGERPRINT))!=0,FingerprintStyle.keepColor(mask,FingerprintStyle.Icon.NONE));
            assertEquals((mask&LEFT)!=0,keepShortcut(mask,110,540));
            assertEquals((mask&RIGHT)!=0,keepShortcut(mask,970,540));
        }
    }

    @Test public void missingBoundsAndRotationProtectReservedShortcut() {
        for (float x:new float[]{-1,0,Float.NaN,500,1050}) {
            assertTrue(keepShortcut(RIGHT,x,500));
            assertTrue(keepShortcut(LEFT,x,500));
            assertFalse(keepShortcut(PLAYER|PILL,x,500));
        }
        assertTrue(keepShortcut(LEFT,100,0));
        assertFalse(keepShortcut(LEFT,810,540));
        assertTrue(keepShortcut(LEFT,810,1200));
    }
}
