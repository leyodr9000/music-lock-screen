package com.os4.musiccover.pixel;

import org.junit.Test;
import java.util.Arrays;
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
    static class Pixel {
        static void Expandable(Object data,Mod mod,Object a,Object b,Object c,Object d,Object e,
                               boolean f,boolean g,Object content,Composer composer,int changed,int defaults) {}
        static void Expandable(long color,Object shape,Mod mod,Object a,Object b,long alpha,Object c,
                               Object d,Object e,Object f,boolean g,boolean h,Object content,Composer composer,
                               int changed,int changed2,int defaults) {}
    }
    @Test public void pixelDefaultModifierOnlyClearsItsOwnBit() {
        var routes=SceneColorRoute.find(Pixel.class,"Expandable",Mod.class,Composer.class);
        assertEquals(2,routes.size());
        for(var route:routes) {
            int n=route.method.getParameterCount();
            Object[] original=new Object[n];
            int mask=route.slot==1 ? 510 : 0x1ffc;
            original[n-1]=mask;
            original[n-2]=0x30000000;
            assertTrue(route.defaultModifier(Arrays.asList(original)));
            Mod wrapped=new Mod();
            Object[] copy=route.replaceModifier(Arrays.asList(original),wrapped);
            assertSame(wrapped,copy[route.slot]);
            assertNull(original[route.slot]);
            assertEquals(mask,original[n-1]);
            assertEquals(route.slot==1 ? 508 : 0x1ff8,copy[n-1]);
            assertEquals(0x30000000,copy[n-2]);
            assertFalse(route.defaultModifier(Arrays.asList(copy)));
        }
    }
    @Test public void changedMaskAloneIsNeverTreatedAsDefault() {
        var route=SceneColorRoute.find(Media.class,"Expandable",Mod.class,Composer.class)
                .stream().filter(r->r.slot==0).findFirst().get();
        var args=Arrays.asList(new Mod(),new Composer(),7);
        assertFalse(route.defaultModifier(args));
        assertEquals(7,route.replaceModifier(args,new Mod())[2]);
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
