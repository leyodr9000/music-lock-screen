package com.os4.musiccover.pixel;

import com.os4.musiccover.Gen;
import android.app.Application;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import android.view.ViewGroup;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import io.github.libxposed.api.XposedModule;

/** PixelOS 17 only. Never install the vendor-specific feature registry in this process. */
public final class PixelEntry extends XposedModule {
    static final String TAG = "HMC-Pixel";
    static final String HOST = "com.android.systemui";
    private boolean installed;
    private volatile Object keyguard, status;
    private Field showing, occluded, going, fading, pin, state, dozing, dreaming;
    private PixelHost host;
    final CardArtwork cards=new CardArtwork();
    private volatile Object shade;
    private Field windowState,qsExpanded;
    private volatile Object quickSettings;
    private Field qsHeight,qsMin,qsMax;

    // On the keyguard the real expansion runs from 0 to the viewport height,
    // including the system's rebound animation after the finger lifts.
    float pull() throws IllegalAccessException {
        Object qs=quickSettings;
        if (qs!=null) {
            int min=qsMin.getInt(qs),max=qsMax.getInt(qs);
            if (max>min) {
                float value=(qsHeight.getFloat(qs)-min)/(max-min);
                if (Float.isFinite(value)) return Math.max(0,Math.min(1,value));
            }
        }
        return inQuickSettings()?1f:0f;
    }

    boolean inQuickSettings() throws IllegalAccessException {
        Object owner=shade;
        if (owner==null) return false;
        Object state=windowState.get(owner);
        return state!=null && qsExpanded.getBoolean(state);
    }

    private static Field field(Class<?> c, String name) throws Exception {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    boolean ready() { return keyguard != null && status != null; }
    boolean locked() throws IllegalAccessException {
        return onKeyguard() && !dozing.getBoolean(status);
    }

    boolean keyguardPresent() throws IllegalAccessException {
        Object k=keyguard;
        return k!=null && showing.getBoolean(k) && !going.getBoolean(k) && !fading.getBoolean(k)
                && !occluded.getBoolean(k) && !pin.getBoolean(k);
    }

    private boolean onKeyguard() throws IllegalAccessException {
        Object s=status;
        return s!=null && state.getInt(s)==1 && !dreaming.getBoolean(s) && keyguardPresent();
    }

    @Override public void onPackageLoaded(PackageLoadedParam p) {
        if (installed || !HOST.equals(p.getPackageName()) || !HOST.equals(Application.getProcessName())
                || Build.VERSION.SDK_INT != 37) return;
        installed = true;
        try {
            com.os4.musiccover.Xp.attach(this);
            ClassLoader loader = p.getDefaultClassLoader();
            Class<?> k = loader.loadClass(HOST+".statusbar.policy.KeyguardStateControllerImpl");
            Class<?> s = loader.loadClass(HOST+".statusbar.StatusBarStateControllerImpl");
            Class<?> root = loader.loadClass(HOST+".shade.NotificationShadeWindowView");
            try {
                Class<?> controller=loader.loadClass(HOST+".shade.NotificationShadeWindowControllerImpl");
                windowState=field(controller,"mCurrentState");
                qsExpanded=field(windowState.getType(),"qsExpanded");
                for (Constructor<?> c:controller.getDeclaredConstructors()) hook(c).intercept(chain -> {
                    Object result=chain.proceed();
                    shade=chain.getThisObject();
                    return result;
                });
            } catch(Throwable absent) { Log.w(TAG,"Using native media parent to check QS",absent); }
            try {
                Class<?> qs=loader.loadClass(HOST+".shade.QuickSettingsControllerImpl");
                qsHeight=field(qs,"mExpansionHeight");
                qsMin=field(qs,"mMinExpansionHeight");
                qsMax=field(qs,"mMaxExpansionHeight");
                for (Constructor<?> c:qs.getDeclaredConstructors()) hook(c).intercept(chain -> {
                    Object result=chain.proceed();
                    quickSettings=chain.getThisObject();
                    return result;
                });
            } catch(Throwable absent) { Log.w(TAG,"QS expansion unavailable",absent); }
            try {
                Class<?> listener=loader.loadClass(HOST+".statusbar.NotificationListener");
                hook(listener.getDeclaredMethod("onNotificationPosted",StatusBarNotification.class,
                        NotificationListenerService.RankingMap.class)).intercept(chain -> {
                    Object result=chain.proceed();
                    onMediaNotification((StatusBarNotification)chain.getArgs().get(0));
                    return result;
                });
                hook(listener.getDeclaredMethod("onListenerConnected")).intercept(chain -> {
                    Object result=chain.proceed();
                    try {
                        NotificationListenerService service=(NotificationListenerService)chain.getThisObject();
                        StatusBarNotification[] active=service.getActiveNotifications();
                        if (active!=null) for (StatusBarNotification sbn:active) onMediaNotification(sbn);
                    } catch (Throwable err) { Log.w(TAG,"Initial media artwork unavailable",err); }
                    return result;
                });
            } catch (Throwable absent) { Log.w(TAG,"Media card artwork unavailable",absent); }
            showing = field(k,"mShowing");
            occluded = field(k,"mOccluded");
            going = field(k,"mKeyguardGoingAway");
            fading = field(k,"mKeyguardFadingAway");
            pin = field(k,"mPrimaryBouncerShowing");
            state = field(s,"mState");
            dozing = field(s,"mIsDozing");
            dreaming = field(s,"mIsDreaming");
            for (Constructor<?> c : k.getDeclaredConstructors()) hook(c).intercept(chain -> {
                Object result = chain.proceed();
                keyguard = chain.getThisObject();
                return result;
            });
            for (Constructor<?> c : s.getDeclaredConstructors()) hook(c).intercept(chain -> {
                Object result = chain.proceed();
                status = chain.getThisObject();
                return result;
            });
            hook(root.getDeclaredMethod("onAttachedToWindow")).intercept(chain -> {
                Object result = chain.proceed();
                try {
                    ViewGroup v = (ViewGroup) chain.getThisObject();
                    Gen.postOn(v,() -> attach(v));
                } catch (Throwable failure) { Log.e(TAG,"attach scheduling",failure); }
                return result;
            });
            // Observe only short taps on our artwork. Never consume SystemUI input.
            try {
                hook(root.getDeclaredMethod("dispatchTouchEvent",android.view.MotionEvent.class)).intercept(chain -> {
                    PixelHost live=host;
                    if (live!=null && live.visible && live.root==chain.getThisObject()) {
                        try { live.observe((android.view.MotionEvent)chain.getArgs().get(0)); }
                        catch (Throwable t) { live.fail(t); }
                    }
                    return chain.proceed();
                });
            } catch(Throwable t) { Log.w(TAG,"Page tap unavailable",t); }
            Log.i(TAG, "PixelOS hooks registered");
        } catch (Throwable failure) { Log.e(TAG,"unsupported SystemUI",failure); }
    }

    private void onMediaNotification(StatusBarNotification sbn) {
        try {
            if (sbn==null || !(android.app.Notification.MediaStyle.class.getName().equals(sbn.getNotification().extras.getString(android.app.Notification.EXTRA_TEMPLATE))
                    || android.app.Notification.CATEGORY_TRANSPORT.equals(sbn.getNotification().category))) return;
            cards.accept(sbn.getNotification(), () -> {
                if (host!=null && !host.closed && (host.image==null || host.waitingForTrack)) host.refresh();
            });
        } catch (Throwable error) { Log.w(TAG,"Cannot read media thumbnail",error); }
    }

    private void attach(ViewGroup root) {
        try {
            if (!root.isAttachedToWindow() || host != null && host.root == root && !host.closed) return;
            if (host != null) host.close();
            host = new PixelHost(this, root, getRemotePreferences("pixel_lock"));
            host.start();
        } catch (Throwable failure) {
            if (host != null) host.close();
            Log.e(TAG,"host unavailable",failure);
        }
    }
}
