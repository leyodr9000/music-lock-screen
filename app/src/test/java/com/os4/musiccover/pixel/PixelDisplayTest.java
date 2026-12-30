package com.os4.musiccover.pixel;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import static org.junit.Assert.*;

/**
 * Physical display sizes and resolutions from Google Pixel Help, 7158570 and 13555146.
 * Density, gesture insets and sensor positions are synthetic. They are not device constants.
 */
@RunWith(Parameterized.class)
public class PixelDisplayTest {
    @Parameterized.Parameters(name="{0} {1}in {2}x{3}")
    public static Object[][] screens() {
        return new Object[][]{
            {"6",6.4,1080,2400}, {"6 Pro",6.7,1440,3120}, {"6a",6.134,1080,2400},
            {"7",6.3,1080,2400}, {"7 Pro",6.7,1440,3120}, {"7a",6.1,1080,2400},
            {"Fold outer",5.8,1080,2092}, {"Fold inner",7.6,2208,1840},
            {"Tablet",10.95,2560,1600},
            {"8",6.2,1080,2400}, {"8 Pro",6.7,1344,2992}, {"8a",6.1,1080,2400},
            {"9",6.3,1080,2424}, {"9 Pro",6.3,1280,2856}, {"9 Pro XL",6.8,1344,2992},
            {"9 Pro Fold outer",6.3,1080,2424}, {"9 Pro Fold inner",8.0,2076,2152},
            {"9a",6.3,1080,2424},
            {"10",6.3,1080,2424}, {"10 Pro",6.3,1280,2856}, {"10 Pro XL",6.8,1344,2992},
            {"10 Pro Fold outer",6.4,1080,2364}, {"10 Pro Fold inner",8.0,2076,2152},
            {"10a",6.3,1080,2424},
            {"11",6.3,1080,2424}, {"11 Pro",6.3,1280,2856}, {"11 Pro XL",6.8,1344,2992},
            {"11 Pro Fold outer",6.5,1080,2342}, {"11 Pro Fold inner",8.0,2076,2152}
        };
    }

    private final int width,height;
    private final boolean wide;
    private final float density;
    public PixelDisplayTest(String name,double inches,int width,int height) {
        this.width=width;
        this.height=height;
        wide=inches>=7;
        density=(float)(Math.hypot(width,height)/inches/160);
    }

    @Test public void mediaColumnFollowsActualCardAcrossRotationAndFolding() {
        CoverWindow c=new CoverWindow();
        assertTrue(CoverWindow.supported(width,height,density));
        assertEquals(wide,CoverWindow.supported(Math.max(width,height),Math.min(width,height),density));
        int left=width/2+12,right=width-12;
        c.column(width,left,right,density);
        if (wide) {
            assertEquals(left,c.columnLeft);
            assertFalse(c.hit(width*.25f));
            assertTrue(c.hit(width*.75f));
            c.column(width,12,width/2-12,density);
            assertTrue(c.hit(width*.25f));
            assertFalse(c.hit(width*.75f));
        }
        c.column(width,18,width-18,density);
        assertEquals(0,c.columnLeft);
        assertEquals(width,c.columnWidth);
        assertTrue(c.hit(width*.5f));
    }

    @Test public void manualTravelIsContinuousAcrossSensorPositions() {
        float dp=Math.min(density,height/850f);
        int base=Math.round(height*.26f), card=Math.round(176*dp);
        int limit=height-Math.round(104*dp);
        for (float ratio:new float[]{.68f,.74f,.83f}) {
            int fp=Math.round(height*ratio);
            com.os4.musiccover.PlayerPlacement p=new com.os4.musiccover.PlayerPlacement();
            p.measure(width,height,dp,base,card,base,fp,fp+Math.round(76*dp),limit,-1,base,true);
            com.os4.musiccover.PlayerPlacement preview=com.os4.musiccover.PlayerPlacement.decode(p.encode());
            assertNotNull(preview);
            int last=p.top(0);
            assertEquals(limit-card,last);
            for (int margin=1;margin<=Math.ceil(height/dp);margin++) {
                int y=p.top(margin);
                assertTrue(y<=last && last-y<=Math.ceil(dp)+1);
                assertEquals(y,preview.top(margin));
                last=y;
            }
            assertEquals(p.first,last);
        }
    }

    @Test public void viewAndSceneRespectSensorAndSystemInsets() {
        for (float scale:new float[]{.75f,1f}) {
            int h=Math.round(height*scale);
            float dp=density*scale;
            int top=Math.round(h*.22f),bottom=top+Math.round(176*dp);
            assertEquals(-1,SceneLayout.lowerTarget(h,dp,top,bottom,0,0,0));
            if (wide) {
                SceneLayout inline=new SceneLayout();
                assertTrue(inline.place(h,dp,top,bottom,0));
                assertTrue(inline.bottom<=top || inline.top>=bottom);
            }
            for (float fp:new float[]{.68f,.74f,.81f}) {
                int sensorTop=Math.round(h*fp),sensorBottom=sensorTop+Math.round(dp*76);
                for (int bar:new int[]{-1,0,24,32,48}) {
                    int inset=bar<0?-1:Math.round(bar*dp);
                    int target=SceneLayout.lowerTarget(h,dp,top,bottom,sensorTop,sensorBottom,inset);
                    if (bar<0) assertEquals(-1,target);
                    if (target>=0) {
                        assertTrue(target>=sensorBottom+Math.round(dp*6));
                        assertTrue(target+bottom-top<=h-inset);
                    }
                    SceneLayout scene=new SceneLayout();
                    if (!scene.dock(h,dp,top,bottom,sensorTop,sensorBottom)) continue;
                    if (scene.useFreeFooter(h,dp,top,bottom,sensorTop,sensorBottom,inset))
                        assertEquals(target,top+scene.travel);
                    assertTrue(bottom+scene.travel<sensorTop || top+scene.travel>sensorBottom);
                    assertTrue(scene.bottom<=sensorTop);
                    assertTrue(scene.bottom<top+scene.travel);
                }
            }
        }
    }

    @Test public void imageHeightAndPanWorkAtEveryResolution() {
        CoverWindow c=new CoverWindow();
        for (boolean square:new boolean[]{false,true}) {
            c.fit(width,height*.22f,height*.70f,square,1f,.34f);
            float full=c.end-c.start;
            c.fit(width,height*.22f,height*.70f,square,.5f,1);
            assertEquals(full/2,c.end-c.start,.001f);
            assertTrue(c.end<=height*.70f+.001f);
            assertTrue(c.start>=height*.22f-.001f);
        }
    }
}
