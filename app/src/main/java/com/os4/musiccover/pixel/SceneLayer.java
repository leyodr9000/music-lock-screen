package com.os4.musiccover.pixel;

import android.graphics.Path;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Optional layer on the SystemUI lockscreen carousel. Never transform the Compose root.
 * All Compose types, including snapshot state, must come from the host class loader. */
final class SceneLayer {
    private static final String GRAPHICS="androidx.compose.ui.graphics.";
    private final Class<?> function, shape;
    private final Constructor<?> newState, newPath, newOutline;
    private final Method layer, read, write, translate, setShape, setClip;
    private final Object unit;
    private Method setAlpha;

    private static Method method(Class<?> type,String name,Class<?>... parameters) throws Exception {
        Method m=type.getDeclaredMethod(name,parameters);
        m.setAccessible(true);
        return m;
    }

    private static Constructor<?> constructor(Class<?> type,Class<?> parameter) throws Exception {
        Constructor<?> c=type.getDeclaredConstructor(parameter);
        c.setAccessible(true);
        return c;
    }

    SceneLayer(ClassLoader loader,Class<?> modifier,Class<?> function,Object unit) throws Exception {
        this.function=function;
        this.unit=unit;
        layer=PixelReflect.method(loader.loadClass(GRAPHICS+"GraphicsLayerModifierKt"),"graphicsLayer",modifier,function);
        Class<?> state=loader.loadClass("androidx.compose.runtime.ParcelableSnapshotMutableFloatState");
        newState=constructor(state,float.class);
        read=PixelReflect.method(state,"getFloatValue");
        write=PixelReflect.method(state,"setFloatValue",float.class);
        Class<?> scope=loader.loadClass(GRAPHICS+"ReusableGraphicsLayerScope");
        translate=PixelReflect.method(scope,"setTranslationY",float.class);
        setAlpha=PixelReflect.optionalMethod(scope,"setAlpha",float.class);
        shape=loader.loadClass(GRAPHICS+"Shape");
        setShape=PixelReflect.method(scope,"setShape",shape);
        setClip=PixelReflect.method(scope,"setClip",boolean.class);
        Class<?> path=loader.loadClass(GRAPHICS+"AndroidPath");
        newPath=PixelReflect.constructorAccepting(path,Path.class);
        newOutline=PixelReflect.constructorAccepting(loader.loadClass(GRAPHICS+"Outline$Generic"),path);
    }

    // Compose observes the state read in this block and updates the layer without
    // recomposing Media or moving the keyguard clock, notifications or unlock icon.
    final class Binding {
        private final Object revision, block;
        private int generation, requested, width, height, x, y, radius;
        private Object mask;
        final SceneLayout.Anchor anchor=new SceneLayout.Anchor();
        int applied, opacity=255;
        void fade(int alpha) {
            if (failed || setAlpha==null || opacity==alpha) return;
            opacity=alpha;
            try { write.invoke(revision,(float)++generation); }
            catch (Throwable ignored) { opacity=255; }
        }
        boolean ready, failed;

        Binding() throws Exception {
            revision=newState.newInstance(0f);
            block=Proxy.newProxyInstance(function.getClassLoader(),new Class<?>[]{function},(p,m,a) -> {
                switch (m.getName()) {
                    case "hashCode": return System.identityHashCode(p);
                    case "equals": return p==a[0];
                    case "toString": return "LockscreenMediaLayer";
                    case "invoke": apply(a[0]); return unit;
                    default: return null;
                }
            });
        }

        Object wrap(Object modifier) throws Exception { return layer.invoke(null,modifier,block); }

        private void apply(Object scope) {
            try {
                read.invoke(revision);
                if (failed) {
                    if (setAlpha!=null) setAlpha.invoke(scope,1f);
                    translate.invoke(scope,0f);
                    setClip.invoke(scope,false);
                    applied=0;
                    return;
                }
                if (mask!=null) {
                    setShape.invoke(scope,mask);
                    setClip.invoke(scope,true);
                } else setClip.invoke(scope,false);
                translate.invoke(scope,(float)requested);
                if (setAlpha!=null) setAlpha.invoke(scope,opacity/255f);
                applied=requested;
                ready=true;
            } catch (Throwable t) {
                failed=true;
                try {
                    translate.invoke(scope,0f);
                    setClip.invoke(scope,false);
                    if (setAlpha!=null) setAlpha.invoke(scope,1f);
                } catch (Throwable ignored) {}
                applied=0;
            }
        }

        private Object cutout(int w,int h,int cx,int cy,int r) throws Exception {
            Path path=new Path();
            path.addRect(0,0,w,h,Path.Direction.CW);
            Path hole=new Path();
            hole.addCircle(cx,cy,r,Path.Direction.CW);
            if (!path.op(hole,Path.Op.DIFFERENCE)) throw new IllegalStateException("sensor cutout");
            Object outline=newOutline.newInstance(newPath.newInstance(path));
            return Proxy.newProxyInstance(shape.getClassLoader(),new Class<?>[]{shape},(p,m,a) -> {
                switch (m.getName()) {
                    case "hashCode": return System.identityHashCode(p);
                    case "equals": return p==a[0];
                    case "toString": return "LockscreenSensorCutout";
                    default: return outline;
                }
            });
        }

        void move(int dy,int w,int h,int cx,int cy,int r) {
            if (failed || !ready || dy==requested && (dy==0 ||
                    width==w && height==h && x==cx && y==cy && radius==r)) return;
            try {
                mask=dy>0 && r>0 ? cutout(w,h,cx,cy,r) : null;
                requested=dy;
                width=w; height=h; x=cx; y=cy; radius=r;
                write.invoke(revision,(float)++generation);
            } catch (Throwable t) {
                failed=true;
                mask=null;
                requested=0;
                try { write.invoke(revision,(float)++generation); } catch (Throwable ignored) {}
            }
        }
        void reset() { fade(255); move(0,0,0,0,0,0); }
    }
}
