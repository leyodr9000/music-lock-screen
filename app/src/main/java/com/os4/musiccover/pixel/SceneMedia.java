package com.os4.musiccover.pixel;

import android.graphics.Rect;
import android.media.session.MediaSession;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import java.util.ArrayList;
import com.os4.musiccover.Xp;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;

/** SceneContainer. All Compose types here belong to SystemUI's loader. */
final class SceneMedia {
    private static final String UI="com.android.systemui.media.remedia.ui.";
    private static final String LAYOUT="androidx.compose.ui.layout.";
    final Method visibility, carousel;
    final List<SceneRoute> routes=new ArrayList<>(2);
    private int visibilityCalls, locationCalls, lockCalls, carouselCalls, boundCalls;
    int installedRoutes;
    Runnable requestFrame;
    private final Method positioned, attached, bounds, cards, index;
    private final Field behavior, left, top, right, bottom;
    private final Field marked, background, drawable, visibleFunction, receiver;
    private final SceneCardData cardData;
    private final Class<?> function;
    private final Object unit;
    private final ArrayList<Slot> slots=new ArrayList<>(4);
    private boolean warned;
    private SceneLayer layer;
    private Slot currentSlot;
    private boolean controlling;
    String label="", pkg="", reason="no-lock-media";
    int count, current;
    MediaSession.Token selected;
    Bitmap art;

    private static Field optional(Class<?> type,String name) {
        try { return field(type,name); }
        catch (ReflectiveOperationException missing) { return null; }
    }

    private static Field field(Class<?> type,String name) throws ReflectiveOperationException {
        Field f=type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    SceneMedia(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> keyguard=loader.loadClass("com.android.systemui.keyguard.ui.viewmodel.KeyguardMediaViewModel");
        visibility=keyguard.getDeclaredMethod("isMediaVisible");
        visibility.setAccessible(true);
        behavior=optional(keyguard,"mediaUiBehavior");
        Class<?> behaviorType=behavior!=null ? behavior.getType() : loader.loadClass(UI+"compose.MediaUiBehavior");
        Class<?> vm=loader.loadClass(UI+"viewmodel.MediaViewModel");
        visibleFunction=behavior==null ? optional(vm,"isVisible") : null;
        Field bound=null;
        if (visibleFunction!=null) {
            try { bound=optional(loader.loadClass("kotlin.jvm.internal.CallableReference"),"receiver"); }
            catch (ClassNotFoundException ignored) {}
        }
        receiver=bound;
        cards=vm.getDeclaredMethod("getCards");
        index=vm.getDeclaredMethod("getCurrentIndex");
        cards.setAccessible(true);
        index.setAccessible(true);
        cardData=SceneCardData.resolve(vm);
        marked=cardData.marked;
        background=cardData.background;
        Field image=null;
        try {
            image=optional(loader.loadClass("com.android.systemui.common.shared.model.Icon$Loaded"),"drawable");
        } catch (ClassNotFoundException ignored) {}
        drawable=image;

        Class<?> modifier=loader.loadClass("androidx.compose.ui.Modifier");
        Class<?> location=null;
        try { location=loader.loadClass(UI+"compose.Media$Location"); }
        catch (ClassNotFoundException ignored) {} // Older builds can still publish visibility.
        Class<?> media=loader.loadClass(UI+"compose.MediaKt");
        for (Method m:media.getDeclaredMethods()) {
            if (location!=null && m.getName().equals("Media")) {
                SceneRoute route=SceneRoute.resolve(m,behaviorType,location);
                if (route!=null) routes.add(route);
            }
        }
        if (locationOnly() && routes.isEmpty()) throw new NoSuchMethodException("Media location");
        carousel=SceneRoute.carousel(media,vm,behaviorType,modifier,loader.loadClass("androidx.compose.runtime.Composer"));
        Class<?> coords=loader.loadClass(LAYOUT+"LayoutCoordinates");
        attached=coords.getDeclaredMethod("isAttached$1");
        bounds=loader.loadClass(LAYOUT+"LayoutCoordinatesKt").getDeclaredMethod("boundsInWindow",coords,boolean.class);
        attached.setAccessible(true);
        bounds.setAccessible(true);
        Class<?> rect=bounds.getReturnType();
        left=field(rect,"left"); top=field(rect,"top");
        right=field(rect,"right"); bottom=field(rect,"bottom");
        function=loader.loadClass("kotlin.jvm.functions.Function1");
        positioned=loader.loadClass(LAYOUT+"OnGloballyPositionedModifierKt")
                .getDeclaredMethod("onGloballyPositioned",modifier,function);
        positioned.setAccessible(true);
        unit=field(loader.loadClass("kotlin.Unit"),"INSTANCE").get(null);
        try { layer=new SceneLayer(loader,modifier,function,unit); }
        catch (Throwable unavailable) { Xp.w("[HMC-Pixel] Native media layer unavailable"); }
    }

    boolean locationOnly() { return behavior==null; }

    // Reuse the host's Compose coordinate methods. A shortcut can change sides
    // after rotation or a locale change without being recomposed.
    Object observeShortcut(Object modifier,Object callback) throws ReflectiveOperationException {
        return positioned.invoke(null,modifier,callback);
    }

    float shortcutCenter(Object coordinates) {
        try {
            Object rect=bounds.invoke(null,coordinates,false);
            float a=left.getFloat(rect), b=right.getFloat(rect);
            return b>a ? (a+b)/2 : Float.NaN;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return Float.NaN;
        }
    }

    // Recomposition can leave an outgoing keyguard and a new one alive together.
    // Never let a late visibility/position callback overwrite another card's binding.
    private final class Slot {
        final WeakReference<Object> lockBehavior;
        final Object callback;
        SceneLayer.Binding binding;
        void reset() { if (binding!=null) binding.reset(); }
        WeakReference<Object> model=new WeakReference<>(null);
        WeakReference<Object> coordinates=new WeakReference<>(null);
        WeakReference<Object> original=new WeakReference<>(null), observed=new WeakReference<>(null);
        WeakReference<Object> owner=new WeakReference<>(null);
        boolean visible, otherSurface, located;
        long nextVisibilityCheck;
        void show(boolean value) {
            if (visible==value) return;
            visible=value;
            if (requestFrame!=null) requestFrame.run();
        }

        Slot(Object behavior) {
            lockBehavior=new WeakReference<>(behavior);
            callback=Proxy.newProxyInstance(function.getClassLoader(),new Class<?>[]{function},(proxy,method,args) -> {
                switch (method.getName()) {
                    case "hashCode": return System.identityHashCode(proxy);
                    case "equals": return proxy==args[0];
                    case "toString": return "LockscreenMediaPosition";
                    case "invoke":
                        if (coordinates.get()!=args[0]) {
                            coordinates=new WeakReference<>(args[0]);
                            if (requestFrame!=null) requestFrame.run();
                        }
                        return unit;
                    default: return null;
                }
            });
        }

        Object[] observe(List<?> args) throws ReflectiveOperationException {
            Object source=args.get(4);
            if (source==null) return null;
            if (model.get()!=args.get(0)) {
                model=new WeakReference<>(args.get(0));
                if (receiver!=null) {
                    Object fn=visibleFunction.get(args.get(0));
                    Object target=receiver.getDeclaringClass().isInstance(fn) ? receiver.get(fn) : null;
                    if (visibility.getDeclaringClass().isInstance(target)) {
                        owner=new WeakReference<>(target);
                        show(Boolean.TRUE.equals(visibility.invoke(target)));
                    } else owner.clear();
                }
            }
            Object result=observed.get();
            if (source==result) return null;
            // A restart lambda can pass our existing modifier back to the hook.
            if (source!=original.get() || result==null) {
                Object base=source;
                if (layer!=null && located && !otherSurface) {
                    try {
                        if (binding==null) {
                            binding=layer.new Binding();
                            // Start a new lock-only composition hidden until it has a position.
                            if (controlling) binding.fade(0);
                        }
                        if (!binding.failed) base=binding.wrap(source);
                    } catch (Throwable failure) { reset(); binding=null; warn(failure); }
                }
                result=positioned.invoke(null,base,callback);
                original=new WeakReference<>(source);
                observed=new WeakReference<>(result);
            }
            Object[] copy=args.toArray();
            copy[4]=result;
            return copy;
        }
    }

    private Slot find(Object key) {
        for (int i=slots.size()-1;i>=0;i--) {
            Slot slot=slots.get(i);
            if (key==slot.lockBehavior.get()) return slot;
        }
        return null;
    }

    private Slot register(Object key) {
        Slot slot=find(key);
        if (slot==null) {
            slot=new Slot(key);
            if (slots.size()==4) {
                // A fresh behavior can be created even if Compose skips the inner
                // carousel. Discard unused routes before a live attached binding.
                int evict=0;
                for (int i=0;i<slots.size();i++) {
                    Slot candidate=slots.get(i);
                    if (candidate.model.get()==null || candidate.otherSurface) { evict=i; break; }
                    if (candidate!=currentSlot && slots.get(evict)==currentSlot) evict=i;
                }
                slots.remove(evict).reset();
            }
            slots.add(slot);
        }
        return slot;
    }

    void visibility(Object owner,boolean show) {
        try {
            visibilityCalls++;
            if (locationOnly()) {
                // Newer SystemUI constructs the behavior inside LockscreenElement.
                // Visibility alone must never authorize a QS or shade composition.
                for (int i=0;i<slots.size();i++) {
                    Slot slot=slots.get(i);
                    if (slot.owner.get()==owner && slot.located && !slot.otherSurface) slot.show(show);
                }
                return;
            }
            Object key=behavior.get(owner);
            if (key==null) return;
            Slot slot=register(key);
            if (slot.owner.get()!=owner) slot.owner=new WeakReference<>(owner);
            slot.show(show && !slot.otherSurface);
        } catch (Throwable t) { warn(t); }
    }

    // Establish identity before Media() calls CardCarousel(), including when ART
    // inlined the visibility getter or only the inner composable restarted.
    void placement(SceneRoute route,List<?> args) {
        try {
            locationCalls++;
            Object key=args.get(route.behaviorIndex);
            if (key==null) return;
            if (!route.lockscreen(args)) {
                Slot old=find(key);
                if (old!=null) {
                    old.reset();
                    old.otherSurface=true;
                    old.show(false);
                    old.coordinates.clear();
                    old.model.clear();
                }
                return;
            }
            lockCalls++;
            Slot slot=register(key);
            slot.otherSurface=false;
            slot.located=true;
            if (controlling && slot!=currentSlot && slot.binding!=null) slot.binding.fade(0);
            Object owner=slot.owner.get();
            // Honor a real hidden state. A cached false can predate the new composition.
            if (!slot.visible) slot.show(owner==null || Boolean.TRUE.equals(visibility.invoke(owner)));
        } catch (Throwable t) { warn(t); }
    }

    Object[] observe(List<?> args) {
        try {
            carouselCalls++;
            Object key=args.get(2);
            Slot slot=key==null ? null : find(key);
            if (slot==null || slot.otherSurface) return null;
            boundCalls++;
            return slot.observe(args);
        } catch (Throwable t) { warn(t); return null; }
    }

    // Only read retained state. read() and visibility() can request a new frame.
    String sampleBindings() {
        StringBuilder result=new StringBuilder();
        try {
            for (Slot slot:slots) {
                if (result.length()>0) result.append(',');
                result.append(slot.otherSurface ? "other" : slot.located ? "lock" : "unknown");
                if (slot.visible) result.append("+visible");
                if (slot.owner.get()!=null) result.append("+owner");
                if (slot.model.get()!=null) result.append("+model");
                Object node=slot.coordinates.get();
                if (node!=null) result.append(Boolean.TRUE.equals(attached.invoke(node)) ? "+attached" : "+detached");
            }
            return result.length()==0 ? "none" : result.toString();
        } catch (Throwable t) { return "unavailable"; }
    }

    private SceneLayer.Binding binding() {
        return currentSlot!=null && currentSlot.located && !currentSlot.otherSurface ? currentSlot.binding : null;
    }

    boolean lockModel(Object model) {
        if (model==null) return false;
        for (Slot slot:slots)
            if (slot.located && !slot.otherSurface && slot.model.get()==model) return true;
        return false;
    }

    boolean canMove() {
        SceneLayer.Binding b=binding();
        return b!=null && b.ready && !b.failed;
    }

    int applied() {
        SceneLayer.Binding b=binding();
        return b==null ? 0 : b.applied;
    }

    void move(int dy,Rect card,Rect sensor,int radius) {
        SceneLayer.Binding b=binding();
        if (b==null) return;
        b.move(dy,card.width(),card.height(),sensor.centerX()-card.left,sensor.centerY()-card.top-dy,radius);
    }

    boolean awaitingLayer() {
        SceneLayer.Binding b=binding();
        return b!=null && !b.failed && !b.ready;
    }

    // There may be two attached lockscreen carousels during a Scene change.
    // Never modify the QS route, even when SystemUI reuses a behavior object.
    void fade(float fraction) {
        SceneLayer.Binding b=binding();
        controlling=true;
        for (int i=0;i<slots.size();i++) {
            Slot slot=slots.get(i);
            if (slot.located && !slot.otherSurface && slot.binding!=null && slot.binding!=b)
                slot.binding.fade(0);
        }
        if (b!=null) b.fade(Math.round(255*Math.max(0f,Math.min(1f,fraction))));
    }

    void resetPosition() {
        controlling=false;
        for (int i=0;i<slots.size();i++) slots.get(i).reset();
    }

    private Rect measured(Object node,boolean clipped) throws ReflectiveOperationException {
        Object r=bounds.invoke(null,node,clipped);
        Rect rect=new Rect();
        rect.set(Math.round(left.getFloat(r)),Math.round(top.getFloat(r)),
                Math.round(right.getFloat(r)),Math.round(bottom.getFloat(r)));
        return rect;
    }

    // A one-shot geometry check after motion settles. Never call readCard here:
    // it owns session selection and the unshifted layout anchor.
    String geometry(Rect original,int target) {
        try {
            Object node=currentSlot==null ? null : currentSlot.coordinates.get();
            if (node==null || !Boolean.TRUE.equals(attached.invoke(node))) return "card-detached";
            Rect actual=measured(node,false), clipped=measured(node,true);
            String check=target>0 && target==applied() && actual.top>=target && clipped.isEmpty()
                    ? "parked" : SceneLayout.check(target,applied(),original.top,actual.top,
                    actual.height(),clipped.height());
            return check+" target="+target+" shift="+applied()+" base="+original.toShortString()
                    +" actual="+actual.toShortString()+" clip="+clipped.toShortString();
        } catch (Throwable failure) { return "card-unavailable"; }
    }

    String diagnostics() {
        return "routes="+installedRoutes+" routeKey="+(locationOnly()?"location":"owner")
                +" carouselArgs="+carousel.getParameterCount()+" cardData="+(cardData.indexed()?"instance":"session")
                +" visibleCalls="+visibilityCalls+" media="+locationCalls
                +" lock="+lockCalls+" carousel="+carouselCalls+" matched="+boundCalls
                +" layer="+(layer==null ? "absent" : canMove() ? "ready" :
                binding()!=null && binding().failed ? "failed" : "idle")+" shift="+applied();
    }

    private Bitmap artwork(Object source) {
        if (source==null || background==null || drawable==null) return null;
        try {
            Object icon=background.get(source);
            if (drawable.getDeclaringClass().isInstance(icon)
                    && drawable.get(icon) instanceof BitmapDrawable d) {
                Bitmap b=d.getBitmap();
                if (b!=null && !b.isRecycled() && b.getWidth()<=4096 && b.getHeight()<=4096) return b;
            }
        } catch (IllegalAccessException ignored) {}
        return null;
    }

    private int page(List<?> pages,int i) throws IllegalAccessException {
        int active=-1;
        if (marked!=null && (i<0 || i>=pages.size()) && pages.size()>1) {
            for (int n=0;n<pages.size();n++) {
                Object item=pages.get(n);
                if (!marked.getDeclaringClass().isInstance(item) || !marked.getBoolean(item)) continue;
                if (active!=-1) return -1;
                active=n;
            }
        }
        return SceneSelection.page(i,pages.size(),active);
    }

    boolean read(Rect out) {
        reason=slots.isEmpty() ? "no-lock-media" : "media-hidden";
        count=0; current=-1;
        for (int i=slots.size()-1;i>=0;i--) {
            Slot slot=slots.get(i);
            if (slot.otherSurface) continue;
            Object node=slot.coordinates.get(), vm=slot.model.get();
            // A retained composition may wake without another Media() call.
            if (!slot.visible && slot.located && node!=null && vm!=null) {
                Object owner=slot.owner.get();
                long now=System.nanoTime();
                if (owner!=null && now>=slot.nextVisibilityCheck) {
                    slot.nextVisibilityCheck=now+250_000_000L;
                    try {
                        if (Boolean.TRUE.equals(attached.invoke(node)))
                            slot.show(Boolean.TRUE.equals(visibility.invoke(owner)));
                    } catch (Throwable t) { warn(t); }
                }
            }
            if (!slot.visible) continue;
            if (vm==null) { reason="no-carousel"; continue; }
            if (node==null) { reason="no-layout"; continue; }
            try {
                if (!Boolean.TRUE.equals(attached.invoke(node))) { reason="detached"; continue; }
                if (currentSlot!=slot) {
                    if (currentSlot!=null && currentSlot.located && !currentSlot.otherSurface
                            && currentSlot.binding!=null && controlling) currentSlot.binding.fade(0);
                    currentSlot=slot;
                }
                return readCard(out,node,vm);
            } catch (Throwable t) { reason="read-failed"; warn(t); }
        }
        return false;
    }

    private boolean readCard(Rect out,Object node,Object vm) throws ReflectiveOperationException {
        reason="no-bounds";
        // Measure the untranslated card, even while the layer is animating.
        int moved=applied();
        // During wake only a slice of the card may be inside its parent clip.
        // Use the measured height, but require some visibility for a new binding.
        if (moved==0 && measured(node,true).isEmpty()) return false;
        Object r=bounds.invoke(null,node,false);
        out.set(Math.round(left.getFloat(r)),Math.round(top.getFloat(r)),
                Math.round(right.getFloat(r)),Math.round(bottom.getFloat(r)));
        if (out.isEmpty()) return false;
        SceneLayer.Binding active=binding();
        if (active!=null) {
            out.offset(0,active.anchor.read(out.top,moved)-out.top);
        }
        List<?> pages=(List<?>)cards.invoke(vm);
        reason="no-page";
        count=pages.size();
        current=page(pages,(Integer)index.invoke(vm));
        if (current<0) return false;
        Object page=pages.get(current);
        if (!cardData.title.getDeclaringClass().isInstance(page)) return false;
        String text=(String)cardData.title.get(page);
        Object source=cardData.source(vm,page);
        selected=source==null ? null : (MediaSession.Token)cardData.token.get(source);
        String name=cardData.packageName(page,source);
        pkg=name==null ? "" : name;
        label=text==null ? "" : text;
        art=artwork(source);
        reason="no-identity";
        return selected!=null || !label.isEmpty();
    }

    private void warn(Throwable t) {
        if (!warned) Xp.w("[HMC-Pixel] Scene read "+t.getClass().getSimpleName());
        warned=true;
    }
}
