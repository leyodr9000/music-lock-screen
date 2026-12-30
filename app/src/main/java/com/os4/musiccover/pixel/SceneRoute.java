package com.os4.musiccover.pixel;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

/** Media() has two overloads with a different leading parameter on Android 17. */
final class SceneRoute {
    final Method method;
    final int behaviorIndex, locationIndex;

    private SceneRoute(Method method,int behaviorIndex,int locationIndex) {
        this.method=method;
        this.behaviorIndex=behaviorIndex;
        this.locationIndex=locationIndex;
    }

    // Compose now emits two change masks on some builds. Only the lock media
    // signature with the known model, behavior and modifier slots is safe to wrap.
    static Method carousel(Class<?> owner,Class<?> model,Class<?> behavior,Class<?> modifier,
                           Class<?> composer) throws NoSuchMethodException {
        Method found=null;
        for (SceneColorRoute candidate:SceneColorRoute.find(owner,"CardCarousel",modifier,composer)) {
            Method method=candidate.method;
            Class<?>[] args=method.getParameterTypes();
            if (!method.getName().equals("CardCarousel") || candidate.slot!=4
                    || args[0]!=model || args[2]!=behavior || args.length<12 || args[10]!=composer) continue;
            if (found!=null) throw new NoSuchMethodException("Ambiguous CardCarousel");
            found=method;
        }
        if (found==null) throw new NoSuchMethodException("CardCarousel");
        return found;
    }

    static SceneRoute resolve(Method method,Class<?> behavior,Class<?> location) {
        if (!method.getName().equals("Media") || !location.isEnum()) return null;
        Class<?>[] types=method.getParameterTypes();
        int key=-1, place=-1;
        for (int i=0;i<types.length;i++) {
            if (types[i]==behavior) {
                if (key!=-1) return null;
                key=i;
            }
            if (types[i]==location) {
                if (place!=-1) return null;
                place=i;
            }
        }
        return key<0 || place<0 ? null : new SceneRoute(method,key,place);
    }

    boolean lockscreen(List<?> args) {
        return args.get(locationIndex) instanceof Enum<?> value && "LOCKSCREEN".equals(value.name());
    }

    /** Matches CardCarousel overloads across uwu-17.0, uwu-17.2, and Pixel 17 regardless of R8 arity. */
    static final class Carousel {
        final Method method;
        final int vmIndex, behaviorIndex, modifierIndex;

        private Carousel(Method method, int vmIndex, int behaviorIndex, int modifierIndex) {
            this.method = method;
            this.vmIndex = vmIndex;
            this.behaviorIndex = behaviorIndex;
            this.modifierIndex = modifierIndex;
        }

        static List<Carousel> resolveCarousels(Class<?> owner, Class<?> vm, Class<?> behavior,
                                               Class<?> modifier, Class<?> composer) {
            List<Carousel> out = new ArrayList<>();
            List<Carousel> syntheticFallback = new ArrayList<>();
            for (Method m : owner.getDeclaredMethods()) {
                if (!m.getName().equals("CardCarousel") || m.getReturnType() != void.class) continue;
                if (Modifier.isAbstract(m.getModifiers()) || m.isBridge()) continue;
                Class<?>[] types = m.getParameterTypes();
                int end = types.length - 1;
                while (end >= 0 && types[end] == int.class) end--;
                if (end == types.length - 1 || end < 0 || types[end] != composer) continue;
                int vmIdx = -1, behaviorIdx = -1, modIdx = -1;
                boolean valid = true;
                for (int i = 0; i < end; i++) {
                    Class<?> t = types[i];
                    if (t == vm) {
                        if (vmIdx != -1) { valid = false; break; }
                        vmIdx = i;
                    } else if (t == behavior) {
                        if (behaviorIdx != -1) { valid = false; break; }
                        behaviorIdx = i;
                    } else if (t == modifier) {
                        if (modIdx != -1) { valid = false; break; }
                        modIdx = i;
                    }
                }
                if (valid && vmIdx >= 0 && behaviorIdx >= 0 && modIdx >= 0) {
                    Carousel match = new Carousel(m, vmIdx, behaviorIdx, modIdx);
                    if (m.isSynthetic()) syntheticFallback.add(match);
                    else out.add(match);
                }
            }
            return out.isEmpty() ? syntheticFallback : out;
        }
    }
}
