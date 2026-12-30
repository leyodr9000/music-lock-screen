package com.os4.musiccover.pixel;

import android.graphics.*;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.List;

/** Color only the lock card background and the two shortcut contents.
 * The host owns Compose and its snapshot state. No MediaDataModel writes. */
final class SceneColors {
    private final Method decorate,read,write,draw,context,canvas,size,internalGetter;
    private final Field internal;
    private final Constructor<?> state;
    private final Class<?> function;
    private final Object unit, defaultModifier;
    final Filter art,buttons;

    SceneColors(ClassLoader loader) throws Exception {
        function=loader.loadClass("kotlin.jvm.functions.Function1");
        unit=PixelReflect.field(loader.loadClass("kotlin.Unit"),"INSTANCE").get(null);
        Class<?> modifier=loader.loadClass("androidx.compose.ui.Modifier");
        defaultModifier=resolveDefaultModifier(loader,modifier);
        decorate=PixelReflect.method(loader.loadClass("androidx.compose.ui.draw.DrawModifierKt"),
                "drawWithContent",modifier,function);
        Class<?> value=loader.loadClass("androidx.compose.runtime.ParcelableSnapshotMutableFloatState");
        state=value.getDeclaredConstructor(float.class);
        state.setAccessible(true);
        read=PixelReflect.method(value,"getFloatValue");
        write=PixelReflect.method(value,"setFloatValue",float.class);
        Class<?> scope=loader.loadClass("androidx.compose.ui.node.LayoutNodeDrawScope");
        draw=PixelReflect.method(scope,"drawContent");
        context=PixelReflect.method(scope,"getDrawContext");
        canvas=PixelReflect.method(context.getReturnType(),"getCanvas");
        size=PixelReflect.methodStartingWith(scope,"getSize",long.class);
        Class<?> androidCanvas=loader.loadClass("androidx.compose.ui.graphics.AndroidCanvas");
        internal=PixelReflect.optionalField(androidCanvas,"internalCanvas");
        internalGetter=internal==null ? PixelReflect.method(androidCanvas,"getInternalCanvas") : null;
        art=new Filter();
        buttons=new Filter();
    }

    private static Object resolveDefaultModifier(ClassLoader loader,Class<?> modifier) {
        try { return PixelReflect.field(modifier,"Companion").get(null); }
        catch (ReflectiveOperationException ignored) {}
        try {
            Class<?> companion=loader.loadClass("androidx.compose.ui.Modifier$Companion");
            return PixelReflect.field(companion,"$$INSTANCE").get(null);
        } catch (ReflectiveOperationException ignored) {}
        return null;
    }

    final class Filter {
        private final Paint paint=new Paint();
        private final Object revision,block;
        private int color,weight,generation,wraps,draws;
        private boolean failed;
        boolean installed;
        int parents,children,hits;
        String stage="resolve";
        void failedAt(String step,Throwable t) {
            stage=step+"-"+t.getClass().getSimpleName();
        }
        private WeakReference<Object> last=new WeakReference<>(null),result=new WeakReference<>(null);

        Filter() throws Exception {
            revision=state.newInstance(0f);
            block=Proxy.newProxyInstance(function.getClassLoader(),new Class<?>[]{function},(p,m,args)->{
                switch (m.getName()) {
                    case "hashCode": return System.identityHashCode(p);
                    case "equals": return p==args[0];
                    case "toString": return "MusicLockScreenColor";
                    case "invoke": render(args[0]); return unit;
                    default: return null;
                }
            });
        }

        Object[] wrap(List<?> args,int index) { return wrap(args,index,-1); }

        Object[] wrap(List<?> args,int index,int defaultMaskSlot) {
            if (failed) return null;
            boolean defaulted=isDefaulted(args,index,defaultMaskSlot);
            Object source=resolveSource(args,index,defaulted,defaultModifier);
            if (source==null) return null;
            try {
                Object wrapped=result.get();
                if (source==wrapped) return null;
                if (last.get()!=source || wrapped==null) {
                    wrapped=decorate.invoke(null,source,block);
                    last=new WeakReference<>(source);
                    result=new WeakReference<>(wrapped);
                }
                wraps++;
                return replaceArg(args,index,defaultMaskSlot,defaulted,wrapped);
            } catch (Throwable t) { failed=true; return null; }
        }

        private void render(Object scope) throws Throwable {
            int save=-1;
            Canvas c=null;
            try {
                read.invoke(revision);
                if (!failed && weight>0) {
                    Object holder=canvas.invoke(context.invoke(scope));
                    c=(Canvas)(internal!=null ? internal.get(holder) : internalGetter.invoke(holder));
                    long dimensions=(long)size.invoke(scope);
                    float w=Float.intBitsToFloat((int)(dimensions>>>32)),h=Float.intBitsToFloat((int)dimensions);
                    if (w>0 && h>0 && w<=8192 && h<=8192) {
                        save=c.saveLayer(0,0,w,h,paint);
                        draws++;
                    }
                }
            } catch (Throwable unavailable) { failed=true; }
            try { draw.invoke(scope); }
            catch (InvocationTargetException error) { throw error.getCause(); }
            finally { if (save>=0) c.restoreToCount(save); }
        }

        void apply(int rgb,int alpha) {
            if (!installed || failed || weight==alpha && (alpha==0 || color==rgb)) return;
            weight=alpha;
            color=rgb;
            try {
                paint.setColorFilter(alpha==0 ? null : this==art
                        ? new BlendModeColorFilter((rgb&0xffffff)|(alpha<<24),BlendMode.SRC_ATOP)
                        : PixelDock.shortcutFilter(rgb,alpha/255f));
                write.invoke(revision,(float)++generation);
            } catch (Throwable t) { failed=true; }
        }

        String status() {
            return (failed?"failed":installed?"hooked":"missing")+"/"+wraps+"/"+draws+"/"+weight
                    +"["+stage+",p="+parents+",c="+children+",hits="+hits+"]";
        }
    }

    void update(int surface,int alpha,int accent,int weight) {
        art.apply(surface,alpha);
        buttons.apply(accent,weight);
    }

    String status() { return "cardFilter="+art.status()+" keyFilter="+buttons.status(); }

    static boolean isDefaulted(List<?> args,int index,int defaultMaskSlot) {
        return defaultMaskSlot>=0 && index<31 && defaultMaskSlot<args.size()
                && args.get(defaultMaskSlot) instanceof Integer mask && (mask&(1<<index))!=0;
    }

    static Object resolveSource(List<?> args,int index,boolean defaulted,Object fallback) {
        Object source=args.get(index);
        if (source!=null) return source;
        return defaulted ? fallback : null;
    }

    static Object[] replaceArg(List<?> args,int index,int defaultMaskSlot,boolean defaulted,Object wrapped) {
        Object[] copy=args.toArray();
        copy[index]=wrapped;
        if (defaulted) {
            copy[defaultMaskSlot]=((Integer)args.get(defaultMaskSlot)) & ~(1<<index);
        }
        return copy;
    }
}
