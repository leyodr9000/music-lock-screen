package com.os4.musiccover.pixel;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/** Read the data behind one lockscreen card. SystemUI can reorder the repository
 * independently of the displayed carousel, so its index is never a session ID. */
final class SceneCardData {
    final Field title, marked, token, background;
    private final Field session, data, owner;
    private final Field key, interactor, repository, media, instance, sourceOwner;
    private final Method snapshot;

    static SceneCardData resolve(Class<?> model) throws ReflectiveOperationException {
        ClassLoader loader=model.getClassLoader();
        Class<?> legacy;
        try { legacy=loader.loadClass(model.getName()+"$cards$2$1$1"); }
        catch (ClassNotFoundException changed) {
            return new SceneCardData(model,loader.loadClass(model.getName()+"$toCardViewModel$1"),
                    loader.loadClass("com.android.systemui.media.remedia.data.model.MediaDataModel"));
        }
        return new SceneCardData(model,legacy,null);
    }

    private static Field field(Class<?> type,String name) throws NoSuchFieldException {
        Field f=type.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Field optional(Class<?> type,String name) {
        try { return field(type,name); }
        catch (NoSuchFieldException missing) { return null; }
    }

    SceneCardData(Class<?> model,Class<?> card,Class<?> indexedData) throws ReflectiveOperationException {
        title=field(card,"title");
        marked=optional(card,"$isCurrentSession");
        Class<?> source;
        if (indexedData==null) {
            session=field(card,"$session");
            data=field(session.getType(),"$dataModel");
            source=data.getType();
            owner=optional(source,"packageName");
            key=interactor=repository=media=instance=sourceOwner=null;
            snapshot=null;
        } else {
            session=data=null;
            source=indexedData;
            key=field(card,"$sessionKey");
            instance=field(source,"instanceId");
            if (key.getType()!=instance.getType()) throw new NoSuchFieldException("session key type");
            owner=field(card,"$cardPackageName");
            sourceOwner=field(source,"packageName");
            interactor=field(model,"interactor");
            repository=field(interactor.getType(),"repository");
            media=field(repository.getType(),"_currentMedia");
            // This is the immutable snapshot used by MediaInteractorImpl.getSessions().
            // Avoid rebuilding the session wrappers on every lockscreen frame.
            snapshot=media.getType().getDeclaredMethod("toList");
            snapshot.setAccessible(true);
        }
        token=field(source,"token");
        background=optional(source,"background");
    }

    boolean indexed() { return key!=null; }

    String packageName(Object page,Object source) throws IllegalAccessException {
        Object item=indexed() ? page : source;
        return item==null || owner==null ? null : (String)owner.get(item);
    }

    Object source(Object model,Object page) throws ReflectiveOperationException {
        if (!indexed()) {
            Object item=session.get(page);
            return item==null ? null : data.get(item);
        }
        Object id=key.get(page);
        if (id==null) return null;
        Object pkg=owner.get(page);
        Object domain=interactor.get(model);
        Object repo=domain==null ? null : repository.get(domain);
        Object state=repo==null ? null : media.get(repo);
        if (state==null || !(snapshot.invoke(state) instanceof List<?> list)) return null;
        Object match=null;
        for (int i=0;i<list.size();i++) {
            Object row=list.get(i);
            if (!instance.getDeclaringClass().isInstance(row) || !id.equals(instance.get(row))) continue;
            if (pkg!=null && !pkg.equals(sourceOwner.get(row))) continue;
            if (match!=null) return null;
            match=row;
        }
        return match;
    }
}
