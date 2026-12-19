package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class TrackLabelsTest {
    private static final String NETEASE="com.netease.cloudmusic";

    @Test public void lineChangesAndEmptyGapsKeepOneSong() {
        for (String line:new String[]{"first line","second line","",null}) {
            TrackLabels l=TrackLabels.read(NETEASE,line,"Song - Artist","Song","Artist");
            assertEquals("Song",l.title);
            assertEquals("Artist",l.artist);
            assertEquals("Song - Artist",l.combined);
        }
    }
    @Test public void cachedBluetoothLabelStillMatchesAfterPlayerRestoresTitle() {
        TrackLabels l=TrackLabels.read(NETEASE,"Song","Artist","Song","Artist");
        assertEquals("Song - Artist",l.combined);
        assertEquals("Artist",l.artist);
    }
    @Test public void unrelatedArtistTextStaysIntact() {
        TrackLabels l=TrackLabels.read(NETEASE,"Song","Band - Guest","Song","Album");
        assertEquals("Band - Guest",l.artist);
        assertNull(l.combined);
    }
    @Test public void otherPlayersAndOrdinaryTitlesAreUnaffected() {
        assertEquals("Chill",TrackLabels.read("app.sona.music","Chill","Artist","Other",null).title);
        assertEquals("Song",TrackLabels.read(NETEASE,"Song","Artist",null,null).title);
        assertEquals("Next",TrackLabels.read(NETEASE,"line",null,"Next",null).title);
    }

    @Test public void liveLineRequiresAnActualNetEaseBluetoothLabel() {
        TrackLabels bt=TrackLabels.read(NETEASE,"Line","Song - Artist","Song","Artist");
        assertEquals("Line",bt.liveLine(" Line ","Song - Artist"));
        assertNull(bt.liveLine("Song","Song - Artist"));
        assertNull(bt.liveLine("Line","Other - Artist"));
        assertNull(bt.liveLine("  ","Song - Artist"));
        assertNull(bt.liveLine("纯音乐，请欣赏","Song - Artist"));
        TrackLabels plain=TrackLabels.read(NETEASE,"Old title","Artist","Song","Artist");
        assertNull(plain.liveLine("Old title","Artist"));
        assertNull(TrackLabels.read("app.sona.music","Line","Song - Artist","Song","Artist")
                .liveLine("Line","Song - Artist"));
    }

    @Test public void cardFallbackRequiresThisSongAndArtist() {
        TrackLabels t=TrackLabels.read(NETEASE,"line","Song - Artist","Song","Artist");
        assertTrue(t.matchesCard("Song","Artist"));
        assertTrue(t.matchesCard("Song","Song - Artist"));
        assertFalse(t.matchesCard("Song","Another artist"));
        assertFalse(t.matchesCard("Previous","Artist"));
        assertFalse(t.matchesCard("line","Artist"));
        assertFalse(TrackLabels.EMPTY.matchesCard("",""));
    }

    @Test public void carTitleNeedsCorroborationAfterReconnect() {
        TrackLabels t=TrackLabels.read(NETEASE,"line2","Song - Artist","line1","Song - Artist","Song");
        assertTrue(t.matchesCard("Song","Artist"));
        assertEquals("line2",t.liveLine("line2","Song - Artist"));
        assertEquals("Next",TrackLabels.read(NETEASE,"line","Next - Band","Next","Band","Song").title);
    }
}
