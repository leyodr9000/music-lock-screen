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
    private static final long RETRY_NS=1_000_000_000L;
    final Class<?> keyguardViewModel;
    final Method visibility;
    final List<SceneRoute.Carousel> carousels;
    final List<SceneRoute> routes=new ArrayList<>(2);
    private int visibilityCalls, locationCalls, lockCalls, carouselCalls, boundCalls;
    int installedRoutes;
    Runnable requestFrame;
    private final StateProperty visibilityProp, cardsProp, indexProp, carouselVisibleProp;
    private final Method positioned, attached, bounds, modifierThen, behaviorGetter;
    private final java.lang.reflect.Constructor<?> positionedCtor;
    private final boolean boundsTakesClip;
    private final Field behavior, left, top, right, bottom;
    private final ArrayList<WeakReference<Object>> keyguardOwners=new ArrayList<>(4);
    private final CardAccess cardAccess;
    private final Field visibleFunction,receiver;
    private final SceneCardData indexedCard;
    private final Class<?> indexedType;
    private final Class<?> function;
    private final Object unit;
    private final ArrayList<Slot> slots=new ArrayList<>(4);
    private boolean warned;
    private SceneLayer layer;
    private Slot currentSlot;
    private boolean controlling;
    private String lastVisValue="?";
    String label="", pkg="", reason="no-lock-media";
    int count, current;
    MediaSession.Token selected;
    Bitmap art;

    private static Class<?> optionalClass(ClassLoader loader, String name) {
        try { return loader.loadClass(name); }
        catch (ClassNotFoundException ignored) { return null; }
    }

    /** Reads a Compose/Kotlin property via getter, $delegate (State or ReadOnlyProperty), or plain field. */
    static final class StateProperty {
        private static final class DelegateReader {
            final Class<?> type;
            final Method method;
            final int arity;
            final Field innerField;
            final Method innerGetter;

            DelegateReader(Class<?> type, Method method, int arity, Field innerField, Method innerGetter) {
                this.type=type;
                this.method=method;
                this.arity=arity;
                this.innerField=innerField;
                this.innerGetter=innerGetter;
            }
        }

        final Method getter;
        final Field delegateField, plainField;
        private final Method stateGetValue;
        private final Class<?> stateInterface;
        private final Object kPropertyProxy;
        private volatile DelegateReader cachedReader;
        private Class<?> unresolvedType;
        private long retryAt;
        final String source;

        private StateProperty(Method getter, Field delegateField, Field plainField,
                              Method stateGetValue, Class<?> stateInterface, Object kPropertyProxy,
                              String source) {
            this.getter=getter;
            this.delegateField=delegateField;
            this.plainField=plainField;
            this.stateGetValue=stateGetValue;
            this.stateInterface=stateInterface;
            this.kPropertyProxy=kPropertyProxy;
            this.source=source;
        }

        private static StateProperty none() {
            return new StateProperty(null,null,null,null,null,null,"none");
        }

        static StateProperty resolve(Class<?> owner, String getterName, String delegateName,
                                     String plainName, Class<?> stateInterface) {
            return resolve(owner,getterName,delegateName,plainName,stateInterface,null);
        }

        static StateProperty resolve(Class<?> owner, String getterName, String delegateName,
                                     String plainName, Class<?> stateInterface, Object kPropertyProxy) {
            if (owner==null) return none();
            if (getterName!=null) {
                Method m=PixelReflect.optionalMethod(owner,getterName);
                if (m!=null) return new StateProperty(m,null,null,null,stateInterface,kPropertyProxy,"method");
            }
            if (delegateName!=null) {
                Field df=PixelReflect.optionalField(owner,delegateName);
                if (df!=null) {
                    Method gv=PixelReflect.optionalMethod(df.getType(),"getValue");
                    if (gv==null && stateInterface!=null) {
                        gv=PixelReflect.optionalMethod(stateInterface,"getValue");
                    }
                    return new StateProperty(null,df,null,gv,stateInterface,kPropertyProxy,"delegate");
                }
            }
            if (plainName!=null) {
                Field pf=PixelReflect.optionalField(owner,plainName);
                if (pf!=null) return new StateProperty(null,null,pf,null,stateInterface,kPropertyProxy,"field");
            }
            return none();
        }

        boolean isAvailable() { return getter!=null || delegateField!=null || plainField!=null; }

        private static Method findMethodWithArity(Class<?> type, String name, int arity) {
            Method fallback=null;
            for (Class<?> c=type; c!=null && c!=Object.class; c=c.getSuperclass()) {
                for (Method m:c.getDeclaredMethods()) {
                    if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                    if (!m.getName().equals(name) || m.getParameterCount()!=arity) continue;
                    m.setAccessible(true);
                    if (!m.isBridge() && !java.lang.reflect.Modifier.isAbstract(m.getModifiers())) return m;
                    if (fallback==null) fallback=m;
                }
            }
            for (Method m:type.getMethods()) {
                if (java.lang.reflect.Modifier.isStatic(m.getModifiers())) continue;
                if (!m.getName().equals(name) || m.getParameterCount()!=arity) continue;
                m.setAccessible(true);
                if (!m.isBridge() && !java.lang.reflect.Modifier.isAbstract(m.getModifiers())) return m;
                if (fallback==null) fallback=m;
            }
            return fallback;
        }

        private Object invokeTwoArg(Method m, Object state, Object instance) throws ReflectiveOperationException {
            Class<?>[] params=m.getParameterTypes();
            if (params[0].isPrimitive()) throw new IllegalArgumentException("primitive receiver");
            Object first=(instance==null || params[0].isInstance(instance)) ? instance : null;
            Object second=(kPropertyProxy!=null && params[1].isInstance(kPropertyProxy)) ? kPropertyProxy : null;
            return m.invoke(state,first,second);
        }

        private DelegateReader findInnerStateField(Object state, Object instance) {
            for (Class<?> c=state.getClass(); c!=null && c!=Object.class; c=c.getSuperclass()) {
                for (Field f:c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getName().equals("this$0")) continue;
                    Class<?> ft=f.getType();
                    if (ft.isPrimitive() || ft.isArray() || ft.isEnum()
                            || ft==String.class || ft==Class.class
                            || ft==Boolean.class || ft==Character.class
                            || Number.class.isAssignableFrom(ft)) continue;
                    try {
                        f.setAccessible(true);
                        Object inner=f.get(state);
                        if (inner==null || inner==state || inner==instance) continue;
                        Method ig=findMethodWithArity(inner.getClass(),"getValue",0);
                        if (ig==null) ig=findMethodWithArity(inner.getClass(),"getIntValue",0);
                        if (ig==null && stateInterface!=null && stateInterface.isInstance(inner)) {
                            ig=PixelReflect.optionalMethod(stateInterface,"getValue");
                        }
                        if (ig!=null) return new DelegateReader(state.getClass(),null,-1,f,ig);
                    } catch (IllegalAccessException ignored) {}
                }
            }
            return null;
        }

        private Object readDelegate(Object state, Object instance) throws ReflectiveOperationException {
            Class<?> cls=state.getClass();
            if (cls==unresolvedType && System.nanoTime()-retryAt<0) return null;
            unresolvedType=null;
            DelegateReader reader=cachedReader;
            if (reader!=null && reader.type==cls) {
                if (reader.arity==0) return reader.method.invoke(state);
                if (reader.arity==2) {
                    try { return invokeTwoArg(reader.method,state,instance); }
                    catch (Throwable ignored) { cachedReader=null; }
                } else if (reader.arity==-1) {
                    Object inner=reader.innerField.get(state);
                    if (inner!=null && reader.innerGetter.getDeclaringClass().isInstance(inner)) {
                        return reader.innerGetter.invoke(inner);
                    }
                    cachedReader=null;
                }
            }
            // 1. 0-arg getValue() (Compose State)
            if (stateGetValue!=null && stateGetValue.getDeclaringClass().isInstance(state)) {
                cachedReader=new DelegateReader(cls,stateGetValue,0,null,null);
                return stateGetValue.invoke(state);
            }
            Method m0=findMethodWithArity(cls,"getValue",0);
            if (m0!=null) {
                cachedReader=new DelegateReader(cls,m0,0,null,null);
                return m0.invoke(state);
            }
            // 2. 0-arg getIntValue() (Compose IntState)
            Method mi=findMethodWithArity(cls,"getIntValue",0);
            if (mi!=null) {
                cachedReader=new DelegateReader(cls,mi,0,null,null);
                return mi.invoke(state);
            }
            // 3. 2-arg getValue(thisRef, property) (kotlin.properties.ReadOnlyProperty from Hydrator)
            Method m2=findMethodWithArity(cls,"getValue",2);
            if (m2!=null) {
                try {
                    Object value=invokeTwoArg(m2,state,instance);
                    cachedReader=new DelegateReader(cls,m2,2,null,null);
                    return value;
                } catch (Throwable ignored) {}
            }
            // 4. 1-hop captured State field inside ReadOnlyProperty lambda
            DelegateReader innerReader=findInnerStateField(state,instance);
            if (innerReader!=null) {
                Object inner=innerReader.innerField.get(state);
                if (inner!=null && innerReader.innerGetter.getDeclaringClass().isInstance(inner)) {
                    cachedReader=innerReader;
                    return innerReader.innerGetter.invoke(inner);
                }
            }
            unresolvedType=cls;
            retryAt=System.nanoTime()+RETRY_NS;
            return null;
        }

        Object read(Object instance) throws ReflectiveOperationException {
            if (instance==null) return null;
            if (getter!=null) return getter.invoke(instance);
            if (delegateField!=null) {
                Object state=delegateField.get(instance);
                return state==null ? null : readDelegate(state,instance);
            }
            if (plainField!=null) return plainField.get(instance);
            return null;
        }
    }

    /** Resolves fields/getters lazily so R8 vertical class merging cannot abort Scene init. */
    static final class CardAccess {
        private final Class<?> sessionModel, dataModel, loadedIcon;
        // Resolve structural information once. Fields typed as Object can be
        // empty on first composition, so retry value-based probes after a delay.
        private final java.util.Map<Class<?>,Long> missingData=new java.util.HashMap<>();
        private final java.util.Map<Class<?>,Boolean> directData=new java.util.HashMap<>();
        private final java.util.Map<Class<?>,java.lang.reflect.AccessibleObject> iconReaders=new java.util.HashMap<>();

        private boolean isDirectData(Class<?> cls) {
            Boolean known=directData.get(cls);
            if (known==null) directData.put(cls,known=looksLikeDataModel(cls));
            return known;
        }
        private final Method cardTitleGetter, cardBackgroundGetter, sessionPackageGetter;
        private final java.util.WeakHashMap<Class<?>, PageFields> pageCache=new java.util.WeakHashMap<>();
        private final java.util.WeakHashMap<Class<?>, Field> dataFieldCache=new java.util.WeakHashMap<>();
        private final java.util.WeakHashMap<Class<?>, SourceFields> sourceCache=new java.util.WeakHashMap<>();

        private static final class PageFields {
            final Field titleField, markedField, sessionField;
            final Method titleGetter, backgroundGetter;
            final long retryAt;
            PageFields(Field titleField, Method titleGetter, Method backgroundGetter,
                       Field markedField, Field sessionField, boolean sessionResolved) {
                this.titleField=titleField;
                this.titleGetter=titleGetter;
                this.backgroundGetter=backgroundGetter;
                this.markedField=markedField;
                this.sessionField=sessionField;
                this.retryAt=sessionResolved ? 0 : System.nanoTime()+RETRY_NS;
            }
        }

        private static final class SourceFields {
            final Field tokenField, packageField, backgroundField;
            final Method tokenGetter, packageGetter, backgroundGetter;
            SourceFields(Class<?> cls) {
                Field tf=PixelReflect.optionalField(cls,"token");
                if (tf==null) tf=findUniqueFieldByType(cls,MediaSession.Token.class);
                this.tokenField=tf;
                this.tokenGetter=PixelReflect.optionalMethod(cls,"getToken");
                Field pf=PixelReflect.optionalField(cls,"packageName");
                this.packageField=pf!=null && String.class.isAssignableFrom(pf.getType()) ? pf : null;
                Method pg=PixelReflect.optionalMethod(cls,"getPackageName");
                this.packageGetter=pg!=null && String.class.isAssignableFrom(pg.getReturnType()) ? pg : null;
                this.backgroundField=PixelReflect.optionalField(cls,"background");
                this.backgroundGetter=PixelReflect.optionalMethod(cls,"getBackground");
            }
        }

        CardAccess(Class<?> cardModel, Class<?> sessionModel, Class<?> dataModel, Class<?> loadedIcon) {
            this.sessionModel=sessionModel;
            this.dataModel=dataModel;
            this.loadedIcon=loadedIcon;
            this.cardTitleGetter=cardModel==null ? null : PixelReflect.optionalMethod(cardModel,"getTitle");
            this.cardBackgroundGetter=cardModel==null ? null : PixelReflect.optionalMethod(cardModel,"getBackground");
            this.sessionPackageGetter=sessionModel==null ? null : PixelReflect.optionalMethod(sessionModel,"getPackageName");
        }

        private static boolean skippableType(Class<?> type) {
            return type==null || type.isPrimitive() || type.isArray() || type.isEnum()
                    || type==Object.class || type==String.class || type==Class.class
                    || type==Boolean.class || type==Character.class
                    || Number.class.isAssignableFrom(type);
        }

        private boolean looksLikeDataModel(Class<?> type) {
            if (skippableType(type)) return false;
            if (dataModel!=null && dataModel.isAssignableFrom(type)) return true;
            Field tf=PixelReflect.optionalField(type,"token");
            if (tf!=null && (MediaSession.Token.class.isAssignableFrom(tf.getType()) || tf.getType()==Object.class)) {
                return true;
            }
            Method tg=PixelReflect.optionalMethod(type,"getToken");
            if (tg!=null && MediaSession.Token.class.isAssignableFrom(tg.getReturnType())) return true;
            return findUniqueFieldByType(type,MediaSession.Token.class)!=null;
        }

        private boolean looksLikeSession(Object owner, Class<?> type, Object value) {
            Class<?> cls=value!=null ? value.getClass() : type;
            if (skippableType(cls)) return false;
            if (sessionModel!=null && sessionModel.isAssignableFrom(cls)) return true;
            if (PixelReflect.optionalField(cls,"$dataModel")!=null) return true;
            if (dataModel!=null && (findUniqueFieldByType(cls,dataModel)!=null
                    || (value!=null && findUniqueFieldByValue(value,dataModel)!=null))) {
                return true;
            }
            if (looksLikeDataModel(cls)) return true;
            for (Class<?> c=cls; c!=null && c!=Object.class; c=c.getSuperclass()) {
                for (Field f:c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getName().equals("this$0")) continue;
                    if (f.getType().isPrimitive() || f.getType().isArray()) continue;
                    if (value!=null) {
                        try {
                            f.setAccessible(true);
                            Object inner=f.get(value);
                            if (inner==value || inner==owner) continue;
                            if (looksLikeDataModel(inner!=null ? inner.getClass() : f.getType())) return true;
                        } catch (IllegalAccessException ignored) {}
                    } else if (looksLikeDataModel(f.getType())) {
                        return true;
                    }
                }
            }
            return false;
        }

        static Field findUniqueFieldByType(Class<?> owner, Class<?> expected) {
            Field match=null;
            for (Class<?> c=owner; c!=null && c!=Object.class; c=c.getSuperclass()) {
                for (Field f:c.getDeclaredFields()) {
                    if (f.isSynthetic() && f.getType()==Object.class) continue;
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (expected.isAssignableFrom(f.getType())) {
                        if (match!=null) return null;
                        f.setAccessible(true);
                        match=f;
                    }
                }
            }
            return match;
        }

        private static Field findUniqueFieldByValue(Object instance, Class<?> expected) {
            Field match=null;
            for (Class<?> c=instance.getClass(); c!=null && c!=Object.class; c=c.getSuperclass()) {
                for (Field f:c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getType().isPrimitive()) continue;
                    try {
                        f.setAccessible(true);
                        Object value=f.get(instance);
                        if (expected.isInstance(value)) {
                            if (match!=null) return null;
                            match=f;
                        }
                    } catch (IllegalAccessException ignored) {}
                }
            }
            return match;
        }

        private Field findSessionFieldHeuristically(Object page) {
            Field match=null;
            for (Class<?> c=page.getClass(); c!=null && c!=Object.class; c=c.getSuperclass()) {
                for (Field f:c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getName().equals("this$0")) continue;
                    if (f.getType().isPrimitive() || f.getType().isArray()) continue;
                    if (f.getType()==String.class || f.getType()==Class.class
                            || f.getType()==Boolean.class || f.getType()==Character.class
                            || Number.class.isAssignableFrom(f.getType()) || f.getType().isEnum()) continue;
                    try {
                        f.setAccessible(true);
                        Object value=f.get(page);
                        if (value==page) continue;
                        if (looksLikeSession(page,f.getType(),value)) {
                            if (match!=null) return null;
                            match=f;
                        }
                    } catch (IllegalAccessException ignored) {}
                }
            }
            return match;
        }

        private Field findDataFieldHeuristically(Object session) {
            Field match=null;
            for (Class<?> c=session.getClass(); c!=null && c!=Object.class; c=c.getSuperclass()) {
                for (Field f:c.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(f.getModifiers())) continue;
                    if (f.getName().equals("this$0")) continue;
                    if (f.getType().isPrimitive() || f.getType().isArray()) continue;
                    if (f.getType()==String.class || f.getType()==Class.class
                            || f.getType()==Boolean.class || f.getType()==Character.class
                            || Number.class.isAssignableFrom(f.getType()) || f.getType().isEnum()) continue;
                    try {
                        f.setAccessible(true);
                        Object value=f.get(session);
                        if (value==session) continue;
                        Class<?> target=value!=null ? value.getClass() : f.getType();
                        if (looksLikeDataModel(target)) {
                            if (match!=null) return null;
                            match=f;
                        }
                    } catch (IllegalAccessException ignored) {}
                }
            }
            return match;
        }

        private synchronized SourceFields sourceFields(Class<?> cls) {
            SourceFields cached=sourceCache.get(cls);
            if (cached!=null) return cached;
            SourceFields created=new SourceFields(cls);
            sourceCache.put(cls,created);
            return created;
        }

        private synchronized PageFields pageFields(Object page) {
            Class<?> cls=page.getClass();
            PageFields cached=pageCache.get(cls);
            if (cached!=null && (cached.retryAt==0 || System.nanoTime()-cached.retryAt<0)) return cached;
            Field titleField=cached!=null ? cached.titleField : PixelReflect.optionalField(cls,"title");
            if (titleField!=null && !String.class.isAssignableFrom(titleField.getType())) titleField=null;
            Method titleGetter=cached!=null ? cached.titleGetter : PixelReflect.optionalMethod(cls,"getTitle");
            if (titleGetter!=null && !String.class.isAssignableFrom(titleGetter.getReturnType())) titleGetter=null;
            Method backgroundGetter=cached!=null ? cached.backgroundGetter : PixelReflect.optionalMethod(cls,"getBackground");
            Field markedField=cached!=null ? cached.markedField : PixelReflect.optionalField(cls,"$isCurrentSession");
            if (markedField==null && cached==null) markedField=PixelReflect.optionalField(cls,"isCurrentSession");
            if (markedField!=null && markedField.getType()!=boolean.class) markedField=null;
            Field sessionField=PixelReflect.optionalField(cls,"$session");
            if (sessionField==null && sessionModel!=null) {
                sessionField=findUniqueFieldByType(cls,sessionModel);
                if (sessionField==null) sessionField=findUniqueFieldByValue(page,sessionModel);
            }
            if (sessionField==null) sessionField=findSessionFieldHeuristically(page);
            boolean resolved=sessionField!=null || isDirectData(cls);
            PageFields result=new PageFields(titleField,titleGetter,backgroundGetter,markedField,sessionField,resolved);
            pageCache.put(cls,result);
            return result;
        }

        private synchronized Field dataField(Object session) {
            Class<?> cls=session.getClass();
            Field cached=dataFieldCache.get(cls);
            if (cached!=null) return cached;
            Long retryAt=missingData.get(cls);
            if (retryAt!=null && System.nanoTime()-retryAt<0) return null;
            Field f=PixelReflect.optionalField(cls,"$dataModel");
            if (f==null && dataModel!=null) {
                f=findUniqueFieldByType(cls,dataModel);
                if (f==null) f=findUniqueFieldByValue(session,dataModel);
            }
            if (f==null) f=findDataFieldHeuristically(session);
            if (f!=null) {
                dataFieldCache.put(cls,f);
                missingData.remove(cls);
            } else missingData.put(cls,System.nanoTime()+RETRY_NS);
            return f;
        }

        boolean isMarked(Object page) throws IllegalAccessException {
            if (page==null) return false;
            Field f=pageFields(page).markedField;
            return f!=null && f.getBoolean(page);
        }

        boolean hasSession(Object page) {
            return page!=null && (pageFields(page).sessionField!=null || isDirectData(page.getClass()));
        }

        String readTitle(Object page) throws ReflectiveOperationException {
            PageFields pf=pageFields(page);
            if (pf.titleField!=null && pf.titleField.get(page) instanceof String s) return s;
            if (pf.titleGetter!=null && pf.titleGetter.invoke(page) instanceof String s) return s;
            if (cardTitleGetter!=null && cardTitleGetter.getDeclaringClass().isInstance(page)) {
                Object val=cardTitleGetter.invoke(page);
                if (val instanceof String s) return s;
            }
            return "";
        }

        Object readSession(Object page) throws IllegalAccessException {
            Field f=pageFields(page).sessionField;
            if (f!=null) return f.get(page);
            return isDirectData(page.getClass()) ? page : null;
        }

        Object readDataModel(Object session) throws IllegalAccessException {
            if (session==null) return null;
            Field f=dataField(session);
            if (f!=null) return f.get(session);
            return isDirectData(session.getClass()) ? session : null;
        }

        MediaSession.Token readToken(Object source) throws ReflectiveOperationException {
            if (source==null) return null;
            SourceFields sf=sourceFields(source.getClass());
            if (sf.tokenField!=null && sf.tokenField.get(source) instanceof MediaSession.Token t) return t;
            if (sf.tokenGetter!=null && sf.tokenGetter.invoke(source) instanceof MediaSession.Token t) return t;
            return null;
        }

        String readPackage(Object source, Object session) throws ReflectiveOperationException {
            if (source!=null) {
                SourceFields sf=sourceFields(source.getClass());
                if (sf.packageField!=null && sf.packageField.get(source) instanceof String s && !s.isEmpty()) return s;
                if (sf.packageGetter!=null && sf.packageGetter.invoke(source) instanceof String s && !s.isEmpty()) return s;
            }
            if (session!=null) {
                if (sessionPackageGetter!=null && sessionPackageGetter.getDeclaringClass().isInstance(session)) {
                    Object val=sessionPackageGetter.invoke(session);
                    if (val instanceof String s && !s.isEmpty()) return s;
                } else {
                    Method mg=sourceFields(session.getClass()).packageGetter;
                    if (mg!=null && String.class.isAssignableFrom(mg.getReturnType())) {
                        Object val=mg.invoke(session);
                        if (val instanceof String s && !s.isEmpty()) return s;
                    }
                }
            }
            return "";
        }

        Bitmap readArtwork(Object source, Object page) {
            Bitmap b=null;
            if (source!=null) {
                SourceFields sf=sourceFields(source.getClass());
                if (sf.backgroundField!=null) {
                    try { b=artworkIcon(sf.backgroundField.get(source)); }
                    catch (IllegalAccessException ignored) {}
                }
                if (b==null && sf.backgroundGetter!=null) {
                    try { b=artworkIcon(sf.backgroundGetter.invoke(source)); }
                    catch (ReflectiveOperationException ignored) {}
                }
            }
            if (b==null && page!=null) {
                PageFields pf=pageFields(page);
                if (pf.backgroundGetter!=null) {
                    try { b=artworkIcon(pf.backgroundGetter.invoke(page)); }
                    catch (ReflectiveOperationException ignored) {}
                }
                if (b==null && cardBackgroundGetter!=null && cardBackgroundGetter.getDeclaringClass().isInstance(page)) {
                    try { b=artworkIcon(cardBackgroundGetter.invoke(page)); }
                    catch (ReflectiveOperationException ignored) {}
                }
            }
            return b;
        }

        private Bitmap artworkIcon(Object icon) {
            if (icon==null) return null;
            if (loadedIcon!=null && !loadedIcon.isInstance(icon)) return null;
            try {
                Class<?> cls=icon.getClass();
                java.lang.reflect.AccessibleObject reader=iconReaders.get(cls);
                if (reader==null && !iconReaders.containsKey(cls)) {
                    reader=PixelReflect.optionalField(cls,"drawable");
                    if (reader==null) reader=PixelReflect.optionalMethod(cls,"getDrawable");
                    iconReaders.put(cls,reader);
                }
                Object d=reader instanceof Field f ? f.get(icon) : reader instanceof Method m ? m.invoke(icon) : null;
                if (d instanceof BitmapDrawable bd) {
                    Bitmap b=bd.getBitmap();
                    if (b!=null && !b.isRecycled() && b.getWidth()<=4096 && b.getHeight()<=4096) return b;
                }
            } catch (ReflectiveOperationException ignored) {}
            return null;
        }
    }

    SceneMedia(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> stateType=optionalClass(loader,"androidx.compose.runtime.State");
        Class<?> kPropertyType=optionalClass(loader,"kotlin.reflect.KProperty");
        Object kPropertyProxy=null;
        if (kPropertyType!=null && kPropertyType.isInterface()) {
            kPropertyProxy=Proxy.newProxyInstance(kPropertyType.getClassLoader(),
                    new Class<?>[]{kPropertyType},(proxy,method,args) -> {
                        switch (method.getName()) {
                            case "hashCode": return System.identityHashCode(proxy);
                            case "equals": return args!=null && args.length==1 && proxy==args[0];
                            case "toString": return "isMediaVisible";
                            case "getName": return "isMediaVisible";
                            default: return null;
                        }
                    });
        }
        keyguardViewModel=optionalClass(loader,"com.android.systemui.keyguard.ui.viewmodel.KeyguardMediaViewModel");
        visibilityProp=StateProperty.resolve(keyguardViewModel,"isMediaVisible",
                "isMediaVisible$delegate","isMediaVisible",stateType,kPropertyProxy);
        visibility=visibilityProp.getter;
        Class<?> uiBehavior=optionalClass(loader,UI+"compose.MediaUiBehavior");
        Field bField=keyguardViewModel==null ? null : PixelReflect.optionalField(keyguardViewModel,"mediaUiBehavior");
        if (bField==null && keyguardViewModel!=null && uiBehavior!=null) {
            bField=CardAccess.findUniqueFieldByType(keyguardViewModel,uiBehavior);
        }
        behavior=bField;
        behaviorGetter=behavior==null && keyguardViewModel!=null
                ? PixelReflect.optionalMethod(keyguardViewModel,"getMediaUiBehavior") : null;
        Class<?> behaviorType=behavior!=null ? behavior.getType()
                : behaviorGetter!=null ? behaviorGetter.getReturnType()
                : uiBehavior!=null ? uiBehavior : loader.loadClass(UI+"compose.MediaUiBehavior");
        Class<?> vm=loader.loadClass(UI+"viewmodel.MediaViewModel");
        StateProperty resolvedCards=StateProperty.resolve(vm,"getCards","cards$delegate","cards",stateType,kPropertyProxy);
        if (!resolvedCards.isAvailable()) {
            resolvedCards=StateProperty.resolve(vm,null,null,"latestVersion",stateType,kPropertyProxy);
        }
        if (!resolvedCards.isAvailable()) throw new NoSuchMethodException(vm.getName()+".getCards");
        cardsProp=resolvedCards;
        StateProperty resolvedIndex=StateProperty.resolve(vm,"getCurrentIndex",
                "currentIndex$delegate","currentIndex",stateType,kPropertyProxy);
        if (!resolvedIndex.isAvailable()) {
            resolvedIndex=StateProperty.resolve(vm,null,"selectedCardIndex$delegate",
                    "latestCurrentIndex",stateType,kPropertyProxy);
        }
        indexProp=resolvedIndex;
        carouselVisibleProp=StateProperty.resolve(vm,"isCarouselVisible",
                "isCarouselVisible$delegate","isCarouselVisible",stateType,kPropertyProxy);
        Class<?> cardModel=optionalClass(loader,UI+"viewmodel.MediaCardViewModel");
        Class<?> sessionModel=optionalClass(loader,"com.android.systemui.media.remedia.domain.model.MediaSessionModel");
        Class<?> dataModel=optionalClass(loader,"com.android.systemui.media.remedia.data.model.MediaDataModel");
        Class<?> loadedIcon=optionalClass(loader,"com.android.systemui.common.shared.model.Icon$Loaded");
        cardAccess=new CardAccess(cardModel,sessionModel,dataModel,loadedIcon);
        visibleFunction=locationOnly() ? PixelReflect.optionalField(vm,"isVisible") : null;
        Class<?> reference=visibleFunction==null ? null : optionalClass(loader,"kotlin.jvm.internal.CallableReference");
        receiver=reference==null ? null : PixelReflect.optionalField(reference,"receiver");
        Class<?> keyed=optionalClass(loader,vm.getName()+"$toCardViewModel$1");
        indexedType=keyed!=null && PixelReflect.optionalField(keyed,"$sessionKey")!=null ? keyed : null;
        SceneCardData indexed=null;
        if (indexedType!=null && dataModel!=null) {
            try { indexed=new SceneCardData(vm,indexedType,dataModel); }
            catch (ReflectiveOperationException unavailable) { warn(unavailable); }
        }
        indexedCard=indexed;

        Class<?> modifier=loader.loadClass("androidx.compose.ui.Modifier");
        Class<?> composer=loader.loadClass("androidx.compose.runtime.Composer");
        Class<?> location=null;
        try { location=loader.loadClass(UI+"compose.Media$Location"); }
        catch (ClassNotFoundException ignored) {} // Older builds can still publish visibility.
        Class<?> mediaKt=loader.loadClass(UI+"compose.MediaKt");
        for (Method m:mediaKt.getDeclaredMethods()) {
            if (location!=null && m.getName().equals("Media")) {
                SceneRoute route=SceneRoute.resolve(m,behaviorType,location);
                if (route!=null) routes.add(route);
            }
        }
        if (locationOnly() && routes.isEmpty()) throw new NoSuchMethodException("Media location");
        carousels=SceneRoute.Carousel.resolveCarousels(mediaKt,vm,behaviorType,modifier,composer);
        if (carousels.isEmpty()) throw new NoSuchMethodException("CardCarousel");
        Class<?> coords=loader.loadClass(LAYOUT+"LayoutCoordinates");
        attached=PixelReflect.methodStartingWith(coords,"isAttached",boolean.class);
        Class<?> coordsKt=loader.loadClass(LAYOUT+"LayoutCoordinatesKt");
        Method bClip=PixelReflect.optionalMethod(coordsKt,"boundsInWindow",coords,boolean.class);
        if (bClip!=null) {
            bounds=bClip;
            boundsTakesClip=true;
        } else {
            bounds=PixelReflect.method(coordsKt,"boundsInWindow",coords);
            boundsTakesClip=false;
        }
        Class<?> rect=bounds.getReturnType();
        left=PixelReflect.field(rect,"left"); top=PixelReflect.field(rect,"top");
        right=PixelReflect.field(rect,"right"); bottom=PixelReflect.field(rect,"bottom");
        function=loader.loadClass("kotlin.jvm.functions.Function1");
        Class<?> posKt=optionalClass(loader,LAYOUT+"OnGloballyPositionedModifierKt");
        Method posMethod=posKt==null ? null
                : PixelReflect.optionalMethod(posKt,"onGloballyPositioned",modifier,function);
        if (posMethod!=null) {
            positioned=posMethod;
            positionedCtor=null;
            modifierThen=null;
        } else {
            positioned=null;
            Class<?> posElem=loader.loadClass(LAYOUT+"OnGloballyPositionedElement");
            positionedCtor=PixelReflect.constructorAccepting(posElem,function);
            modifierThen=PixelReflect.method(modifier,"then",modifier);
        }
        unit=PixelReflect.field(loader.loadClass("kotlin.Unit"),"INSTANCE").get(null);
        try { layer=new SceneLayer(loader,modifier,function,unit); }
        catch (Throwable unavailable) { Xp.w("[HMC-Pixel] Native media layer unavailable"); }
    }

    boolean locationOnly() { return behavior==null && behaviorGetter==null; }

    // Reuse the host's Compose coordinate methods. A shortcut can change sides
    // after rotation or a locale change without being recomposed.
    Object observeShortcut(Object modifier,Object callback) throws ReflectiveOperationException {
        return attachPositioned(modifier,callback);
    }

    float shortcutCenter(Object coordinates) {
        try {
            Object rect=callBounds(coordinates,false);
            float a=left.getFloat(rect), b=right.getFloat(rect);
            return b>a ? (a+b)/2 : Float.NaN;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return Float.NaN;
        }
    }

    private Object readBehavior(Object owner) throws ReflectiveOperationException {
        if (owner==null) return null;
        if (behavior!=null) return behavior.get(owner);
        if (behaviorGetter!=null) return behaviorGetter.invoke(owner);
        return null;
    }

    private boolean readOwnerVisible(Object owner) throws ReflectiveOperationException {
        if (owner==null || !visibilityProp.isAvailable()) return true;
        Object val=visibilityProp.read(owner);
        if (val instanceof Boolean b) {
            lastVisValue=b ? "true" : "false";
            return b;
        }
        lastVisValue=val==null ? "null" : val.getClass().getSimpleName();
        return false;
    }

    private Object callBounds(Object node, boolean clipped) throws ReflectiveOperationException {
        return boundsTakesClip ? bounds.invoke(null,node,clipped) : bounds.invoke(null,node);
    }

    private Object attachPositioned(Object base, Object callback) throws ReflectiveOperationException {
        if (positioned!=null) return positioned.invoke(null,base,callback);
        return modifierThen.invoke(base,positionedCtor.newInstance(callback));
    }

    void bindKeyguardOwner(Object owner) {
        if (owner==null) return;
        try {
            boolean found=false;
            for (int i=keyguardOwners.size()-1;i>=0;i--) {
                Object existing=keyguardOwners.get(i).get();
                if (existing==null) keyguardOwners.remove(i);
                else if (existing==owner) found=true;
            }
            if (!found) {
                if (keyguardOwners.size()>=4) keyguardOwners.remove(0);
                keyguardOwners.add(new WeakReference<>(owner));
            }
            Object key=readBehavior(owner);
            if (key==null) return;
            Slot slot=register(key);
            if (slot.owner.get()!=owner) slot.owner=new WeakReference<>(owner);
            if (installedRoutes==0 && !slot.otherSurface) slot.located=true;
            if (visibilityProp.isAvailable()) slot.show(readOwnerVisible(owner) && !slot.otherSurface);
        } catch (Throwable t) { warn(t); }
    }

    void refreshVisibility() {
        if (!visibilityProp.isAvailable()) return;
        try {
            for (int i=keyguardOwners.size()-1;i>=0;i--) {
                Object owner=keyguardOwners.get(i).get();
                if (owner==null) { keyguardOwners.remove(i); continue; }
                visibility(owner,readOwnerVisible(owner));
            }
        } catch (Throwable t) { warn(t); }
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

        Object[] observe(SceneRoute.Carousel route,List<?> args) throws ReflectiveOperationException {
            Object source=args.get(route.modifierIndex);
            if (source==null) return null;
            Object vmArg=args.get(route.vmIndex);
            if (model.get()!=vmArg) {
                model=new WeakReference<>(vmArg);
                if (receiver!=null && vmArg!=null) {
                    Object fn=visibleFunction.get(vmArg);
                    Object target=receiver.getDeclaringClass().isInstance(fn) ? receiver.get(fn) : null;
                    if (keyguardViewModel!=null && keyguardViewModel.isInstance(target)) {
                        owner=new WeakReference<>(target);
                        show(readOwnerVisible(target));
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
                result=attachPositioned(base,callback);
                original=new WeakReference<>(source);
                observed=new WeakReference<>(result);
            }
            Object[] copy=args.toArray();
            copy[route.modifierIndex]=result;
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
            Object key=readBehavior(owner);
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
            if (!slot.visible) slot.show(readOwnerVisible(owner));
        } catch (Throwable t) { warn(t); }
    }

    Object[] observe(SceneRoute.Carousel route,List<?> args) {
        try {
            carouselCalls++;
            Object key=args.get(route.behaviorIndex);
            Slot slot=key==null ? null : find(key);
            if (slot==null || slot.otherSurface) return null;
            boundCalls++;
            return slot.observe(route,args);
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
        Object r=callBounds(node,clipped);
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
                +" carouselArgs="+carousels.get(0).method.getParameterCount()+" cardData="+(indexedCard!=null?"instance":indexedType!=null?"instance-unresolved":"session")
                +" visibleCalls="+visibilityCalls+" media="+locationCalls
                +" lock="+lockCalls+" carousel="+carouselCalls+" matched="+boundCalls
                +" layer="+(layer==null ? "absent" : canMove() ? "ready" :
                binding()!=null && binding().failed ? "failed" : "idle")+" shift="+applied()
                +" vis="+visibilityProp.source+"("+lastVisValue+") cards="+cardsProp.source+" idx="+indexProp.source;
    }

    private int page(List<?> pages,int i) throws IllegalAccessException {
        int active=-1;
        if ((i<0 || i>=pages.size()) && pages.size()>1) {
            for (int n=0;n<pages.size();n++) {
                Object item=pages.get(n);
                if (indexedCard!=null && indexedCard.title.getDeclaringClass().isInstance(item)) {
                    if (indexedCard.marked==null || !indexedCard.marked.getBoolean(item)) continue;
                } else if (!cardAccess.isMarked(item)) continue;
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
            if (slot.located && node!=null && vm!=null) {
                Object owner=slot.owner.get();
                long now=System.nanoTime();
                if (visibility==null) {
                    if (now>=slot.nextVisibilityCheck) {
                        slot.nextVisibilityCheck=now+250_000_000L;
                        try {
                            if (Boolean.TRUE.equals(attached.invoke(node))) {
                                if (owner!=null && visibilityProp.isAvailable()) {
                                    slot.show(readOwnerVisible(owner));
                                } else if (!visibilityProp.isAvailable() && carouselVisibleProp.isAvailable()) {
                                    slot.show(Boolean.TRUE.equals(carouselVisibleProp.read(vm)));
                                }
                            }
                        } catch (Throwable t) { warn(t); }
                    }
                } else if (!slot.visible && owner!=null && now>=slot.nextVisibilityCheck) {
                    slot.nextVisibilityCheck=now+250_000_000L;
                    try {
                        if (Boolean.TRUE.equals(attached.invoke(node)))
                            slot.show(readOwnerVisible(owner));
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
        Object r=callBounds(node,false);
        out.set(Math.round(left.getFloat(r)),Math.round(top.getFloat(r)),
                Math.round(right.getFloat(r)),Math.round(bottom.getFloat(r)));
        if (out.isEmpty()) return false;
        SceneLayer.Binding active=binding();
        if (active!=null) {
            out.offset(0,active.anchor.read(out.top,moved)-out.top);
        }
        Object rawPages=cardsProp.read(vm);
        if (!(rawPages instanceof List<?> pages)) return false;
        reason="no-page";
        count=pages.size();
        Object rawIdx=indexProp.isAvailable() ? indexProp.read(vm) : null;
        int idx=rawIdx instanceof Number n ? n.intValue() : -1;
        current=page(pages,idx);
        if (current<0) return false;
        Object page=pages.get(current);
        if (page==null) return false;
        return readIdentity(vm,page);
    }

    private boolean readIdentity(Object vm,Object page) throws ReflectiveOperationException {
        selected=null;
        label=pkg="";
        art=null;
        String text;
        Object source;
        if (indexedType!=null && indexedType.isInstance(page)) {
            if (indexedCard==null) { reason="indexed-adapter-missing"; return false; }
            reason="indexed-session-missing";
            source=indexedCard.source(vm,page);
            if (source==null) return false;
            text=(String)indexedCard.title.get(page);
            selected=(MediaSession.Token)indexedCard.token.get(source);
            String name=indexedCard.packageName(page,source);
            pkg=name==null ? "" : name;
        } else {
            if (!cardAccess.hasSession(page)) return false;
            text=cardAccess.readTitle(page);
            Object item=cardAccess.readSession(page);
            source=cardAccess.readDataModel(item);
            selected=cardAccess.readToken(source);
            pkg=cardAccess.readPackage(source,item);
        }
        label=text==null ? "" : text;
        art=cardAccess.readArtwork(source,page);
        reason="no-identity";
        return selected!=null || !label.isEmpty();
    }

    private void warn(Throwable t) {
        if (!warned) Xp.w("[HMC-Pixel] Scene read "+t.getClass().getSimpleName());
        warned=true;
    }
}
