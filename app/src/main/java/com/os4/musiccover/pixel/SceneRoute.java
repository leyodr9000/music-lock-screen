package com.os4.musiccover.pixel;

import java.lang.reflect.Method;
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
}
