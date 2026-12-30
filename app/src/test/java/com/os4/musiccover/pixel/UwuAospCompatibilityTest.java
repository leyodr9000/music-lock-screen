package com.os4.musiccover.pixel;

import android.media.session.MediaSession;
import org.junit.Test;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class UwuAospCompatibilityTest {
    static class Vm {}
    static class Style {}
    static class Behavior {}
    static class Mod {}
    static class Scope {}
    static class Shape {}
    static class Composer {}
    static class Fn0 {}
    static class Fn1 {}
    static class ContentScope {}

    static class MediaKtUwu170 {
        // R8 9-param signature (uwu-17.0)
        static void CardCarousel(Vm vm, Style s, Behavior b, Fn0 d, Mod m, Fn0 sq, Fn0 ex, Composer c, int ch) {}
        // Non-R8 10-param signature (uwu-17.0 with $default)
        static void CardCarousel(Vm vm, Style s, Behavior b, Fn0 d, Mod m, Fn0 sq, Fn0 ex, Composer c, int ch, int def) {}
    }

    static class MediaKtUwu172 {
        // R8 12-param signature (uwu-17.2 / Pixel 17)
        static void CardCarousel(Vm vm, Style s, Behavior b, Fn0 d, Mod m, Fn0 sq, Fn0 ex, Fn0 ce, ContentScope cs, Shape sh, Composer c, int ch) {}
        // Non-R8 13-param signature with $default and reordered parameters
        static void CardCarousel(Mod m, Behavior b, Vm vm, Style s, Fn0 d, Fn0 sq, Fn0 ex, Fn0 ce, ContentScope cs, Shape sh, Composer c, int ch1, int ch2, int def) {}
    }

    static class MediaKtInvalid {
        static int CardCarousel(Vm vm, Behavior b, Mod m, Composer c, int ch) { return 0; }
        static void CardCarousel(Vm vm, Behavior b, Mod m, Composer c) {}
        static void CardCarousel(Vm vm, Behavior b, Mod m, Mod m2, Composer c, int ch) {}
        static void CardCarousel(Vm vm, Mod m, Composer c, int ch) {}
    }

    @Test public void carouselMatcherSupportsUwu170And172AndReorderedArities() {
        List<SceneRoute.Carousel> r170 = SceneRoute.Carousel.resolveCarousels(
                MediaKtUwu170.class, Vm.class, Behavior.class, Mod.class, Composer.class);
        assertEquals(2, r170.size());
        for (SceneRoute.Carousel route : r170) {
            assertEquals(0, route.vmIndex);
            assertEquals(2, route.behaviorIndex);
            assertEquals(4, route.modifierIndex);
        }

        List<SceneRoute.Carousel> r172 = SceneRoute.Carousel.resolveCarousels(
                MediaKtUwu172.class, Vm.class, Behavior.class, Mod.class, Composer.class);
        assertEquals(2, r172.size());
        boolean sawReordered = false;
        for (SceneRoute.Carousel route : r172) {
            if (route.method.getParameterCount() == 14) {
                sawReordered = true;
                assertEquals(2, route.vmIndex);
                assertEquals(1, route.behaviorIndex);
                assertEquals(0, route.modifierIndex);
            } else {
                assertEquals(12, route.method.getParameterCount());
                assertEquals(0, route.vmIndex);
                assertEquals(2, route.behaviorIndex);
                assertEquals(4, route.modifierIndex);
            }
        }
        assertTrue(sawReordered);

        assertTrue(SceneRoute.Carousel.resolveCarousels(
                MediaKtInvalid.class, Vm.class, Behavior.class, Mod.class, Composer.class).isEmpty());
    }

    // --- CardAccess fixtures ---
    interface CardModel {
        String getTitle();
        Object getBackground();
    }
    interface SessionModel {
        String getPackageName();
    }
    static class DataModel {
        MediaSession.Token token;
        String packageName;
        Object background;
        DataModel(String packageName) { this.packageName = packageName; }
    }
    static class GetterOnlyDataModel {
        private final MediaSession.Token t = null;
        public MediaSession.Token getToken() { return t; }
    }
    static class BadDataModel {
        String packageName;
    }
    static class StandardSession implements SessionModel {
        DataModel $dataModel;
        final String pkg;
        StandardSession(DataModel d, String pkg) { $dataModel = d; this.pkg = pkg; }
        @Override public String getPackageName() { return pkg; }
    }
    static class RenamedSession implements SessionModel {
        Object wrappedData;
        final String pkg;
        RenamedSession(Object d, String pkg) { wrappedData = d; this.pkg = pkg; }
        @Override public String getPackageName() { return pkg; }
    }
    static class ArbitraryCard implements CardModel {
        String title;
        boolean $isCurrentSession;
        StandardSession $session;
        ArbitraryCard(String title, boolean marked, StandardSession session) {
            this.title = title;
            this.$isCurrentSession = marked;
            this.$session = session;
        }
        @Override public String getTitle() { return "getter:" + title; }
        @Override public Object getBackground() { return null; }
    }
    static class RenamedCard implements CardModel {
        private final String label;
        private final Object backingSession;
        RenamedCard(String label, Object backingSession) {
            this.label = label;
            this.backingSession = backingSession;
        }
        @Override public String getTitle() { return label; }
        @Override public Object getBackground() { return null; }
    }

    @Test public void cardAccessResolvesArbitraryAndRenamedImplementations() throws Exception {
        SceneMedia.CardAccess access = new SceneMedia.CardAccess(
                CardModel.class, SessionModel.class, DataModel.class, null);
        DataModel data = new DataModel("com.example.music");
        StandardSession session = new StandardSession(data, "com.example.fallback");
        ArbitraryCard card = new ArbitraryCard("Song A", true, session);

        assertTrue(access.hasSession(card));
        assertTrue(access.isMarked(card));
        assertEquals("Song A", access.readTitle(card));
        assertSame(session, access.readSession(card));
        assertSame(data, access.readDataModel(session));
        assertEquals("com.example.music", access.readPackage(data, session));
        assertNull(access.readToken(data));

        DataModel noPkg = new DataModel("");
        RenamedSession renamedSession = new RenamedSession(noPkg, "com.example.getter");
        RenamedCard renamedCard = new RenamedCard("Song B", renamedSession);

        assertTrue(access.hasSession(renamedCard));
        assertFalse(access.isMarked(renamedCard));
        assertEquals("Song B", access.readTitle(renamedCard));
        assertSame(renamedSession, access.readSession(renamedCard));
        assertSame(noPkg, access.readDataModel(renamedSession));
        assertEquals("com.example.getter", access.readPackage(noPkg, renamedSession));
    }

    @Test public void cardAccessAcceptsTokenGetterAndHandlesMissingTokenSafely() throws Exception {
        SceneMedia.CardAccess getterAccess = new SceneMedia.CardAccess(
                CardModel.class, SessionModel.class, GetterOnlyDataModel.class, null);
        assertNull(getterAccess.readToken(new GetterOnlyDataModel()));
        SceneMedia.CardAccess badAccess = new SceneMedia.CardAccess(
                CardModel.class, SessionModel.class, BadDataModel.class, null);
        assertNull(badAccess.readToken(new BadDataModel()));
    }

    // --- R8 vertical class merging fixtures (no Remedia interfaces at runtime) ---
    static class R8DataModel {
        MediaSession.Token token;
        String packageName;
        R8DataModel(String pkg) { this.packageName = pkg; }
    }
    static class R8StandardSession {
        R8DataModel $dataModel;
        R8StandardSession(R8DataModel d) { this.$dataModel = d; }
    }
    static class R8StandardCard {
        String title = "R8 Standard";
        boolean $isCurrentSession = true;
        R8StandardSession $session;
        R8StandardCard(R8StandardSession s) { this.$session = s; }
    }
    static class R8RenamedData {
        MediaSession.Token a;
        String packageName;
        R8RenamedData(String pkg) { this.packageName = pkg; }
    }
    static class R8RenamedSession {
        Object wrapped;
        R8RenamedSession(Object wrapped) { this.wrapped = wrapped; }
        public String getPackageName() { return "com.example.renamed.getter"; }
    }
    static class R8RenamedCard {
        private final String label = "R8 Renamed";
        Object backing;
        R8RenamedCard(Object backing) { this.backing = backing; }
        public String getTitle() { return label; }
    }
    static class R8InlinedSession {
        MediaSession.Token tok;
        String packageName;
        R8InlinedSession(String pkg) { this.packageName = pkg; }
    }
    static class R8InlinedCard {
        String title = "R8 Inlined";
        Object s;
        R8InlinedCard(Object s) { this.s = s; }
    }

    @Test public void cardAccessWorksWhenR8DeletesAllRemediaInterfaces() throws Exception {
        SceneMedia.CardAccess merged = new SceneMedia.CardAccess(null, null, null, null);

        // (a) Standard $cards$2$1$1 layout without interfaces
        R8DataModel stdData = new R8DataModel("com.example.std");
        R8StandardSession stdSession = new R8StandardSession(stdData);
        R8StandardCard stdCard = new R8StandardCard(stdSession);
        assertTrue(merged.hasSession(stdCard));
        assertTrue(merged.isMarked(stdCard));
        assertEquals("R8 Standard", merged.readTitle(stdCard));
        assertSame(stdSession, merged.readSession(stdCard));
        assertSame(stdData, merged.readDataModel(stdSession));
        assertEquals("com.example.std", merged.readPackage(stdData, stdSession));
        assertNull(merged.readToken(stdData));

        // (b) Renamed $session and $dataModel resolved by MediaSession.Token heuristic
        R8RenamedData renData = new R8RenamedData("");
        R8RenamedSession renSession = new R8RenamedSession(renData);
        R8RenamedCard renCard = new R8RenamedCard(renSession);
        assertTrue(merged.hasSession(renCard));
        assertEquals("R8 Renamed", merged.readTitle(renCard));
        assertSame(renSession, merged.readSession(renCard));
        assertSame(renData, merged.readDataModel(renSession));
        assertEquals("com.example.renamed.getter", merged.readPackage(renData, renSession));
        assertNull(merged.readToken(renData));

        // (c) R8-inlined session holding token and packageName directly without $dataModel wrapper
        R8InlinedSession inlinedSession = new R8InlinedSession("com.example.inlined");
        R8InlinedCard inlinedCard = new R8InlinedCard(inlinedSession);
        assertTrue(merged.hasSession(inlinedCard));
        assertEquals("R8 Inlined", merged.readTitle(inlinedCard));
        assertSame(inlinedSession, merged.readSession(inlinedCard));
        assertSame(inlinedSession, merged.readDataModel(inlinedSession));
        assertEquals("com.example.inlined", merged.readPackage(inlinedSession, inlinedSession));
        assertNull(merged.readToken(inlinedSession));
    }

    // --- PixelReflect fixtures ---
    static class BaseFloatState {
        private float value = 1.5f;
        public float getFloatValue() { return value; }
        public void setFloatValue(float v) { value = v; }
    }
    static class SubFloatState extends BaseFloatState {}

    static class CoordsPlain {
        boolean isAttached() { return true; }
    }
    static class CoordsRenamed {
        boolean isAttached$1() { return true; }
    }
    static class BgPlain {
        private int getActualHeight() { return 42; }
    }
    static class BgRenamed {
        public int getActualHeight$1() { return 84; }
    }
    static class DrawScopeSample {
        long getSize_unused() { return 0L; }
        public long getSize$NH$jbRc() { return 99L; }
    }
    static class PathBase {}
    static class AndroidPathSub extends PathBase {}
    static class OutlineWide {
        final PathBase p;
        OutlineWide(PathBase p) { this.p = p; }
    }
    static class OutlineNarrow {
        final AndroidPathSub p;
        OutlineNarrow(AndroidPathSub p) { this.p = p; }
    }

    @Test public void pixelReflectHandlesSuperclassesSuffixesAndConstructors() throws Exception {
        SubFloatState state = new SubFloatState();
        Method getter = PixelReflect.method(SubFloatState.class, "getFloatValue");
        Method setter = PixelReflect.method(SubFloatState.class, "setFloatValue", float.class);
        assertEquals(1.5f, (float) getter.invoke(state), 0f);
        setter.invoke(state, 3.25f);
        assertEquals(3.25f, (float) getter.invoke(state), 0f);

        assertEquals(true, PixelReflect.methodStartingWith(CoordsPlain.class, "isAttached", boolean.class)
                .invoke(new CoordsPlain()));
        assertEquals(true, PixelReflect.methodStartingWith(CoordsRenamed.class, "isAttached", boolean.class)
                .invoke(new CoordsRenamed()));
        assertEquals(42, PixelReflect.methodStartingWith(BgPlain.class, "getActualHeight", int.class)
                .invoke(new BgPlain()));
        assertEquals(84, PixelReflect.methodStartingWith(BgRenamed.class, "getActualHeight", int.class)
                .invoke(new BgRenamed()));
        assertEquals(99L, PixelReflect.methodStartingWith(DrawScopeSample.class, "getSize", long.class)
                .invoke(new DrawScopeSample()));

        AndroidPathSub arg = new AndroidPathSub();
        Constructor<?> wide = PixelReflect.constructorAccepting(OutlineWide.class, AndroidPathSub.class);
        Constructor<?> narrow = PixelReflect.constructorAccepting(OutlineNarrow.class, AndroidPathSub.class);
        assertSame(arg, ((OutlineWide) wide.newInstance(arg)).p);
        assertSame(arg, ((OutlineNarrow) narrow.newInstance(arg)).p);
    }

    // --- SceneColorRoute & defaultMaskSlot fixtures ---
    static class ColorSamples {
        static void Short(Object a, Mod mod, Composer c, int ch, int def) {}
        static void ShortNoDefault(Object a, Mod mod, Composer c, int ch) {}
        static void Long(Object a1, Object a2, Object a3, Object a4, Object a5,
                         Object a6, Object a7, Object a8, Object a9, Object a10,
                         Mod mod, Composer c, int ch1, int ch2, int def) {}
    }

    @Test public void sceneColorRouteAndDefaultMaskHandling() {
        List<SceneColorRoute> shortRoutes = SceneColorRoute.find(ColorSamples.class, "Short", Mod.class, Composer.class);
        assertEquals(1, shortRoutes.size());
        assertEquals(1, shortRoutes.get(0).slot);
        assertEquals(4, shortRoutes.get(0).defaultMaskSlot);

        List<SceneColorRoute> noDef = SceneColorRoute.find(ColorSamples.class, "ShortNoDefault", Mod.class, Composer.class);
        assertEquals(1, noDef.size());
        assertEquals(-1, noDef.get(0).defaultMaskSlot);

        List<SceneColorRoute> longRoutes = SceneColorRoute.find(ColorSamples.class, "Long", Mod.class, Composer.class);
        assertEquals(1, longRoutes.size());
        assertEquals(10, longRoutes.get(0).slot);
        assertEquals(14, longRoutes.get(0).defaultMaskSlot);

        Object companion = new Mod();
        Object wrapped = new Mod();
        int maskWithBit = 1 << 1;
        List<Object> defaultedArgs = Arrays.asList("x", null, "c", 0, maskWithBit);
        assertTrue(SceneColors.isDefaulted(defaultedArgs, 1, 4));
        assertSame(companion, SceneColors.resolveSource(defaultedArgs, 1, true, companion));
        Object[] replaced = SceneColors.replaceArg(defaultedArgs, 1, 4, true, wrapped);
        assertSame(wrapped, replaced[1]);
        assertEquals(0, replaced[4]);

        List<Object> explicitNull = Arrays.asList("x", null, "c", 0, 0);
        assertFalse(SceneColors.isDefaulted(explicitNull, 1, 4));
        assertNull(SceneColors.resolveSource(explicitNull, 1, false, companion));
    }

    // --- PixelPlatform flags fixtures ---
    public static class FlagsTrue { public static boolean sceneContainer() { return true; } }
    public static class FlagsFalse { public static boolean sceneContainer() { return false; } }
    public static class VariantDisabled { public static boolean isEnabledOnVariant = false; }
    public static class WrapperTrue { public static boolean isEnabled() { return true; } }
    public static class WrapperFalse { public static boolean isEnabled() { return false; } }

    private static ClassLoader flagLoader(Class<?> flags, Class<?> wrapper) {
        return new ClassLoader(null) {
            @Override public Class<?> loadClass(String name) throws ClassNotFoundException {
                if ("com.android.systemui.Flags".equals(name) && flags != null) return flags;
                if ("com.android.systemui.scene.shared.flag.SceneContainerFlag".equals(name) && wrapper != null) return wrapper;
                throw new ClassNotFoundException(name);
            }
        };
    }

    @Test public void pixelPlatformChecksSceneContainerFlags() {
        assertEquals(Boolean.TRUE, PixelPlatform.sceneEnabled(flagLoader(FlagsTrue.class, null)));
        assertEquals(Boolean.FALSE, PixelPlatform.sceneEnabled(flagLoader(FlagsFalse.class, null)));
        assertEquals(Boolean.FALSE, PixelPlatform.sceneEnabled(flagLoader(FlagsTrue.class, VariantDisabled.class)));
        assertEquals(Boolean.TRUE, PixelPlatform.sceneEnabled(flagLoader(null, WrapperTrue.class)));
        assertEquals(Boolean.FALSE, PixelPlatform.sceneEnabled(flagLoader(null, WrapperFalse.class)));
        assertNull(PixelPlatform.sceneEnabled(flagLoader(null, null)));

        assertTrue(PixelPlatform.shouldTryScene(PixelPlatform.AUTO, null));
        assertTrue(PixelPlatform.shouldTryScene(PixelPlatform.AUTO, Boolean.TRUE));
        assertFalse(PixelPlatform.shouldTryScene(PixelPlatform.AUTO, Boolean.FALSE));
        assertFalse(PixelPlatform.shouldTryScene(PixelPlatform.VIEW_ONLY, Boolean.TRUE));
        assertFalse(PixelPlatform.shouldTryScene(PixelPlatform.UNSUPPORTED, Boolean.TRUE));
        assertTrue(PixelPlatform.shouldTryScene(PixelPlatform.forSdk(38), null));
        assertTrue(PixelPlatform.shouldTryScene(PixelPlatform.forSdk(38), Boolean.TRUE));
        assertFalse(PixelPlatform.shouldTryScene(PixelPlatform.forSdk(38), Boolean.FALSE));
    }

    // --- BouncerState.resolveOptional ---
    static class LegacyBouncer { private boolean mPrimaryBouncerShowing; }
    static class StockMonitor { private boolean mPrimaryBouncerIsOrWillBeShowing, mPrimaryBouncerFullyShown; }
    static class StockBouncer { private StockMonitor mKeyguardUpdateMonitor; }

    @Test public void bouncerResolveOptionalSupportsSceneOnlyStrippedControllers() throws Exception {
        assertNotNull(BouncerState.resolveOptional(LegacyBouncer.class));
        assertNotNull(BouncerState.resolveOptional(StockBouncer.class));
        assertNull(BouncerState.resolveOptional(Object.class));
    }

    // --- uwuClocks ---
    @Test public void dockColorsRecognizesUwuClocks() {
        assertTrue(DockColors.pluginFace("org.uwuaosp.clock.EssentialRenderer"));
        assertTrue(DockColors.sceneFace("org.uwuaosp.clock.OrbitalRenderer"));
        assertTrue(DockColors.sceneFace("org.uwuaosp.clock.WeatherRenderer"));
        assertTrue(DockColors.pluginFace("org.uwuaosp.clock.CustomClockView"));
        assertFalse(DockColors.sceneFace("org.uwuaosp.clock.ClockControllerImpl"));
        assertFalse(DockColors.sceneFace("com.example.clock.FakeRenderer"));
    }

    // --- StateProperty fixtures (R8-inlined Kotlin delegated properties) ---
    interface FakeState<T> { T getValue(); }
    static class FakeBoolState implements FakeState<Boolean> {
        boolean v;
        FakeBoolState(boolean v) { this.v = v; }
        @Override public Boolean getValue() { return v; }
    }
    static class FakeListState implements FakeState<List<String>> {
        List<String> v;
        FakeListState(List<String> v) { this.v = v; }
        @Override public List<String> getValue() { return v; }
    }
    static class FakeIntState {
        int v;
        FakeIntState(int v) { this.v = v; }
        public int getIntValue() { return v; }
    }
    static class GetterOwner {
        public boolean isMediaVisible() { return true; }
        public List<String> getCards() { return List.of("a"); }
        public int getCurrentIndex() { return 2; }
    }
    static class DelegateOwner {
        private final FakeState<Boolean> isMediaVisible$delegate = new FakeBoolState(true);
        private final FakeState<List<String>> cards$delegate = new FakeListState(List.of("x", "y"));
        private final Object currentIndex$delegate = new FakeIntState(1);
    }
    static class PlainFieldOwner {
        private final List<String> latestVersion = List.of("plain");
        private final int latestCurrentIndex = 3;
    }

    @Test public void statePropertyHandlesMethodDelegateAndPlainFieldFallbacks() throws Exception {
        // Method getters
        SceneMedia.StateProperty mVis = SceneMedia.StateProperty.resolve(
                GetterOwner.class, "isMediaVisible", "isMediaVisible$delegate", "isMediaVisible", FakeState.class);
        assertEquals("method", mVis.source);
        assertTrue(mVis.isAvailable());
        assertEquals(Boolean.TRUE, mVis.read(new GetterOwner()));

        // R8-inlined $delegate fields
        SceneMedia.StateProperty dVis = SceneMedia.StateProperty.resolve(
                DelegateOwner.class, "isMediaVisible", "isMediaVisible$delegate", "isMediaVisible", FakeState.class);
        assertEquals("delegate", dVis.source);
        assertNull(dVis.getter);
        assertEquals(Boolean.TRUE, dVis.read(new DelegateOwner()));

        SceneMedia.StateProperty dCards = SceneMedia.StateProperty.resolve(
                DelegateOwner.class, "getCards", "cards$delegate", "cards", FakeState.class);
        assertEquals("delegate", dCards.source);
        assertEquals(List.of("x", "y"), dCards.read(new DelegateOwner()));

        SceneMedia.StateProperty dIdx = SceneMedia.StateProperty.resolve(
                DelegateOwner.class, "getCurrentIndex", "currentIndex$delegate", "currentIndex", FakeState.class);
        assertEquals("delegate", dIdx.source);
        assertEquals(1, dIdx.read(new DelegateOwner()));

        // Plain field fallbacks
        SceneMedia.StateProperty fCards = SceneMedia.StateProperty.resolve(
                PlainFieldOwner.class, "getCards", "cards$delegate", "latestVersion", FakeState.class);
        assertEquals("field", fCards.source);
        assertEquals(List.of("plain"), fCards.read(new PlainFieldOwner()));

        SceneMedia.StateProperty fIdx = SceneMedia.StateProperty.resolve(
                PlainFieldOwner.class, "getCurrentIndex", "currentIndex$delegate", "latestCurrentIndex", FakeState.class);
        assertEquals("field", fIdx.source);
        assertEquals(3, fIdx.read(new PlainFieldOwner()));

        // Missing property
        SceneMedia.StateProperty missing = SceneMedia.StateProperty.resolve(
                Object.class, "isMediaVisible", "isMediaVisible$delegate", "isMediaVisible", FakeState.class);
        assertEquals("none", missing.source);
        assertFalse(missing.isAvailable());
        assertNull(missing.read(new Object()));
    }

    // --- Hydrator ReadOnlyProperty & captured State delegate fixtures ---
    interface FakeKProperty { String getName(); }
    interface FakeReadOnlyProperty { Object getValue(Object thisRef, FakeKProperty property); }
    static class NullablePropDelegate implements FakeReadOnlyProperty {
        final FakeBoolState backing;
        NullablePropDelegate(FakeBoolState backing) { this.backing = backing; }
        @Override public Object getValue(Object thisRef, FakeKProperty property) { return backing.getValue(); }
    }
    static class NonNullPropDelegate implements FakeReadOnlyProperty {
        final FakeBoolState backing;
        NonNullPropDelegate(FakeBoolState backing) { this.backing = backing; }
        @Override public Object getValue(Object thisRef, FakeKProperty property) {
            if (property == null) throw new NullPointerException("property required");
            return backing.getValue();
        }
    }
    static class CapturedLambdaDelegate {
        final FakeBoolState f$0;
        CapturedLambdaDelegate(FakeBoolState backing) { this.f$0 = backing; }
    }
    static class UnreadableDelegate {}
    static class ReadOnlyDelegateOwner {
        final Object isMediaVisible$delegate;
        ReadOnlyDelegateOwner(Object d) { this.isMediaVisible$delegate = d; }
    }

    @Test public void statePropertyUnwrapsReadOnlyPropertyAndCapturedStateDelegates() throws Exception {
        Object kPropProxy = java.lang.reflect.Proxy.newProxyInstance(
                FakeKProperty.class.getClassLoader(),
                new Class<?>[]{FakeKProperty.class},
                (p, m, a) -> "getName".equals(m.getName()) ? "isMediaVisible" : null);

        // 2-arg ReadOnlyProperty accepting null KProperty
        FakeBoolState s1 = new FakeBoolState(true);
        ReadOnlyDelegateOwner o1 = new ReadOnlyDelegateOwner(new NullablePropDelegate(s1));
        SceneMedia.StateProperty p1 = SceneMedia.StateProperty.resolve(
                ReadOnlyDelegateOwner.class, "isMediaVisible", "isMediaVisible$delegate",
                "isMediaVisible", FakeState.class, null);
        assertEquals(Boolean.TRUE, p1.read(o1));
        s1.v = false;
        assertEquals(Boolean.FALSE, p1.read(o1));

        // 2-arg ReadOnlyProperty requiring non-null KProperty proxy
        FakeBoolState s2 = new FakeBoolState(true);
        ReadOnlyDelegateOwner o2 = new ReadOnlyDelegateOwner(new NonNullPropDelegate(s2));
        SceneMedia.StateProperty p2 = SceneMedia.StateProperty.resolve(
                ReadOnlyDelegateOwner.class, "isMediaVisible", "isMediaVisible$delegate",
                "isMediaVisible", FakeState.class, kPropProxy);
        assertEquals(Boolean.TRUE, p2.read(o2));
        s2.v = false;
        assertEquals(Boolean.FALSE, p2.read(o2));

        // Devirtualized lambda with no getValue method, only captured f$0 State field
        FakeBoolState s3 = new FakeBoolState(true);
        ReadOnlyDelegateOwner o3 = new ReadOnlyDelegateOwner(new CapturedLambdaDelegate(s3));
        SceneMedia.StateProperty p3 = SceneMedia.StateProperty.resolve(
                ReadOnlyDelegateOwner.class, "isMediaVisible", "isMediaVisible$delegate",
                "isMediaVisible", FakeState.class, kPropProxy);
        assertEquals(Boolean.TRUE, p3.read(o3));
        s3.v = false;
        assertEquals(Boolean.FALSE, p3.read(o3));

        // Unreadable delegate returns null instead of raw object
        ReadOnlyDelegateOwner o4 = new ReadOnlyDelegateOwner(new UnreadableDelegate());
        SceneMedia.StateProperty p4 = SceneMedia.StateProperty.resolve(
                ReadOnlyDelegateOwner.class, "isMediaVisible", "isMediaVisible$delegate",
                "isMediaVisible", FakeState.class, kPropProxy);
        assertNull(p4.read(o4));
    }
}
