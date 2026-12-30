package com.os4.musiccover.pixel;

import com.os4.musiccover.SystemColors;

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
    private final Object unit, emptyModifier;
    final Filter art,buttons;
    private final SceneMedia scene;
    private int keptSides;
    private float middle;
    private SceneLayer.Binding shortcuts;
    private Method then;
    private Object prefix;

    SceneColors(ClassLoader loader,SceneMedia scene) throws Exception {
        this.scene=scene;
        function=loader.loadClass("kotlin.jvm.functions.Function1");
        unit=PixelReflect.field(loader.loadClass("kotlin.Unit"),"INSTANCE").get(null);
        Class<?> modifier=loader.loadClass("androidx.compose.ui.Modifier");
        emptyModifier=resolveDefaultModifier(loader,modifier);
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
        // Prepend the transform to move touch handling along with the drawing.
        // Never translate the Scene root, media layer or sensor.
        try {
            if (emptyModifier==null) return;
            SceneLayer layer=new SceneLayer(loader,modifier,function,unit);
            then=modifier.getDeclaredMethod("then",modifier);
            then.setAccessible(true);
            SceneLayer.Binding binding=layer.new Binding();
            prefix=binding.wrap(emptyModifier);
            shortcuts=binding;
        } catch (ReflectiveOperationException unavailable) { prefix=null; }
    }

    void moveShortcuts(int dy,float opacity) {
        if (shortcuts==null) return;
        shortcuts.fade(Math.round(255*opacity));
        shortcuts.move(dy,0,0,0,0,0);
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
        private int color,weight,generation,wraps,draws,defaults,missing;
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
            block=callback(scope -> render(scope,Float.NaN));
        }

        private interface Action { void run(Object value) throws Throwable; }

        private Object callback(Action action) {
            return Proxy.newProxyInstance(function.getClassLoader(),new Class<?>[]{function},(p,m,args)->{
                switch (m.getName()) {
                    case "hashCode": return System.identityHashCode(p);
                    case "equals": return p==args[0];
                    case "toString": return "MusicLockScreenColor";
                    case "invoke": action.run(args[0]); return unit;
                    default: return null;
                }
            });
        }

        // Compose may pass the very same Modifier to both shortcuts. Keep the
        // measured position on each decoration, never on that shared Modifier.
        private final class Shortcut {
            float x=Float.NaN;
            void placed(Object coordinates) {
                float next=scene.shortcutCenter(coordinates);
                boolean changed=SystemColors.keepShortcut(keptSides,x,middle)
                        !=SystemColors.keepShortcut(keptSides,next,middle);
                x=next;
                if (changed && weight>0) invalidate();
            }
            Object wrap(Object source) throws ReflectiveOperationException {
                Object placed=scene.observeShortcut(source,callback(this::placed));
                Object result=decorate.invoke(null,placed,callback(scope -> render(scope,x)));
                return prefix==null ? result : then.invoke(prefix,result);
            }
        }

        private void invalidate() {
            try { write.invoke(revision,(float)++generation); }
            catch (ReflectiveOperationException | RuntimeException ignored) { failed=true; }
        }

        Object[] wrap(List<?> args,SceneColorRoute route) {
            if (failed) return null;
            // Pixel supplies null with the default bit set. Supply the same
            // empty Modifier Compose would select, then clear only that bit.
            boolean useDefault=this==buttons && route.defaultModifier(args);
            Object source=resolveSource(args,route.slot,useDefault,emptyModifier);
            if (source==null) { missing++; return null; }
            try {
                Object wrapped=result.get();
                if (source==wrapped) return null;
                if (this==buttons || last.get()!=source || wrapped==null) {
                    wrapped=this==buttons ? new Shortcut().wrap(source) : decorate.invoke(null,source,block);
                    last=new WeakReference<>(source);
                    result=new WeakReference<>(wrapped);
                }
                Object[] copy=route.replaceModifier(args,wrapped);
                if (useDefault) defaults++;
                wraps++;
                return copy;
            } catch (Throwable t) { failedAt("wrap",t); failed=true; return null; }
        }

        private void render(Object scope,float x) throws Throwable {
            int save=-1;
            Canvas c=null;
            try {
                read.invoke(revision);
                if (!failed && weight>0 && (this!=buttons || !SystemColors.keepShortcut(keptSides,x,middle))) {
                    Object holder=canvas.invoke(context.invoke(scope));
                    c=(Canvas)(internal!=null ? internal.get(holder) : internalGetter.invoke(holder));
                    long dimensions=(long)size.invoke(scope);
                    float w=Float.intBitsToFloat((int)(dimensions>>>32)),h=Float.intBitsToFloat((int)dimensions);
                    if (w>0 && h>0 && w<=8192 && h<=8192) {
                        save=c.saveLayer(0,0,w,h,paint);
                        draws++;
                    }
                }
            } catch (Throwable unavailable) { failedAt("render",unavailable); failed=true; }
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
                    +"["+stage+",p="+parents+",c="+children+",hits="+hits
                    +",defaults="+defaults+",missing="+missing+"]";
        }
    }

    void update(int surface,int alpha,int accent,int weight,int mask,float center) {
        int sides=mask&SystemColors.SHORTCUTS;
        if (keptSides!=sides || middle!=center) {
            keptSides=sides;
            middle=center;
            if (buttons.installed && buttons.weight>0) buttons.invalidate();
        }
        art.apply(surface,alpha);
        buttons.apply(accent,weight);
    }

    String status() { return "cardFilter="+art.status()+" keyFilter="+buttons.status(); }

    static boolean isDefaulted(List<?> args,int index,int defaultMaskSlot) {
        return defaultMaskSlot>=0 && index<31 && defaultMaskSlot<args.size()
                && args.get(defaultMaskSlot) instanceof Integer mask && (mask&(1<<index))!=0;
    }

    static Object resolveSource(List<?> args,int index,boolean defaulted,Object fallback) {
        return defaulted ? fallback : args.get(index);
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
