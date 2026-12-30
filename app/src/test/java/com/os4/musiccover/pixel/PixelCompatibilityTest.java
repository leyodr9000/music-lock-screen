package com.os4.musiccover.pixel;

import org.junit.Test;
import static org.junit.Assert.*;

public class PixelCompatibilityTest {
    @Test public void languageSelectionRespectsOverrideAndOrderedSystemLocales() {
        assertSame(LockText.EN,LockText.choose("en","zh-CN"));
        assertSame(LockText.ZH,LockText.choose("zh-CN","en-US"));
        assertSame(LockText.EN,LockText.choose("","fr-CA,en-GB,zh"));
        assertSame(LockText.ZH,LockText.choose("","zh-Hans-CN,en-US"));
        assertSame(LockText.EN,LockText.choose("","en-AU"));
        assertSame(LockText.ZH,LockText.choose("",""));
    }

    @Test public void localizedPillsHandleCountsAndKeepTrackMetadata() {
        assertEquals("Notifications",LockText.EN.count(0));
        assertEquals("1 notification",LockText.EN.count(1));
        assertEquals("2 notifications",LockText.EN.count(2));
        assertEquals("99+ notifications",LockText.EN.count(100));
        assertEquals("99+ 条通知",LockText.ZH.count(123));
        assertTrue(LockText.EN.player("歌曲","Artist",true).contains("歌曲, Artist"));
        assertEquals("Collapse notifications",LockText.EN.notificationAction(true,2));
        assertEquals("Show 1 notification",LockText.EN.notificationAction(false,1));
    }

    @Test public void reportsCanSwitchLanguageWithoutLosingSamples() {
        RelockTrace trace=new RelockTrace(0);
        assertTrue(trace.snapshot(true).contains("No wake recorded"));
        trace.begin(0,sample(0,0,"lock","shown",false));
        trace.observe(600,sample(3,3,"lock","no-carousel",false));
        trace.observe(1600,sample(7,7,"lock","no-carousel",false));
        String english=trace.snapshot(true);
        assertTrue(english.contains("Local analysis #1"));
        assertTrue(english.contains("media carousel"));
        assertTrue(trace.snapshot().contains("轮播"));
        assertTrue(english.contains("sample#1"));
        assertEquals(english,trace.snapshot(true));
    }

    @Test public void android16UsesView17AutoAnd18RequiresScene() {
        assertSame(PixelPlatform.VIEW_ONLY,PixelPlatform.forSdk(36));
        assertSame(PixelPlatform.AUTO,PixelPlatform.forSdk(37));
        assertSame(PixelPlatform.UNSUPPORTED,PixelPlatform.forSdk(35));
        assertSame(PixelPlatform.SCENE_ONLY,PixelPlatform.forSdk(38));
        assertSame(PixelPlatform.UNSUPPORTED,PixelPlatform.forSdk(39));
        assertThrows(ClassNotFoundException.class,() -> PixelPlatform.forSdk(38).viewRoot(viewLoader(ShadeRoot.class,true)));
    }

    private static final class ShadeRoot {
        protected void onAttachedToWindow() {}
    }

    private static ClassLoader viewLoader(Class<?> root,boolean carousel) {
        return new ClassLoader(null) {
            @Override public Class<?> loadClass(String name) throws ClassNotFoundException {
                return switch (name) {
                    case "com.android.systemui.shade.NotificationShadeWindowView" -> root;
                    case "com.android.systemui.statusbar.notification.stack.MediaContainerView" -> Object.class;
                    case "com.android.systemui.media.controls.ui.view.MediaScrollView" -> {
                        if (!carousel) throw new ClassNotFoundException(name);
                        yield Object.class;
                    }
                    default -> throw new ClassNotFoundException(name);
                };
            }
        };
    }

    @Test public void pixel16RequiresTheViewCarouselAndAttachCallback() throws Exception {
        PixelPlatform platform=PixelPlatform.forSdk(36);
        assertSame(ShadeRoot.class,platform.viewRoot(viewLoader(ShadeRoot.class,true)));
        assertThrows(ClassNotFoundException.class,() -> platform.viewRoot(viewLoader(ShadeRoot.class,false)));
        assertThrows(NoSuchMethodException.class,() -> platform.viewRoot(viewLoader(Object.class,true)));
    }

    @Test public void pixelOs17ViewFallbackDoesNotRequireAndroid16ClassNames() throws Exception {
        assertSame(ShadeRoot.class,PixelPlatform.forSdk(37).viewRoot(viewLoader(ShadeRoot.class,false)));
    }

    @Test public void onlyRightMiniControlTogglesPlayback() {
        for (float dp:new float[]{1f,2.75f,3.25f}) {
            assertFalse(DockGeometry.playButton(29*dp,29*dp,220*dp,58*dp,dp));
            assertFalse(DockGeometry.playButton(110*dp,29*dp,220*dp,58*dp,dp));
            assertTrue(DockGeometry.playButton(192*dp,29*dp,220*dp,58*dp,dp));
            assertFalse(DockGeometry.playButton(167*dp,29*dp,220*dp,58*dp,dp));
        }
    }

    @Test public void notificationPlayerEasesIntoItsStopBeforeRowsAppear() {
        assertEquals(.60f,ShadeMotion.cardTravel(.30f),.001f);
        assertEquals(ShadeMotion.cardTravel(.65f),ShadeMotion.cardTravel(.65001f),.0001f);
        assertEquals(0f,ShadeMotion.rowsAlpha(.74f),0);
        assertEquals(0f,ShadeMotion.cardTravel(.85f),0);
        assertTrue(ShadeMotion.cardTravel(.84f)<.001f);
    }

    @Test public void compactHandoffNeverVisitsTheStockNotificationLayout() {
        for (int i=0;i<=100;i++) {
            float t=i/100f;
            assertEquals(1,ShadeMotion.dockProgress(true,t),0);
            assertEquals(t,ShadeMotion.dockProgress(false,t),0);
            assertTrue(ShadeMotion.playerAlpha(t+.01f)>=ShadeMotion.playerAlpha(t));
            assertTrue(ShadeMotion.capsuleAlpha(t+.01f)<=ShadeMotion.capsuleAlpha(t));
        }
        assertEquals(0,ShadeMotion.playerAlpha(0),0);
        assertEquals(1,ShadeMotion.capsuleAlpha(0),0);
        assertEquals(1,ShadeMotion.playerAlpha(1),0);
        assertEquals(0,ShadeMotion.capsuleAlpha(1),0);
    }

    @Test public void credentialWashIsBoundedAndNeverBrightens() {
        assertEquals(1f,ShadeMotion.exitWash(35),0);
        assertEquals(0f,ShadeMotion.exitWash(185),0);
        for (int i=0;i<240;i++) assertTrue(ShadeMotion.exitWash(i+1)<=ShadeMotion.exitWash(i));
    }

    @Test public void rowsWaitForPlayerAndCanReverseWithoutOverlapping() {
        assertEquals(1f,ShadeMotion.cardTravel(0),0);
        assertEquals(0f,ShadeMotion.cardTravel(1),0);
        assertEquals(0f,ShadeMotion.rowsAlpha(0),0);
        assertEquals(1f,ShadeMotion.rowsAlpha(1),0);
        for (int i=0;i<=100;i++) {
            float t=i/100f;
            if (ShadeMotion.rowsAlpha(t)>.01f) assertTrue(ShadeMotion.cardTravel(t)<.05f);
            assertTrue(ShadeMotion.cardTravel(t+.01f)<=ShadeMotion.cardTravel(t));
            assertTrue(ShadeMotion.rowsAlpha(t+.01f)>=ShadeMotion.rowsAlpha(t));
        }
    }

    @Test public void shortcutsKeepAlbumPaletteUntilCollapseOrShadeHandoff() {
        assertTrue(DockColors.tintShortcuts(true,true,0f));
        assertTrue(DockColors.tintShortcuts(true,true,.12f));
        assertFalse(DockColors.tintShortcuts(true,true,.24f));
        assertFalse(DockColors.tintShortcuts(false,true,0f));
        assertFalse(DockColors.tintShortcuts(true,false,0f));
    }

    @Test public void explicitSelectionLeavesLyricsOrMiniEvenForCurrentStyle() {
        assertTrue(DockGeometry.showCover(1,0,1,2));
        assertTrue(DockGeometry.showCover(0,0,2,3));
        assertTrue(DockGeometry.showCover(2,1,2,2));
        assertFalse(DockGeometry.showCover(0,0,3,3));
        assertFalse(DockGeometry.showCover(0,2,3,4));
        assertFalse(DockGeometry.showCover(-1,0,0,3));
    }

    private static final class Legacy {
        private boolean mPrimaryBouncerShowing;
    }
    private static final class Monitor {
        private boolean mPrimaryBouncerIsOrWillBeShowing, mPrimaryBouncerFullyShown;
    }
    private static final class Stock {
        private Monitor mKeyguardUpdateMonitor;
    }

    @Test public void pixelOsUsesDirectFlag() throws Exception {
        Legacy legacy=new Legacy();
        BouncerState state=BouncerState.resolve(Legacy.class);
        assertFalse(state.active(legacy));
        legacy.mPrimaryBouncerShowing=true;
        assertTrue(state.active(legacy));
    }

    @Test public void pixelHidesWhileEnteringAndLeavingPin() throws Exception {
        Stock owner=new Stock();
        BouncerState state=BouncerState.resolve(Stock.class);
        assertTrue(state.active(null));
        assertTrue(state.active(owner));
        Monitor m=owner.mKeyguardUpdateMonitor=new Monitor();
        assertFalse(state.active(owner));
        m.mPrimaryBouncerIsOrWillBeShowing=true;
        assertTrue(state.active(owner));
        m.mPrimaryBouncerFullyShown=true;
        m.mPrimaryBouncerIsOrWillBeShowing=false;
        assertTrue(state.active(owner));
        m.mPrimaryBouncerFullyShown=false;
        assertFalse(state.active(owner));
    }

    @Test(expected=NoSuchFieldException.class)
    public void unknownControllerDoesNotInstall() throws Exception {
        BouncerState.resolve(Object.class);
    }

    @Test public void reserveSpaceBelowMediaAndAboveFingerprint() {
        SceneLayout band=new SceneLayout();
        assertTrue(band.place(2400,3,620,1120,1800));
        assertEquals(1120+36,band.top);
        assertTrue(band.bottom<=1770);
    }

    @Test public void neverAssumeSpaceAboveLowPlayerIsVacant() {
        SceneLayout band=new SceneLayout();
        assertFalse(band.place(2400,3,1340,1740,1800));
        assertEquals(0,band.bottom-band.top);
    }

    @Test public void reserveUnlockAreaWithoutNativeIcon() {
        SceneLayout band=new SceneLayout();
        assertTrue(band.place(2600,3,630,1130,0));
        assertTrue(band.bottom<=2002);
    }

    @Test public void rejectClippedOrOverlappingLayouts() {
        SceneLayout band=new SceneLayout();
        assertFalse(band.place(2200,3,540,610,1690));
        assertFalse(band.place(2200,3,640,1120,1310));
        assertFalse(band.place(2200,3,-10,660,1800));
    }

    @Test public void exactTokenWinsEvenWhenTwoPlayersShareATitle() {
        SceneSelection match=new SceneSelection("new","netease","track");
        match.consider(0,"stale","netease","track");
        match.consider(1,"other","spotify","track");
        match.consider(2,"new","netease","track");
        assertEquals(2,match.selected());
        assertFalse(match.fallback());
    }

    @Test public void sessionRestartUsesOnlyMatchingAppAndTrack() {
        SceneSelection match=new SceneSelection("old","netease","track");
        match.consider(0,"a","spotify","track");
        match.consider(1,"b","netease","another");
        assertEquals(-1,match.selected());
        match.consider(2,"c","netease","track");
        assertEquals(2,match.selected());
        assertTrue(match.fallback());
    }

    @Test public void ambiguousAndMissingLabelsFailClosed() {
        SceneSelection match=new SceneSelection(null,"netease","track");
        match.consider(0,"one","netease","track");
        match.consider(1,"two","netease","track");
        assertEquals(-1,match.selected());
        SceneSelection empty=new SceneSelection(null,"","track");
        empty.consider(0,"one","spotify","track");
        assertEquals(-1,empty.selected());
    }

    @Test public void invalidIndexDuringRemovalUsesOnlyAnUnambiguousCard() {
        assertEquals(0,SceneSelection.page(1,1,-1));
        assertEquals(1,SceneSelection.page(-1,2,1));
        assertEquals(-1,SceneSelection.page(-1,2,-1));
        assertEquals(-1,SceneSelection.page(0,0,-1));
        assertEquals(0,SceneSelection.page(0,2,1));
    }

    @Test public void reportOnlyKeepsRecentTransitions() {
        PixelReport r=new PixelReport();
        assertTrue(r.snapshot().isEmpty());
        assertNotNull(r.add(10,"session",1,0,1,false,false));
        assertNull(r.add(15,"session",1,0,1,false,false));
        assertNotNull(r.add(20,"session",1,0,1,true,false));
        assertTrue(r.snapshot().contains("+10ms session"));
        for (int i=0;i<256;i++) r.add(100+i,"shown",2,i%2,2,true,true);
        String dump=r.snapshot();
        assertEquals(256,dump.split("\n").length);
        assertFalse(dump.contains("ms session"));
        assertTrue(dump.startsWith("+90ms shown"));
        assertTrue(dump.contains("+345ms shown"));
    }

    private enum Location { LOCKSCREEN, QS, SHADE, COMMUNAL_HUB }
    private static final class Behavior {}
    private static void Media(Behavior key, int modifier, Location location) {}
    private static void Media(String scope, Behavior key, int modifier, Location location) {}
    private static void Media(Behavior key, Behavior duplicate, Location location) {}

    @Test public void detectBothMediaOverloadsByType() throws Exception {
        Behavior key=new Behavior();
        SceneRoute first=SceneRoute.resolve(getClass().getDeclaredMethod("Media",Behavior.class,
                int.class,Location.class),Behavior.class,Location.class);
        SceneRoute second=SceneRoute.resolve(getClass().getDeclaredMethod("Media",String.class,
                Behavior.class,int.class,Location.class),Behavior.class,Location.class);
        assertEquals(0,first.behaviorIndex);
        assertEquals(1,second.behaviorIndex);
        assertTrue(first.lockscreen(java.util.List.of(key,1,Location.LOCKSCREEN)));
        assertTrue(second.lockscreen(java.util.List.of("scope",key,1,Location.LOCKSCREEN)));
    }

    @Test public void excludeOtherScenesAndUnknownLocations() throws Exception {
        SceneRoute route=SceneRoute.resolve(getClass().getDeclaredMethod("Media",Behavior.class,
                int.class,Location.class),Behavior.class,Location.class);
        for (Object other:new Object[]{Location.QS,Location.SHADE,Location.COMMUNAL_HUB,null,"LOCKSCREEN"})
            assertFalse(route.lockscreen(java.util.Arrays.asList(new Behavior(),1,other)));
    }

    @Test public void ignoreAmbiguousMediaSignature() throws Exception {
        assertNull(SceneRoute.resolve(getClass().getDeclaredMethod("Media",Behavior.class,
                Behavior.class,Location.class),Behavior.class,Location.class));
    }

    private static RelockTrace.Sample sample(int draws,int frames,String scene,String reason,boolean closed) {
        return new RelockTrace.Sample(1,true,"yes",scene,true,closed,true,draws,frames,
                reason,reason.startsWith("bar-") ? reason : "pass",!closed,
                "shown".equals(reason),true,"matched=41");
    }

    private static String wake(RelockTrace.Sample a,RelockTrace.Sample b) {
        RelockTrace trace=new RelockTrace(0);
        trace.end(10,true);
        trace.end(20,false);
        trace.begin(100,sample(0,0,"other","bar-state-0",false));
        trace.observe(550,a);
        trace.observe(1750,b);
        trace.end(2200,true);
        trace.observe(3850,sample(30,30,"other","shown",false));
        return trace.snapshot();
    }

    @Test public void relockSeparatesGatesFromTheRealScene() {
        RelockTrace.Sample blocked=sample(10,10,"lock","bar-state-0",false);
        String report=wake(blocked,blocked);
        assertTrue(report.contains("拦截：bar-state-0"));
        assertTrue(report.contains("afterUnlock=true"));
        assertFalse(report.contains("+3850ms"));
        RelockTrace.Sample overlay=sample(10,10,"overlay","bar-state-0",false);
        assertFalse(wake(overlay,overlay).contains("拦截："));
        assertTrue(wake(blocked,overlay).contains("暂时无法确认"));
    }

    @Test public void attachedClosedHostIsDifferentFromMissingFrames() {
        RelockTrace.Sample closed=sample(2,0,"lock","shown",true);
        assertTrue(wake(closed,closed).contains("监听均已关闭"));
        RelockTrace.Sample idle=sample(2,0,"lock","shown",false);
        assertTrue(wake(idle,idle).contains("无法确定原因"));
        assertTrue(wake(idle,sample(10,0,"lock","shown",false)).contains("回调计数没有增加"));
    }

    @Test public void doNotClaimPhysicalVisibilityOrInferFromCounters() {
        RelockTrace.Sample shown=sample(2,2,"lock","shown",false);
        assertTrue(wake(shown,shown).contains("截图核对"));
        RelockTrace.Sample collapsed=sample(3,3,"lock","collapsed",false);
        assertTrue(wake(collapsed,collapsed).contains("收起状态"));
        RelockTrace.Sample missing=sample(3,3,"lock","no-carousel",false);
        assertTrue(wake(missing,missing).contains("未获取到"));
        assertTrue(wake(missing,missing).contains("matched=41"));
    }

    @Test public void shortOrUnlockedWakeDoesNotCarryOverVerdict() {
        RelockTrace trace=new RelockTrace(0);
        RelockTrace.Sample s=sample(4,4,"lock","bar-state-0",false);
        trace.begin(0,s);
        trace.observe(450,s);
        trace.observe(490,s);
        trace.end(500,true);
        assertTrue(trace.snapshot().contains("没有两次"));
        RelockTrace.Sample unlocked=new RelockTrace.Sample(1,true,"no","lock",true,false,true,
                6,6,"bar-state-0","bar-state-0",true,false,false,"");
        trace.begin(600,s);
        trace.observe(1100,unlocked);
        trace.observe(2200,unlocked);
        assertTrue(trace.snapshot().contains("未同时确认"));
        trace.begin(2400,s);
        assertTrue(trace.snapshot().contains("没有两次"));
        assertFalse(trace.snapshot().contains("未同时确认"));
    }

    @Test public void traceAndTransitionsShareTimeAndAreBounded() {
        PixelReport report=new PixelReport(10);
        report.add(65,"shown",1,0,1,true,false);
        RelockTrace trace=new RelockTrace(10);
        for (int i=0;i<110;i++) trace.log(10+i/2,"early");
        trace.log(65,"last");
        assertTrue(report.snapshot().startsWith("+55ms "));
        assertTrue(trace.snapshot().endsWith("+55ms last"));
        assertEquals(97,trace.snapshot().split("\n").length);
    }

    @Test public void carriedFadeRequiresAnIdleLockOnEveryFrame() {
        SceneFade fade=new SceneFade();
        assertEquals("fading-away",fade.block(true,false,true,"lock"));
        fade.wake(true,true);
        assertNull(fade.block(true,false,true,"lock"));
        for (String scene:new String[]{"overlay","other","transition","unavailable",null}) {
            assertEquals("fading-away",fade.block(true,false,true,scene));
        }
        assertNull(fade.block(true,false,true,"lock"));
        fade.clear();
        assertEquals("fading-away",fade.block(true,false,true,"lock"));
    }

    @Test public void neverReuseWakeForANewUnlockOrAnotherFade() {
        SceneFade fade=new SceneFade();
        fade.wake(false,true);
        assertEquals("fading-away",fade.block(true,false,true,"lock"));
        fade.wake(true,false);
        assertEquals("fading-away",fade.block(true,false,true,"lock"));
        fade.wake(true,true);
        assertEquals("going-away",fade.block(true,true,true,"lock"));
        assertFalse(fade.carried());
        fade.wake(true,true);
        assertEquals("not-showing",fade.block(false,false,true,"lock"));
        assertFalse(fade.carried());
        fade.wake(true,true);
        assertNull(fade.block(true,false,false,"lock"));
        assertEquals("fading-away",fade.block(true,false,true,"lock"));
    }

    @Test public void pixel10ReportKeepsFirstWakeAfterFastSecondUnlock() {
        RelockTrace trace=new RelockTrace(0);
        trace.begin(21154,fadeSample(951,953));
        trace.observe(21605,fadeSample(1005,1007));
        trace.observe(22805,fadeSample(1149,1151));
        trace.observe(24905,fadeSample(1319,1321));
        trace.end(48278,false);
        trace.begin(48892,sample(2473,2481,"transition","dreaming",false));
        trace.observe(49344,fadeSample(2527,2535));
        trace.observe(50543,new RelockTrace.Sample(1,true,"no","other",true,false,false,
                2615,2626,"bar-state-0","bar-state-0",true,false,false,""));
        assertTrue(trace.snapshot().startsWith("最近稳定锁屏 #1"));
        assertTrue(trace.snapshot().contains("淡出标记仍在拦截封面"));
        assertTrue(trace.snapshot().contains("本地分析 #2"));
        assertTrue(trace.snapshot().contains("未同时确认"));
    }

    private static RelockTrace.Sample fadeSample(int draw,int pre) {
        return new RelockTrace.Sample(1,true,"yes","lock",true,false,true,draw,pre,
                "fading-away","fading-away",true,false,false,"fading=true");
    }

    @Test public void pixel10VideoReservesTheEntireSensor() {
        SceneLayout layout=new SceneLayout();
        for (int scale:new int[]{1,2,3}) {
            float dp=1.35f*scale;
            int h=1280*scale,start=333*scale,end=570*scale,sensor=885*scale;
            assertTrue(layout.dock(h,dp,start,end,sensor,990*scale));
            assertEquals(start,layout.top);
            assertTrue(layout.bottom<=sensor-9*dp);
            assertTrue(layout.bottom-layout.top>200*dp);
            assertTrue(end+layout.travel<=sensor-9*dp);
            assertTrue(end+layout.travel<=h-95*dp);
            float factor=SceneLayout.switchScale(576*scale,dp,235*scale);
            assertTrue((60+73*factor)*dp<235*scale);
            assertEquals(start,SceneLayout.origin(start+layout.travel,start,layout.travel));
            assertEquals(start,SceneLayout.origin(start,start,layout.travel));
        }
    }

    @Test public void sceneWashOnlySpansTheLockSideOfAnUnlock() {
        assertTrue(SceneFade.keepWash("going-away",true,0));
        assertTrue(SceneFade.keepWash("fading-away",true,465));
        assertFalse(SceneFade.keepWash("fading-away",true,600));
        assertTrue(SceneFade.keepWash("bouncer-guard",true,1200));
        assertFalse(SceneFade.keepWash("bouncer",false,1));
        assertFalse(SceneFade.keepWash("bar-state-0",true,551));
        assertFalse(SceneFade.keepWash("shade",true,10));
        assertFalse(SceneFade.keepWash("shown",true,120));
    }

    @Test public void sceneClockLookupExcludesUnrelatedClocks() {
        assertTrue(DockColors.sceneFace("com.android.systemui.shared.clocks.view.FlexClockViewGroup"));
        assertTrue(DockColors.sceneFace("com.android.systemui.customization.clocks.view.DigitalClockTextView"));
        assertFalse(DockColors.sceneFace("com.android.systemui.statusbar.policy.Clock"));
        assertFalse(DockColors.sceneFace("android.widget.TextClock"));
    }

    @Test public void pixelSevenProLeavesSpaceForThePillAndTransportRow() {
        SceneLayout layout=new SceneLayout();
        assertTrue(layout.dock(3120,3.5f,606,1222,2239,2481));
        assertEquals(1588,606+layout.travel);
        assertEquals(1588-42,layout.bottom); // 12 dp gap before the docked card
        assertTrue(layout.bottom<2239);
        assertTrue(1222+layout.travel<=2810);
        assertTrue(layout.dock(2856,3f,744,1272,1975,2209));
        assertEquals(673,layout.travel);
    }

    @Test public void pixelNineXlUsesSpaceAboveSensorAndLiftsOnlyOccupiedSlots() {
        SceneLayout layout=new SceneLayout();
        assertTrue(layout.dock(2992,3f,739,1267,2118,2348));
        assertEquals(2088,1267+layout.travel);
        assertEquals(1524,layout.bottom);
        for (int i=1;i<=100;i++) assertEquals(layout.travel,SceneLayout.playerShift(2992,layout.travel,i/100f,true));
        assertEquals(544,SceneLayout.lift(739,528,1283,3f,0,0));
        assertEquals(0,SceneLayout.lift(739,528,739,3f,0,0));
        assertEquals(0,SceneLayout.lift(739,528,1283,3f,0,1));
        assertEquals(0,SceneLayout.lift(739,528,1283,3f,1,0));
        assertTrue(layout.dock(2992,3f,739,1267,1800,2040));
        assertTrue(739+layout.travel>=2070);
    }

    @Test public void composeWakeWaitIsBoundedAndCannotRestartDuringAnAnimation() {
        SceneLayout.FirstFrame first=new SceneLayout.FirstFrame();
        assertTrue(first.waitForLayer(100,true,false));
        assertTrue(first.waitForLayer(117,true,true));
        assertFalse(first.waitForLayer(134,true,true));
        first.arm();
        assertTrue(first.waitForLayer(200,true,true));
        assertFalse(first.waitForLayer(250,true,true));
        first.arm();
        assertFalse(first.waitForLayer(300,false,true));
        assertFalse(first.waitForLayer(301,true,true));
    }

    @Test public void compactSceneParksOnlyThePlayerAndRestoresItsAnchor() {
        assertEquals(0,SceneLayout.playerShift(3120,1562,0,false));
        assertEquals(3120,SceneLayout.playerShift(3120,1562,0,true));
        assertEquals(606,SceneLayout.origin(3726,606,3120));
        assertEquals(606,SceneLayout.origin(606,606,3120));
        assertEquals(1562,SceneLayout.playerShift(3120,1562,1,true));
        assertEquals(0,SceneLayout.playerShift(3120,0,1,true));
    }

    @Test public void rejectUnsafeDockAndClearPreviousTravel() {
        SceneLayout layout=new SceneLayout();
        assertTrue(layout.dock(1280,1.35f,333,570,885,990));
        assertFalse(layout.dock(1280,1.35f,333,570,651,1060));
        assertEquals(0,layout.travel);
        assertFalse(layout.dock(1280,1.35f,333,570,0,0));
        assertTrue(layout.place(1280,1.35f,333,570,885));
        assertTrue(layout.bottom<885);
        assertEquals(0,layout.travel);
    }

    @Test public void diagnosticsCheckRealCardMotionAndClips() {
        assertEquals("shift-confirmed",SceneLayout.check(570,570,333,903,237,237));
        assertEquals("shift-mismatch",SceneLayout.check(570,570,333,333,237,237));
        assertEquals("card-clipped",SceneLayout.check(570,570,333,903,237,45));
        assertEquals("no-visible-card",SceneLayout.check(570,570,333,903,237,0));
        assertEquals("shift-pending",SceneLayout.check(570,0,333,333,237,237));
        assertEquals("native-position",SceneLayout.check(0,0,333,333,237,237));
    }

    @Test public void latestLayoutsComeBeforeSamplesAndStayBounded() {
        RelockTrace trace=new RelockTrace(0);
        trace.begin(100,fadeSample(1,1));
        for (int i=1;i<=27;i++) trace.layout(100+i,"toggle"+i);
        String text=trace.snapshot();
        assertFalse(text.contains("toggle3"));
        assertTrue(text.contains("toggle4"));
        assertTrue(text.indexOf("toggle8")<text.indexOf("toggle4"));
        assertTrue(text.indexOf("toggle4")<text.indexOf("wake#1"));
    }

    @Test public void clockPluginsDoNotMatchWeatherCardsOrOtherImageStacks() {
        assertTrue(DockColors.pluginFace("com.android.systemui.clocks.weather.view.WeatherClockSmallViewGroup"));
        assertTrue(DockColors.pluginFace("com.android.systemui.clocks.numoverlap.view.NumberOverlapSmallClockViewGroup"));
        assertTrue(DockColors.pluginFace("com.android.systemui.clocks.view.CustomDigitalTextView"));
        assertFalse(DockColors.pluginFace("com.android.systemui.clocks.weather.view.WeatherChildView"));
        assertFalse(DockColors.pluginFace("com.android.systemui.statusbar.ClockViewGroup"));
        assertTrue(DockColors.dial(2,371,371,199,2670));
        assertFalse(DockColors.dial(2,371,371,2016,2670));
        assertFalse(DockColors.dial(2,777,371,199,2670));
        assertFalse(DockColors.dial(10,371,371,199,2670));
    }

    @Test public void alignToVisibleLockscreenActionsOnly() {
        assertEquals(2488f,DockGeometry.center(2670,2488,2488,2479),0);
        assertEquals(2489f,DockGeometry.center(2670,2488,2490,2479),0);
        assertEquals(2488f,DockGeometry.center(2670,0,2488,2479),0);
        assertEquals(2479f,DockGeometry.center(2670,-1,0,2479),0);
    }

    @Test public void lockedShadeKeepsRowOnlyWhileSameLayoutIsSettling() {
        DockGeometry.ShortcutRow row=new DockGeometry.ShortcutRow();
        assertEquals(2479f,row.resolve(1200,2670,-1,-1,2479,1),0);
        assertEquals(2488f,row.resolve(1200,2670,2488,2488,2479,10),0);
        assertEquals(2488f,row.resolve(1200,2670,-1,-1,2479,451),0);
        assertEquals(2491f,row.resolve(1200,2670,-1,2491,2479,455),0);
        assertEquals(2479f,row.resolve(1200,2670,-1,-1,2479,955),0);
        assertEquals(2488f,row.resolve(1200,2670,2488,2488,2479,970),0);
        assertEquals(1200f,row.resolve(2670,1300,-1,-1,1200,971),0);
        row.resume(972);
        assertEquals(2479f,row.resolve(1200,2670,-1,-1,2479,972),0);
    }

    @Test public void tintTimeoutStartsAtLockReturnAndNeverCoversUnlock() {
        ShadeMotion.TintHandoff tint=new ShadeMotion.TintHandoff();
        assertTrue(tint.keep(true,false,1));
        assertTrue(tint.keep(false,true,60000));
        assertTrue(tint.keep(false,true,60042));
        assertFalse(tint.keep(false,false,60048));
        assertFalse(tint.keep(false,true,60200));
        tint.reset();
        assertTrue(tint.keep(false,true,61000));
        assertFalse(tint.keep(false,true,61200));
    }

    @Test public void longShadeVisitStartsFreshGracePeriodOnReturn() {
        DockGeometry.ShortcutRow row=new DockGeometry.ShortcutRow();
        row.resolve(1200,2670,2488,2488,2479,1);
        row.resume(60000);
        assertEquals(2488f,row.resolve(1200,2670,-1,-1,2479,60042),0);
        assertEquals(2479f,row.resolve(1200,2670,-1,-1,2479,60500),0);
        row.resume(70000);
        assertEquals(2479f,row.resolve(1200,2670,-1,-1,2479,70001),0);
    }

    @Test public void preferLargerSquareCropWithoutAcceptingOversizedBitmaps() {
        assertTrue(DockGeometry.upgrade(128,1000,1024));
        assertFalse(DockGeometry.upgrade(512,1000,300));
        assertFalse(DockGeometry.upgrade(512,512,512));
        assertFalse(DockGeometry.upgrade(512,8192,8192));
    }

    @Test public void appleCannotBorrowAnotherProvidersSongEvenWhenLabelsMatch() {
        String apple="com.apple.android.music";
        assertFalse(com.os4.musiccover.lyrics.LyriconSource.acceptsPlayer(apple,"com.netease.cloudmusic"));
        assertFalse(com.os4.musiccover.lyrics.LyriconSource.acceptsPlayer(apple,null));
        assertTrue(com.os4.musiccover.lyrics.LyriconSource.acceptsPlayer(apple,apple));
    }

    @Test public void miniGestureStartsOnlyInsidePaintedCapsule() {
        assertTrue(DockGeometry.pillHit(110,29,220,58,1));
        assertTrue(DockGeometry.pillHit(12,29,220,58,1));
        assertFalse(DockGeometry.pillHit(2,4,220,58,1));
        assertFalse(DockGeometry.pillHit(220,57,220,58,1));
        assertFalse(DockGeometry.pillHit(100,-2,220,58,1));
        assertFalse(DockGeometry.pillHit(230,29,220,58,1));
    }
}
