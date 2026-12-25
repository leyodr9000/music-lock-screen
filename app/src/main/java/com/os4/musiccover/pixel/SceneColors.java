package com.os4.musiccover.pixel;

import android.graphics.*;
import java.lang.ref.WeakReference;
import java.lang.reflect.*;
import java.util.List;

/** Color only the lock card background and the two shortcut contents.
 * The host owns Compose and its snapshot state. No MediaDataModel writes. */
final class SceneColors {
    private final Method decorate,read,write,draw,context,canvas,size;
    private final Field internal;
    private final Constructor<?> state;
    private final Class<?> function;
    private final Object unit;
    final Filter art,buttons;
    private SceneLayer.Binding shortcuts;
    private Method then;
    private Object prefix;

    SceneColors(ClassLoader loader) throws Exception {
        function=loader.loadClass("kotlin.jvm.functions.Function1");
        unit=loader.loadClass("kotlin.Unit").getField("INSTANCE").get(null);
        decorate=loader.loadClass("androidx.compose.ui.draw.DrawModifierKt").getDeclaredMethod(
                "drawWithContent",loader.loadClass("androidx.compose.ui.Modifier"),function);
        Class<?> value=loader.loadClass("androidx.compose.runtime.ParcelableSnapshotMutableFloatState");
        state=value.getDeclaredConstructor(float.class);
        state.setAccessible(true);
        read=value.getDeclaredMethod("getFloatValue");
        write=value.getDeclaredMethod("setFloatValue",float.class);
        Class<?> scope=loader.loadClass("androidx.compose.ui.node.LayoutNodeDrawScope");
        draw=scope.getDeclaredMethod("drawContent");
        context=scope.getDeclaredMethod("getDrawContext");
        canvas=context.getReturnType().getDeclaredMethod("getCanvas");
        size=scope.getDeclaredMethod("getSize-NH-jbRc");
        internal=loader.loadClass("androidx.compose.ui.graphics.AndroidCanvas").getDeclaredField("internalCanvas");
        internal.setAccessible(true);
        for (Method m:new Method[]{decorate,read,write,draw,context,canvas,size}) m.setAccessible(true);
        art=new Filter();
        buttons=new Filter();
        // Prepend the transform to move touch handling along with the drawing.
        // Never translate the Scene root, media layer or sensor.
        try {
            Class<?> modifier=loader.loadClass("androidx.compose.ui.Modifier");
            SceneLayer layer=new SceneLayer(loader,modifier,function,unit);
            then=modifier.getDeclaredMethod("then",modifier);
            then.setAccessible(true);
            SceneLayer.Binding binding=layer.new Binding();
            prefix=binding.wrap(modifier.getField("Companion").get(null));
            shortcuts=binding;
        } catch (ReflectiveOperationException unavailable) { prefix=null; }
    }

    void moveShortcuts(int dy,float opacity) {
        if (shortcuts==null) return;
        shortcuts.fade(Math.round(255*opacity));
        shortcuts.move(dy,0,0,0,0,0);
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

        Object[] wrap(List<?> args,int index) {
            Object source=args.get(index);
            if (source==null || failed) return null;
            try {
                Object wrapped=result.get();
                if (source==wrapped) return null;
                if (last.get()!=source || wrapped==null) {
                    wrapped=decorate.invoke(null,source,block);
                    if (this==buttons && prefix!=null) wrapped=then.invoke(prefix,wrapped);
                    last=new WeakReference<>(source);
                    result=new WeakReference<>(wrapped);
                }
                Object[] copy=args.toArray();
                copy[index]=wrapped;
                wraps++;
                return copy;
            } catch (Throwable t) { failed=true; return null; }
        }

        private void render(Object scope) throws Throwable {
            int save=-1;
            Canvas c=null;
            try {
                read.invoke(revision);
                if (!failed && weight>0) {
                    c=(Canvas)internal.get(canvas.invoke(context.invoke(scope)));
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
}
