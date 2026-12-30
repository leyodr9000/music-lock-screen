package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackJournalTest {
    private final PlaybackJournal journal=new PlaybackJournal(100);

    @Test public void missingCardOrEmptyUnlockGetsBoundedIndependentCheck() {
        PlaybackJournal.MediaCheck check=new PlaybackJournal.MediaCheck();
        assertFalse(check.begin(0,"display-off",0));
        assertFalse(check.begin(0,"shown",1));
        assertFalse(check.begin(0,"bar-state-0",1));
        assertTrue(check.begin(0,"native-card/no-scroller",1));
        assertFalse(check.begin(8000,"report",1));
        check.done();
        assertTrue(check.begin(9000,"bar-state-0",0));
        check.done();
        assertFalse(check.begin(13999,"native-card/session",0));
        assertTrue(check.begin(14000,"report",1));
    }

    @Test public void lossAndRecoverySurviveLaterCallbackNoise() {
        journal.frame(6600,true,false,"shown");
        journal.event(6958,"play:1 hold",true);
        journal.frame(6963,false,true,"native-card/session");
        journal.frame(6988,false,true,"native-card/session");
        for(int i=0;i<220;i++) journal.event(7000+i,"during"+i,false);
        journal.frame(7239,true,false,"shown");
        for(int i=0;i<400;i++) journal.event(8000+i,"callback"+i,false);
        String report=journal.report();
        assertTrue(report.contains("recoveredMs=276"));
        assertTrue(report.contains("play:1 hold"));
        assertTrue(report.contains("cardLosses=1"));
        assertFalse(report.contains("callback0\n"));
        assertTrue(report.length()<25000);
    }

    @Test public void screenOffAndUnlockDoNotCountAsMissingCards() {
        journal.frame(100,true,false,"mini");
        journal.frame(200,false,false,"display-off");
        journal.frame(300,false,true,"native-card/session");
        journal.frame(400,true,false,"mini");
        journal.frame(500,false,false,"going-away");
        assertTrue(journal.report().contains("cardLosses=0"));
        assertFalse(journal.report().contains("recoveredMs="));
    }

    @Test public void detailIsTemporaryAndRepeatedEventsCoalesce() {
        journal.expand(150);
        assertTrue(journal.detailed(5149));
        assertFalse(journal.detailed(5150));
        journal.event(100,"event",true);
        journal.event(300,"event",true);
        journal.event(600,"event",true);
        assertTrue(journal.report().contains("duplicates=1"));
        assertTrue(journal.report().contains("+500ms event"));
    }
}
