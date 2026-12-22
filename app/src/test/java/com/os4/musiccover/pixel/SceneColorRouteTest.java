package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class SceneColorRouteTest {
    static class Mod {}
    static class Model {}
    static class Composer {}
    static class Media {
        static void Card(int position,Model model,Mod mod,Composer composer,int changes,int defaults) {}
        static void CardBackground(Object icon,Mod mod,Composer composer,int changes) {}
        static void CardBackground(Mod first,Mod other,Composer composer) {}
        static void CardBackground(Mod mod,int flag) {}
        static void CardBackground$default(Mod mod,Composer composer,int changes) {}
        static void KeyguardShortcut(Object content,Composer composer,int flags) {}
        static void Expandable(Mod mod,Composer composer,int changes) {}
        static void Expandable(Object data,Mod mod,Composer composer,int changes,int defaults) {}
    }
    @Test public void resolvesMovedModelAndModifierAndRejectsBridges() {
        var parent=SceneColorRoute.find(Media.class,"Card",Model.class,Composer.class);
        assertEquals(1,parent.size());
        assertEquals(1,parent.get(0).slot);
        var child=SceneColorRoute.find(Media.class,"CardBackground",Mod.class,Composer.class);
        assertEquals(1,child.size());
        assertEquals(1,child.get(0).slot);
        assertTrue(SceneColorRoute.find(Media.class,"Card",String.class,Composer.class).isEmpty());
    }
    @Test public void supportsShortcutWithoutModifierAndBothOverloads() {
        assertEquals(1,SceneColorRoute.find(Media.class,"KeyguardShortcut",null,Composer.class).size());
        assertEquals(2,SceneColorRoute.find(Media.class,"Expandable",Mod.class,Composer.class).size());
    }
    @Test public void onlyJointScalingOfSceneLayersIsExempt() {
        assertFalse(FingerprintStyle.customScale(true,.95f,.95f,.95f,.95f));
        assertTrue(FingerprintStyle.customScale(false,.95f,.95f,.95f,.95f));
        assertTrue(FingerprintStyle.customScale(true,.8f,.8f,1f,1f));
        assertTrue(FingerprintStyle.customScale(true,1f,1f,.5f,.5f));
        assertTrue(FingerprintStyle.customScale(true,1f,.5f,1f,.5f));
        assertEquals("alpha",FingerprintStyle.classify(0,255,false,false,true,true));
    }
}
