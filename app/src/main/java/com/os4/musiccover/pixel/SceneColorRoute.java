package com.os4.musiccover.pixel;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/** Match Kotlin value-class suffixes and varying Compose change/default masks.
 * Never match a lambda, a default-argument bridge or an arbitrary drawing call. */
final class SceneColorRoute {
    final Method method;
    final int slot;
    final int defaultMaskSlot;
    private SceneColorRoute(Method method,int slot,int composer) {
        this.method=method;
        this.slot=slot;
        // Compose appends one changed mask per ten arguments, then optional
        // default masks. Restrict this to the static Expandable overloads.
        int firstDefault=composer+1+(composer+9)/10;
        defaultMaskSlot=Modifier.isStatic(method.getModifiers()) && slot>=0 && slot<31
                && method.getParameterCount()==firstDefault+1
                ? firstDefault : -1;
    }

    boolean defaultModifier(List<?> args) {
        return method.getName().startsWith("Expandable") && args.size()==method.getParameterCount()
                && SceneColors.isDefaulted(args,slot,defaultMaskSlot);
    }

    Object[] replaceModifier(List<?> args,Object wrapped) {
        return SceneColors.replaceArg(args,slot,defaultMaskSlot,defaultModifier(args),wrapped);
    }

    static List<SceneColorRoute> find(Class<?> owner,String name,Class<?> parameter,Class<?> composer) {
        List<SceneColorRoute> result=new ArrayList<>();
        for (Method method:owner.getDeclaredMethods()) {
            String actual=method.getName();
            if (!actual.equals(name) && !(actual.startsWith(name+"-") && actual.indexOf('$')<0)) continue;
            if (method.getReturnType()!=void.class || Modifier.isAbstract(method.getModifiers())
                    || method.isSynthetic() || method.isBridge()) continue;
            Class<?>[] types=method.getParameterTypes();
            int end=types.length-1;
            while (end>=0 && types[end]==int.class) end--;
            if (end<0 || types[end]!=composer) continue;
            int slot=-1;
            if (parameter!=null) {
                for (int i=0;i<end;i++) if (types[i]==parameter) {
                    if (slot>=0) { slot=-1; break; }
                    slot=i;
                }
                if (slot<0) continue;
            }
            result.add(new SceneColorRoute(method,slot,end));
        }
        return result;
    }
}
