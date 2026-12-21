package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class ShadeMotionTest {
    @Test public void shadeReturnHoldsOnlyBackdropUntilCarouselIsStable() {
        ShadeMotion.Return r=new ShadeMotion.Return();
        assertFalse(r.frame(true,true,false,0,0));
        assertTrue(r.frame(true,false,true,1,400));
        assertTrue(r.frame(true,false,true,.5f,10000));
        assertEquals(1,r.wash,0);
        assertTrue(r.frame(true,true,false,0,10016));
        assertEquals(0,r.content,0);
        for (int i=1;i<=3;i++) {
            assertTrue(r.frame(true,false,false,0,10016+i*8));
            assertEquals(1,r.wash,0);
            assertEquals(0,r.content,0);
        }
        assertEquals(1,r.gaps);
        assertTrue(r.frame(true,true,false,0,10048));
        assertTrue(r.frame(true,true,false,0,10112));
        assertTrue(r.content>0 && r.content<1);
        assertFalse(r.frame(true,true,false,0,10165));
        assertEquals(1,r.content,0);
    }

    @Test public void returnNeverArmsOnStockPageAndDropsOnUnlockOrMissingPlayer() {
        ShadeMotion.Return r=new ShadeMotion.Return();
        assertFalse(r.frame(true,false,true,1,0));
        assertFalse(r.frame(true,false,false,0,100));
        assertFalse(r.frame(true,true,false,0,110));
        assertTrue(r.frame(true,false,false,1,120));
        assertTrue(r.frame(true,false,false,0,140));
        assertFalse(r.frame(false,false,false,0,150));
        assertEquals(0,r.wash,0);
        assertFalse(r.frame(true,false,false,0,160));
        assertFalse(r.frame(true,true,false,0,250));
        assertTrue(r.frame(true,false,false,1,350));
        assertTrue(r.frame(true,false,false,0,400));
        assertFalse(r.frame(true,false,false,0,700));
        assertEquals(0,r.wash,0);
    }

    @Test public void reopeningShadeKeepsWashAndRestartsReturn() {
        ShadeMotion.Return r=new ShadeMotion.Return();
        assertFalse(r.frame(true,true,false,0,0));
        assertTrue(r.frame(true,false,false,1,15));
        assertTrue(r.frame(true,false,false,.35f,35));
        assertTrue(r.frame(true,false,false,1,60));
        assertEquals(1,r.wash,0);
        assertTrue(r.frame(true,false,false,0,5000));
        assertEquals(1,r.wash,0);
    }

    @Test public void notificationListWithQsCollapsedRetainsWashWithoutHidingRowsOrRequestingFrames() {
        ShadeMotion.Return r=new ShadeMotion.Return();
        assertFalse(r.frame(true,true,false,0,0));
        for (int ms:new int[]{10,100,500,7000}) {
            assertTrue(r.frame(true,false,true,0,ms));
            assertEquals(1,r.wash,0);
            assertFalse(r.maskRows);
            assertFalse(r.animating);
        }
        assertTrue(r.frame(true,false,false,0,7020));
        assertTrue(r.maskRows);
        assertTrue(r.animating);
        assertTrue(r.frame(true,true,false,0,7030));
        assertFalse(r.maskRows);
        assertFalse(r.frame(true,true,false,0,7180));
    }

    @Test public void shadeReturnMaskCannotOutliveTheMissingCarrierOrTouchTheShade() {
        ShadeMotion.Return r=new ShadeMotion.Return();
        r.frame(true,true,false,0,0);
        r.frame(true,false,true,1,20);
        r.frame(true,false,false,.12f,60);
        assertTrue(r.maskRows);
        r.frame(true,false,false,.12f,361);
        assertFalse(r.maskRows);
        assertFalse(r.animating);
        r.frame(true,false,true,0,370);
        assertFalse(r.maskRows);
        r.frame(true,false,false,0,380);
        assertTrue(r.maskRows);
        assertFalse(r.frame(true,false,false,0,680));
        assertFalse(r.maskRows);
        assertFalse(r.animating);
    }

    @Test public void rapidCompactReturnsMaskTheLastNativeFrameUntilThePillIsReady() {
        ShadeMotion.CompactReturn r=new ShadeMotion.CompactReturn();
        long start=0;
        for (int duration:new int[]{261,255,270,260,266,261,264}) {
            assertFalse(r.frame(true,true,false,0,start));
            assertFalse(r.frame(true,false,true,1,start+100));
            start+=800;
            assertTrue(r.frame(true,false,false,.31f,start));
            for (int ms:new int[]{10,219,220,221,duration-1})
                assertTrue(r.frame(true,false,false,0,start+ms));
            assertFalse(r.frame(true,true,false,0,start+duration));
            start+=500;
        }
        assertEquals(7,r.gaps);
        assertEquals(0,r.expired);
    }

    @Test public void pillFollowsShortcutFadeBeforeCarrierReturns() {
        ShadeMotion.CompactReturn r=new ShadeMotion.CompactReturn();
        r.frame(true,true,false,0,0);
        for (int lag:new int[]{113,120,123}) {
            long t=lag*1000L;
            r.frame(true,false,true,1,t-500);
            for (int ms=0;ms<lag;ms+=8) {
                assertTrue(r.frame(true,false,false,0,t+ms));
                float shortcut=Math.min(1,ms/96f);
                assertEquals(shortcut,r.alpha(0,shortcut,t+ms),.001f);
            }
            assertFalse(r.frame(true,true,false,0,t+lag));
            assertEquals(1,r.alpha(0,1,t+lag),0);
        }
        assertEquals(3,r.early);
        assertEquals(0,r.expired);
    }

    @Test public void earlyHandoffKeepsOneFadeEvenWhenShortcutAppearsInOneFrame() {
        ShadeMotion.CompactReturn r=new ShadeMotion.CompactReturn();
        r.frame(true,true,false,0,0);
        r.frame(true,false,true,1,100);
        assertTrue(r.frame(true,false,false,0,300));
        assertEquals(0,r.alpha(0,1,300),0);
        assertEquals(.5f,r.alpha(0,1,336),.001f);
        assertFalse(r.frame(true,true,false,0,336));
        assertEquals(.5f,r.alpha(0,1,336),.001f);
        assertEquals(1,r.alpha(0,1,372),.001f);
        assertFalse(r.fading());
        assertTrue(r.frame(true,false,false,0,380));
        assertEquals(1,r.alpha(0,0,380),0);
    }

    @Test public void missingOrDisabledShortcutsCannotKeepPillHidden() {
        for (float shortcut:new float[]{-1,0}) {
            ShadeMotion.CompactReturn r=new ShadeMotion.CompactReturn();
            r.frame(true,true,false,0,0);
            r.frame(true,false,true,1,30);
            r.frame(true,false,false,0,600);
            assertEquals(0,r.alpha(0,shortcut,600),0);
            r.frame(true,true,false,0,650);
            float mid=r.alpha(0,shortcut,shortcut<0?655:795);
            assertEquals(.5f,mid,.001f);
            assertEquals(1,r.alpha(0,shortcut,850),.001f);
            assertFalse(r.fading());
        }
    }

    @Test public void shadeReversalAndUnlockCancelEarlyPill() {
        ShadeMotion.CompactReturn r=new ShadeMotion.CompactReturn();
        r.frame(true,true,false,0,0);
        r.frame(true,false,true,1,100);
        r.frame(true,false,false,.1f,500);
        assertEquals(0,r.alpha(.1f,1,500),0);
        assertEquals(.5f,r.alpha(.08f,1,560),.001f);
        assertFalse(r.frame(true,false,true,1,590));
        assertFalse(r.fading());
        assertTrue(r.frame(true,false,false,0,650));
        assertEquals(0,r.alpha(0,1,650),0);
        assertFalse(r.frame(false,false,false,0,670));
        assertFalse(r.fading());
        assertFalse(r.frame(true,false,false,0,690));
        assertFalse(r.frame(true,true,false,0,700));
        assertEquals(1,r.alpha(0,0,700),0);
    }

    @Test public void compactReturnCannotMaskFirstBindShadeOrUnlock() {
        ShadeMotion.CompactReturn r=new ShadeMotion.CompactReturn();
        assertFalse(r.frame(true,false,false,0,0));
        assertFalse(r.frame(true,true,false,0,1));
        assertFalse(r.frame(true,false,false,.35f,10));
        assertTrue(r.frame(true,false,false,.02f,50));
        assertFalse(r.frame(true,false,true,0,70));
        assertFalse(r.frame(true,false,true,1,8000));
        assertTrue(r.frame(true,false,false,0,8100));
        assertFalse(r.frame(false,false,false,0,8101));
        assertFalse(r.frame(true,false,false,0,8102));
    }

    @Test public void missingMiniCarrierTimesOutAndNeedsARealRebindBeforeRearming() {
        ShadeMotion.CompactReturn r=new ShadeMotion.CompactReturn();
        r.frame(true,true,false,0,0);
        assertTrue(r.frame(true,false,false,0,10));
        assertTrue(r.frame(true,false,false,0,509));
        assertFalse(r.frame(true,false,false,0,510));
        assertFalse(r.frame(true,false,false,0,511));
        assertEquals(1,r.expired);
        r.frame(true,true,false,0,520);
        assertTrue(r.frame(true,false,false,0,521));
    }

    @Test public void incomingRowWaitsOnlyForFirstLayoutInOpenPanel() {
        assertTrue(ShadeMotion.waitForHeight(true,false,false,false));
        assertTrue(ShadeMotion.waitForHeight(true,false,true,false));
        assertFalse(ShadeMotion.waitForHeight(true,false,true,true));
        assertFalse(ShadeMotion.waitForHeight(false,false,true,false));
        assertFalse(ShadeMotion.waitForHeight(true,true,true,false));
    }

    @Test public void replacementDoesNotResetThePanelDuringASwipe() {
        assertTrue(ShadeMotion.keepRows(false,90));
        assertFalse(ShadeMotion.keepRows(false,180));
        assertTrue(ShadeMotion.keepRows(true,350));
        assertFalse(ShadeMotion.keepRows(true,900));
    }

    @Test public void compactDragFadesReversiblyWithoutSelectingTheNativePage() {
        assertFalse(ShadeMotion.compactPage(false,true,0));
        assertFalse(ShadeMotion.compactPage(true,false,0));
        assertFalse(ShadeMotion.compactPage(true,true,.01f));
        assertTrue(ShadeMotion.compactPage(true,true,0));
        assertEquals(1,ShadeMotion.miniShadeAlpha(0),0);
        assertEquals(0,ShadeMotion.miniShadeAlpha(ShadeMotion.HANDOFF),0);
        float prev=1;
        for (int step=1;step<=100;step++) {
            float value=ShadeMotion.miniShadeAlpha(step/100f);
            assertTrue(value>=0 && value<=prev && prev-value<.1f);
            prev=value;
        }
        assertEquals(.5f,ShadeMotion.miniShadeAlpha(.08f),.001f);
    }

    @Test public void miniShelfFollowsThePlayerWithoutAnAbruptCut() {
        float oldCard=0,oldRows=0;
        for (int i=0;i<=100;i++) {
            float t=i/100f;
            float card=ShadeMotion.miniPlayerAlpha(t),rows=ShadeMotion.miniRowsAlpha(t);
            assertTrue(card>=oldCard && card-oldCard<.025f);
            assertTrue(rows>=oldRows && rows-oldRows<.025f);
            assertTrue(card>=rows);
            assertTrue(ShadeMotion.miniOffsetDp(t,true)>=ShadeMotion.miniOffsetDp(t,false));
            oldCard=card;
            oldRows=rows;
        }
        assertEquals(0f,ShadeMotion.miniPlayerAlpha(0),0);
        assertEquals(0f,ShadeMotion.miniRowsAlpha(0),0);
        assertEquals(1f,oldCard,0);
        assertEquals(1f,oldRows,0);
        assertEquals(0f,ShadeMotion.miniOffsetDp(1,true),0);
        assertEquals(0f,ShadeMotion.miniOffsetDp(1,false),0);
        assertTrue(ShadeMotion.miniRowsAlpha(.5f)>.25f);
    }
    @Test public void nativeCardOwnsTheEndOfTheGesture() {
        assertEquals(1057f,ShadeMotion.offset(1057,2670,0),0);
        assertEquals(0f,ShadeMotion.offset(1057,2670,ShadeMotion.HANDOFF),0);
        assertEquals(0f,ShadeMotion.offset(400,2670,1),0);
        assertEquals(1f,ShadeMotion.background(0),0);
        assertEquals(0f,ShadeMotion.background(ShadeMotion.HANDOFF),0);
    }
    @Test public void intermediateOffsetsStayWithinAvailableSpace() {
        float old=1,prev=1057;
        for (int i=0;i<=1000;i++) {
            float p=i/1000f;
            int room=Math.max(0,1057-2*i);
            float next=ShadeMotion.background(p);
            float move=ShadeMotion.offset(room,2670,p);
            assertTrue(next>=0 && next<=old);
            assertTrue(move>=0 && move<=room && move<=prev);
            assertTrue(prev-move<9);
            old=next;
            prev=move;
        }
    }
}
