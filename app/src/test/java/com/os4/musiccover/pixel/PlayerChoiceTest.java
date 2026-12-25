package com.os4.musiccover.pixel;

import com.os4.musiccover.PlayerExclusions;
import org.junit.Test;
import java.util.Set;
import static org.junit.Assert.*;

public class PlayerChoiceTest {
    private static final String VIDEO="tv.danmaku.bili", MUSIC="com.netease.cloudmusic";
    private static final Set<String> EXCLUDED=Set.of(VIDEO);

    @Test public void preferencesAreExactAndDeterministic() {
        assertTrue(PlayerExclusions.decode(null).isEmpty());
        assertTrue(PlayerExclusions.decode("").isEmpty());
        Set<String> values=PlayerExclusions.decode(" ,"+VIDEO+", "+MUSIC+","+VIDEO+",");
        assertEquals(Set.of(VIDEO,MUSIC),values);
        assertFalse(values.contains(VIDEO+".hd"));
        assertEquals(MUSIC+","+VIDEO,PlayerExclusions.encode(values));
        assertEquals(values,PlayerExclusions.decode(PlayerExclusions.encode(values)));
    }

    @Test public void noSelectionPreservesPreviousRanking() {
        PlayerChoice choice=new PlayerChoice(Set.of(),MUSIC,true);
        assertTrue(choice.accepts(VIDEO));
        assertTrue(choice.consider(VIDEO,3,false));
        assertTrue(choice.consider(MUSIC,1,true));
        assertEquals(5,choice.score);
        assertFalse(choice.excluded());
    }

    @Test public void excludedOwnerDoesNotNeedMetadataOrAnActiveSession() {
        for (boolean view:new boolean[]{true,false}) {
            PlayerChoice choice=new PlayerChoice(EXCLUDED,VIDEO,view);
            assertTrue(choice.excluded());
            assertFalse(choice.accepts(MUSIC));
            assertFalse(choice.accepts(VIDEO));
        }
    }

    @Test public void viewOwnerDistinguishesIdenticalTitles() {
        PlayerChoice choice=new PlayerChoice(EXCLUDED,MUSIC,true);
        assertFalse(choice.accepts(VIDEO));
        assertTrue(choice.accepts(MUSIC));
        assertTrue(choice.consider(MUSIC,1,true));
        assertFalse(choice.excluded());
    }

    @Test public void unboundPlayingVideoCannotFallThroughToPausedMusic() {
        PlayerChoice choice=new PlayerChoice(EXCLUDED,"",true);
        assertTrue(choice.consider(VIDEO,3,false));
        assertFalse(choice.consider(MUSIC,1,false));
        assertTrue(choice.excluded());
    }

    @Test public void visibleMusicWinsOverUnrelatedBackgroundVideo() {
        PlayerChoice choice=new PlayerChoice(EXCLUDED,"",true);
        assertTrue(choice.consider(VIDEO,3,false));
        assertTrue(choice.consider(MUSIC,1,true));
        assertFalse(choice.excluded());
    }

    @Test public void ambiguousViewTitleKeepsTheNativeCard() {
        PlayerChoice choice=new PlayerChoice(EXCLUDED,"",true);
        assertTrue(choice.consider(MUSIC,3,true));
        assertFalse(choice.consider(VIDEO,1,true));
        assertTrue(choice.excluded());
    }

    @Test public void sceneRespectsExcludedSessionEvenIfCardOwnerIsDifferent() {
        PlayerChoice choice=new PlayerChoice(EXCLUDED,MUSIC,false);
        assertTrue(choice.accepts(VIDEO));
        assertTrue(choice.consider(VIDEO,3,true));
        assertTrue(choice.excluded());
    }

    @Test public void clearingExclusionRestoresSamePlayer() {
        for (boolean view:new boolean[]{true,false}) {
            PlayerChoice choice=new PlayerChoice(Set.of(),VIDEO,view);
            assertTrue(choice.accepts(VIDEO));
            assertTrue(choice.consider(VIDEO,3,true));
            assertFalse(choice.excluded());
        }
    }
}
