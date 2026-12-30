package com.os4.musiccover.pixel;

import com.os4.musiccover.Gen;
import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import com.os4.musiccover.BuildConfig;
import android.os.Build;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;
import android.view.ViewGroup;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import io.github.libxposed.api.XposedModule;

/** Pixel Android 16–18, PixelOS 17 and Neko-LineageOS / LOS 23. Keep the vendor-specific registry out of this process. */
public final class PixelEntry extends XposedModule {
    static final String TAG = "HMC-Pixel";
    static final String HOST = "com.android.systemui";
    private boolean installed, reporting, viewWatcher;
    private volatile String initStage = "not-started";
    private volatile String initError;
    private volatile String initDetail;
    private volatile String sceneFlagState = "unknown";
    private volatile String previousExits="pending";

    // Query once per process, off the UI thread. Only report SystemUI's own
    // exit codes, never other processes, descriptions or crash dump contents.
    private void readPreviousExits(Context context) {
        try {
            android.app.ActivityManager am=context.getSystemService(android.app.ActivityManager.class);
            StringBuilder result=new StringBuilder();
            for (android.app.ApplicationExitInfo info:am.getHistoricalProcessExitReasons(HOST,0,12)) {
                if (!HOST.equals(info.getProcessName())) continue;
                if (result.length()>0) result.append(',');
                result.append(info.getTimestamp()).append('/').append(info.getReason()).append('/').append(info.getStatus());
            }
            previousExits=result.length()==0 ? "none" : result.toString();
        } catch (RuntimeException unavailable) { previousExits="unavailable"; }
    }
    final long reportStart=android.os.SystemClock.elapsedRealtime();
    final PixelReport report=new PixelReport(reportStart);
    RelockProbe probe;
    final LockTrace trace=new LockTrace(reportStart);
    final PlaybackJournal journal=new PlaybackJournal(reportStart);
    void mark(String label) { trace.add(android.os.SystemClock.elapsedRealtime(),label,-1); }

    private String diagnosticText(boolean english) {
        String mode = initError != null ? "Error" : scene != null ? "Scene" : "View";
        String header="Music Lock Screen "+BuildConfig.VERSION_NAME+" / "+mode
                +" / API "+Build.VERSION.SDK_INT+" / "+Build.MODEL+"\n"
                +"build="+Build.ID+" codename="+Build.VERSION.CODENAME+" preview="+Build.VERSION.PREVIEW_SDK_INT+"\n";
        StringBuilder out=new StringBuilder(header);
        if (initError != null || host == null) {
            out.append("init=").append(initStage)
                    .append(" sceneFlag=").append(sceneFlagState)
                    .append(" build=").append(Build.DISPLAY);
            if (initError != null) out.append(" err=").append(initError);
            out.append('\n');
            if (initError != null && initDetail != null) {
                out.append(initDetail).append('\n');
            }
        }
        try {
            out.append("SystemUI pid=").append(android.os.Process.myPid())
                    .append(" startedElapsedMs=").append(android.os.Process.getStartElapsedRealtime())
                    .append(" nowElapsedMs=").append(android.os.SystemClock.elapsedRealtime()).append('\n');
            if (scene!=null) out.append(scene.diagnostics()).append(colors==null?"":" "+colors.status()).append('\n');
            if (host!=null) {
                out.append(host.diagnostics()).append('\n');
                if (host.lyrics) out.append(host.resolver.summary(english)).append('\n');
                out.append(host.resolver.probe()).append('\n')
                        .append(host.lockProbe.stats()).append('\n');
            }
            out.append("SystemUI exits (timeMs/reason/status)=").append(previousExits).append('\n');
            out.append(trace.digest()).append("\nexportMs=").append(System.currentTimeMillis())
                    .append(" uptimeMs=").append(android.os.SystemClock.elapsedRealtime()-reportStart)
                    .append('\n').append(journal.report());
            if (probe!=null) out.append(LockTrace.section("relock",probe.snapshot(english),24000,false));
            out.append(LockTrace.section("transitions (newest first)",trace.history(),36000,false));
            out.append(LockTrace.section("visibility",report.snapshot(),18000,true));
            if (host!=null) out.append(LockTrace.section("lyrics",host.resolver.history(),40000,false));
        } catch (Throwable ignored) { out.append("\npartial report"); }
        return out.toString();
    }

    private void registerEarlyReport() {
        try {
            hook(Application.class.getDeclaredMethod("onCreate")).intercept(chain -> {
                Object result = chain.proceed();
                if (!reporting && chain.getThisObject() instanceof Application app
                        && HOST.equals(app.getPackageName())) {
                    registerReport(app);
                }
                return result;
            });
        } catch (Throwable t) { Log.w(TAG, "Early diagnostics unavailable", t); }
    }

    private void watchView(Context context) {
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        Gen.receiver(context.getApplicationContext(),new BroadcastReceiver() {
            private int wake;
            private final Runnable sample=()->{
                PixelHost live=host;
                if (live!=null && !live.closed)
                    mark("wake#"+wake+" "+live.lastDecision+" "+live.lockProbe.stats()+" "+lockFlags());
            };
            private final android.os.Handler handler=Gen.handler();
            @Override public void onReceive(Context c,Intent i) {
                handler.removeCallbacks(sample);
                if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) {
                    mark("screen-on#"+(++wake)+" "+lockFlags());
                    handler.postDelayed(sample,450);
                    handler.postDelayed(sample,1650);
                    handler.postDelayed(sample,3750);
                } else mark(Intent.ACTION_SCREEN_OFF.equals(i.getAction())?"screen-off":"user-present");
            }
        },filter,Context.RECEIVER_NOT_EXPORTED);
    }
    final SceneFade wakeFade=new SceneFade();

    private void registerReport(Context context) {
        if (reporting) return;
        String action=BuildConfig.APPLICATION_ID+".PIXEL_REPORT";
        try {
            Gen.receiver(context.getApplicationContext(),new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent intent) {
                    if (!isOrderedBroadcast() || !action.equals(intent.getAction())
                            || !BuildConfig.APPLICATION_ID.equals(getSentFromPackage())) return;
                    if (intent.getBooleanExtra("placementOnly",false)) {
                        setResultData(host==null || host.closed ? "" : host.placementReport());
                        return;
                    }
                    if (intent.getBooleanExtra("fingerprintOnly",false)) {
                        try { setResultData(host==null || host.closed ? "unknown" : host.guard.status()); }
                        catch (RuntimeException ignored) { setResultData("unknown"); }
                        return;
                    }
                    if (host!=null && !host.closed) journal.checkMedia(c,"report",host.players.size());
                    setResultData(diagnosticText(intent.getBooleanExtra("english",host!=null && host.text==LockText.EN)));
                }
            },new IntentFilter(action),BuildConfig.APPLICATION_ID+".permission.READ_PIXEL_REPORT",
                    null,Context.RECEIVER_EXPORTED);
            reporting=true;
            journal.attach(context.getApplicationContext());
            Gen.thread("HMC-ExitInfo",() -> readPreviousExits(context.getApplicationContext()));
        } catch (Throwable t) { Log.w(TAG,"Diagnostic receiver unavailable",t); }
    }
    private volatile Object keyguard, status;
    private Field showing, occluded, going, fading, state, dozing, dreaming;
    PixelHost host;
    private BouncerState pin;
    SceneMedia scene;
    SceneColors colors;

    // Only decorate the background inside a lock model's Card and the
    // Expandable invoked synchronously by KeyguardShortcut. The shortcut
    // composable resets its own default Modifier on this SystemUI build.
    private void installColors(ClassLoader loader) {
        try { colors=new SceneColors(loader,scene); }
        catch (Throwable unavailable) { Log.w(TAG,"Scene filters unavailable",unavailable); return; }
        try {
            Class<?> media=loader.loadClass(HOST+".media.remedia.ui.compose.MediaKt");
            installFilter(loader,media,"Card",media,"CardBackground",colors.art,true);
        } catch (Throwable t) { colors.art.failedAt("resolve",t); Log.w(TAG,"Scene cover filter unavailable",t); }
        try {
            Class<?> shortcuts=loader.loadClass(HOST+".keyguard.ui.composable.elements.ShortcutElementProvider");
            Class<?> expandable=loader.loadClass("com.android.compose.animation.ExpandableKt");
            installFilter(loader,shortcuts,"KeyguardShortcut",expandable,"Expandable",colors.buttons,false);
        } catch (Throwable t) { colors.buttons.failedAt("resolve",t); Log.w(TAG,"Scene shortcut filter unavailable",t); }
    }

    private void installFilter(ClassLoader loader,Class<?> owner,String outer,Class<?> content,String inner,
                               SceneColors.Filter filter,boolean media) throws Exception {
        Class<?> composer=loader.loadClass("androidx.compose.runtime.Composer");
        Class<?> modifier=loader.loadClass("androidx.compose.ui.Modifier");
        Class<?> model=media ? loader.loadClass(HOST+".media.remedia.ui.viewmodel.MediaViewModel") : null;
        var parents=SceneColorRoute.find(owner,outer,model,composer);
        var children=SceneColorRoute.find(content,inner,modifier,composer);
        if (parents.isEmpty() || children.isEmpty()) {
            filter.stage=parents.isEmpty()?"no-parent":"no-child";
            return;
        }
        ThreadLocal<Boolean> inside=new ThreadLocal<>();
        for (var child:children) {
            try {
                hook(child.method).intercept(chain -> {
                    if (!filter.installed || !Boolean.TRUE.equals(inside.get())) return chain.proceed();
                    // One Expandable overload can delegate to another. Decorate only once.
                    inside.set(false);
                    try {
                        Object[] args=filter.wrap(chain.getArgs(),child);
                        return args==null ? chain.proceed() : chain.proceed(args);
                    } finally { inside.set(true); }
                });
                filter.children++;
            } catch (Throwable t) { filter.failedAt("child",t); }
        }
        if (filter.children==0) return;
        for (var parent:parents) {
            try {
                hook(parent.method).intercept(chain -> {
                    Boolean old=inside.get();
                    boolean match=!media || scene.lockModel(chain.getArgs().get(parent.slot));
                    if (match) filter.hits++;
                    inside.set(match);
                    try { return chain.proceed(); }
                    finally { if (old==null) inside.remove(); else inside.set(old); }
                });
                filter.parents++;
                filter.installed=true;
                try { deoptimize(parent.method); }
                catch (Throwable t) { filter.failedAt("deopt",t); }
            } catch (Throwable t) { filter.failedAt("parent",t); }
        }
        if (filter.installed && filter.stage.equals("resolve")) filter.stage="ok";
    }
    private Field shadeExpanded, windowBouncer;
    final CardArtwork cards=new CardArtwork();
    // Two players can share a title. Associate the owner with the actual label
    // without tagging SystemUI views or retaining discarded carousel pages.
    private final java.util.WeakHashMap<android.widget.TextView,String> viewOwners=new java.util.WeakHashMap<>();

    String viewOwner(android.widget.TextView title) {
        return viewOwners.getOrDefault(title,"");
    }

    private void observeViewOwners(ClassLoader loader) {
        try {
            Class<?> panel=loader.loadClass(HOST+".media.controls.ui.controller.MediaControlPanel");
            Class<?> data=loader.loadClass(HOST+".media.controls.shared.model.MediaData");
            Field holder=field(panel,"mMediaViewHolder");
            Field title=field(holder.getType(),"titleText");
            Field owner=field(data,"packageName");
            hook(panel.getDeclaredMethod("bindPlayer",data,String.class)).intercept(chain -> {
                Object result=chain.proceed();
                try {
                    Object views=holder.get(chain.getThisObject());
                    if (views!=null && title.get(views) instanceof android.widget.TextView label) {
                        String pkg=(String)owner.get(chain.getArgs().get(0));
                        String old=viewOwners.put(label,pkg==null ? "" : pkg);
                        if (!java.util.Objects.equals(old,pkg)) label.postInvalidateOnAnimation();
                    }
                } catch (Throwable ignored) { /* Session matching remains available. */ }
                return result;
            });
        } catch (Throwable absent) { Log.w(TAG,"Using media session owners for View cards",absent); }
    }
    private volatile Object shade;
    private Field windowState,qsExpanded;
    private volatile Object quickSettings;
    private Field qsHeight,qsMin,qsMax;

    // On the keyguard the real expansion runs from 0 to the viewport height,
    // including the system's rebound animation after the finger lifts.
    float pull() throws IllegalAccessException {
        if (scene!=null) return inQuickSettings()?1f:0f;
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
        return state!=null && (qsExpanded.getBoolean(state)
                || scene!=null && shadeExpanded!=null && shadeExpanded.getBoolean(state));
    }

    boolean windowBouncerShowing() throws IllegalAccessException {
        if (windowBouncer==null) return false;
        Object owner=shade;
        if (owner==null) return pin==null;
        Object current=windowState.get(owner);
        return current==null || windowBouncer.getBoolean(current);
    }

    private boolean pinActive(Object k) throws IllegalAccessException {
        return pin!=null && pin.active(k);
    }

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        return PixelReflect.field(c, name);
    }

    boolean ready() { return keyguard != null && status != null; }
    boolean locked() throws IllegalAccessException { return lockBlock()==null; }
    boolean keyguardPresent() throws IllegalAccessException { return keyguardBlock()==null; }

    // Never retain the rear wash across an unlock, occlusion, doze or shade change.
    boolean credentialTransition() throws IllegalAccessException {
        Object k=keyguard,s=status;
        if (scene!=null) return sceneLockSurface() && !going.getBoolean(k)
                && (pinActive(k) || windowBouncerShowing());
        return k!=null && s!=null && showing.getBoolean(k)
                && !going.getBoolean(k) && !fading.getBoolean(k) && !occluded.getBoolean(k)
                && !dozing.getBoolean(s) && !dreaming.getBoolean(s) && state.getInt(s)==1
                && (pinActive(k) || host!=null && host.bouncer!=null && host.bouncer.isShown());
    }

    // Use the native locked-shade transition when SystemUI supplies rows
    // without a clickable shelf. Authentication and redaction remain native.
    boolean openLockedShade() {
        Object qs=quickSettings;
        if (qs==null || scene!=null) return false;
        try {
            Object controller=field(qs.getClass(),"mLockscreenShadeTransitionController").get(qs);
            if (controller==null) return false;
            controller.getClass().getMethod("goToLockedShade",android.view.View.class,boolean.class)
                    .invoke(controller,null,false);
            return true;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            Log.d(TAG,"Locked shade unavailable, using inline rows",unavailable);
            return false;
        }
    }

    // Only the appearance handoff may ignore a late dreaming/dozing flag.
    boolean wakingLock() throws IllegalAccessException {
        Object s=status;
        return s!=null && state.getInt(s)==1 && keyguardPresent();
    }

    boolean lockSurface() throws IllegalAccessException {
        Object k=keyguard,s=status;
        return scene==null && k!=null && s!=null && state.getInt(s)==1
                && !dozing.getBoolean(s) && !dreaming.getBoolean(s) && !occluded.getBoolean(k);
    }

    boolean sceneLockSurface() throws IllegalAccessException {
        Object k=keyguard,s=status;
        return scene!=null && k!=null && s!=null && state.getInt(s)==1
                && showing.getBoolean(k) && !occluded.getBoolean(k)
                && !dreaming.getBoolean(s) && !dozing.getBoolean(s) && !inQuickSettings();
    }

    boolean lockedShade() throws IllegalAccessException {
        Object s=status;
        if (scene!=null) {
            Object k=keyguard;
            return s!=null && k!=null && (state.getInt(s)==2 || state.getInt(s)==1 && inQuickSettings())
                    && showing.getBoolean(k) && !going.getBoolean(k) && !occluded.getBoolean(k)
                    && !dreaming.getBoolean(s) && !dozing.getBoolean(s) && !pinActive(k)
                    && !windowBouncerShowing() && (!fading.getBoolean(k) || wakeFade.carried());
        }
        return s!=null && state.getInt(s)==2 && !dreaming.getBoolean(s)
                && !dozing.getBoolean(s) && keyguardPresent();
    }

    boolean fadingOnWake() throws IllegalAccessException {
        Object k=keyguard;
        return scene!=null && k!=null && fading.getBoolean(k);
    }

    private String keyguardBlock() throws IllegalAccessException {
        Object k=keyguard;
        if (k==null) { wakeFade.clear(); return "controller-missing"; }
        String current=wakeFade.carried() && probe!=null ? probe.currentScene() : null;
        String blocked=wakeFade.block(showing.getBoolean(k),going.getBoolean(k),fading.getBoolean(k),current);
        if (blocked!=null) return blocked;
        if (occluded.getBoolean(k)) return "occluded";
        if (pinActive(k)) return "bouncer-guard";
        return null;
    }

    // State 2 is the locked shade. Returning from it must not discard this wake.
    String lockBlock() throws IllegalAccessException {
        Object s=status;
        if (s==null) return "status-missing";
        int bar=state.getInt(s);
        if (bar==0) wakeFade.clear();
        if (bar!=1) return "bar-state-"+bar;
        if (dreaming.getBoolean(s)) return "dreaming";
        String reason=keyguardBlock();
        if (reason!=null) return reason;
        return dozing.getBoolean(status) ? "dozing" : null;
    }

    // At wake samples only, also capture checks hidden by an earlier rejection.
    String lockFlags() {
        Object s=status,k=keyguard;
        try {
            return (s==null ? "status=missing" : "bar="+state.getInt(s)
                    +" dream="+dreaming.getBoolean(s)+" doze="+dozing.getBoolean(s))
                    +(k==null ? " controller=missing" : " showing="+showing.getBoolean(k)
                    +" going="+going.getBoolean(k)+" fading="+fading.getBoolean(k)+" carried="+wakeFade.carried()
                    +" occluded="+occluded.getBoolean(k)+" guard="+pinActive(k))
                    +(shade==null ? " shade=unknown" : " shade="+inQuickSettings()
                    +" bouncer="+windowBouncerShowing());
        } catch (Throwable t) { return "flags=unavailable"; }
    }

    private void observeSceneSource(Class<?> root) {
        try {
            for (java.lang.reflect.Method method:root.getDeclaredMethods()) {
                if (!method.getName().equals("init")) continue;
                Class<?>[] types=method.getParameterTypes();
                for (int index=0;index<types.length;index++) {
                    if (!SceneLock.SOURCE.equals(types[index].getName())) continue;
                    final int argument=index;
                    hook(method).intercept(chain -> {
                        Object result=chain.proceed();
                        try { probe.source((android.view.View)chain.getThisObject(),chain.getArgs().get(argument)); }
                        catch (Throwable t) { probe.event("scene-probe-unavailable"); }
                        return result;
                    });
                    return;
                }
            }
        } catch (Throwable t) { Log.w(TAG,"Scene diagnostics unavailable",t); }
        probe.event("scene-probe-unavailable");
    }

    @Override public void onPackageLoaded(PackageLoadedParam p) {
        if (installed || !HOST.equals(p.getPackageName())
                || !HOST.equals(Application.getProcessName())) return;
        installed = true;
        com.os4.musiccover.Xp.attach(this);
        registerEarlyReport();
        PixelPlatform platform=PixelPlatform.forSdk(Build.VERSION.SDK_INT);
        if (platform==PixelPlatform.UNSUPPORTED) {
            initStage = "sdk";
            initError = "unsupported SDK " + Build.VERSION.SDK_INT;
            return;
        }
        try {
            initStage = "controllers";
            ClassLoader loader = p.getDefaultClassLoader();
            Class<?> k = loader.loadClass(HOST+".statusbar.policy.KeyguardStateControllerImpl");
            Class<?> s = loader.loadClass(HOST+".statusbar.StatusBarStateControllerImpl");
            Boolean sceneFlag = PixelPlatform.sceneEnabled(loader);
            sceneFlagState = String.valueOf(sceneFlag);
            Class<?> root;
            if (PixelPlatform.shouldTryScene(platform, sceneFlag)) {
                initStage = "scene-init";
                Class<?> sceneRoot;
                try {
                    sceneRoot=loader.loadClass(HOST+".scene.ui.view.SceneWindowRootView");
                    loader.loadClass(HOST+".media.remedia.ui.compose.MediaKt");
                } catch (ClassNotFoundException legacy) {
                    if (platform==PixelPlatform.SCENE_ONLY || Boolean.TRUE.equals(sceneFlag)) throw legacy;
                    sceneRoot=null;
                }
                if (sceneRoot==null) {
                    initStage="view-fallback";
                    root=platform.viewRoot(loader);
                }
                else {
                    root=sceneRoot;
                    root.getDeclaredConstructor(android.content.Context.class,android.util.AttributeSet.class);
                    scene=new SceneMedia(loader);
                }
            } else {
                initStage = "view-init";
                root=platform.viewRoot(loader);
                if (platform==PixelPlatform.VIEW_ONLY) {
                    root.getDeclaredMethod("dispatchTouchEvent",android.view.MotionEvent.class);
                }
            }
            // Verify keyguard and PIN state before hooking even optional components.
            initStage = "fields";
            showing = field(k,"mShowing");
            occluded = field(k,"mOccluded");
            going = field(k,"mKeyguardGoingAway");
            fading = field(k,"mKeyguardFadingAway");
            state = field(s,"mState");
            dozing = field(s,"mIsDozing");
            dreaming = field(s,"mIsDreaming");
            try {
                Class<?> controller=loader.loadClass(HOST+".shade.NotificationShadeWindowControllerImpl");
                windowState=field(controller,"mCurrentState");
                qsExpanded=field(windowState.getType(),"qsExpanded");
                if (scene!=null) {
                    shadeExpanded=field(windowState.getType(),"shadeOrQsExpanded");
                    windowBouncer=field(windowState.getType(),"bouncerShowing");
                }
                for (Constructor<?> c:controller.getDeclaredConstructors()) hook(c).intercept(chain -> {
                    Object result=chain.proceed();
                    shade=chain.getThisObject();
                    return result;
                });
            } catch(Throwable absent) { Log.w(TAG,"Using native media parent to check QS",absent); }
            initStage = "bouncer";
            if (scene!=null) {
                pin = BouncerState.resolveOptional(k);
                if (pin==null && windowBouncer==null) throw new NoSuchFieldException("bouncerShowing");
            } else {
                pin = BouncerState.resolve(k);
            }
            initStage = "hooks";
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
            if (scene!=null) {
                try {
                    probe=new RelockProbe(this);
                    observeSceneSource(root);
                } catch (Throwable t) { Log.w(TAG,"Wake diagnostics unavailable",t); }
                scene.requestFrame=() -> {
                    PixelHost live=host;
                    if (live!=null && !live.closed) live.root.postInvalidateOnAnimation();
                };
                for (SceneRoute route:scene.routes) {
                    try {
                        hook(route.method).intercept(chain -> {
                            scene.placement(route,chain.getArgs());
                            return chain.proceed();
                        });
                        scene.installedRoutes++;
                    } catch (Throwable t) { Log.w(TAG,"Media location unavailable",t); }
                }
                if (scene.installedRoutes==0 && scene.locationOnly())
                    throw new IllegalStateException("No verified lockscreen media route");
                if (scene.visibility != null) {
                    hook(scene.visibility).intercept(chain -> {
                        Object result=chain.proceed();
                        scene.visibility(chain.getThisObject(),Boolean.TRUE.equals(result));
                        return result;
                    });
                } else if (scene.keyguardViewModel != null) {
                    for (Constructor<?> c:scene.keyguardViewModel.getDeclaredConstructors()) {
                        hook(c).intercept(chain -> {
                            Object result=chain.proceed();
                            scene.bindKeyguardOwner(chain.getThisObject());
                            return result;
                        });
                    }
                }
                // The tiny visibility getter is eligible for inlining after warm-up.
                // Only deoptimize its known lockscreen caller, never the Compose runtime.
                try {
                    Class<?> element=loader.loadClass(HOST+".keyguard.ui.composable.elements.MediaElementProvider$MediaCarouselElement");
                    for (java.lang.reflect.Method method:element.getDeclaredMethods()) {
                        if (!method.getName().equals("LockscreenElement")) continue;
                        if (scene.visibility != null) {
                            deoptimize(method);
                        } else {
                            hook(method).intercept(chain -> {
                                Object result=chain.proceed();
                                scene.refreshVisibility();
                                return result;
                            });
                        }
                    }
                } catch (Throwable t) { Log.w(TAG,"Using direct media location",t); }
                installColors(loader);
                for (SceneRoute.Carousel route:scene.carousels) {
                    hook(route.method).intercept(chain -> {
                        Object[] args=scene.observe(route,chain.getArgs());
                        return args==null ? chain.proceed() : chain.proceed(args);
                    });
                }
                hook(root.getDeclaredConstructor(android.content.Context.class,android.util.AttributeSet.class))
                        .intercept(chain -> {
                    Object result=chain.proceed();
                    schedule(chain.getThisObject());
                    return result;
                });
            } else {
                observeViewOwners(loader);
                hook(root.getDeclaredMethod("onAttachedToWindow")).intercept(chain -> {
                    Object result = chain.proceed();
                    schedule(chain.getThisObject());
                    return result;
                });
            }
            // Only touches starting inside the visible mini player belong to it.
            try {
                hook(root.getDeclaredMethod("dispatchTouchEvent",android.view.MotionEvent.class)).intercept(chain -> {
                    PixelHost live=host;
                    if (live!=null && live.root==chain.getThisObject() && live.observesTouch()) {
                        try {
                            android.view.MotionEvent event=(android.view.MotionEvent)chain.getArgs().get(0);
                            if (live.visible && live.mini.route(event)) return true;
                            live.observe(event);
                        }
                        catch (Throwable t) { live.fail(t); }
                    }
                    return chain.proceed();
                });
            } catch(Throwable t) { Log.w(TAG,"Page tap unavailable",t); }
            initStage = "ready";
            com.os4.musiccover.Xp.log("[HMC-Pixel] "+(scene==null ? "View" : "Scene")
                    +" hooks API "+Build.VERSION.SDK_INT);
        } catch (Throwable failure) {
            initError = failure.getClass().getSimpleName()
                    + (failure.getMessage() == null ? "" : ": " + failure.getMessage());
            if ("scene-init".equals(initStage)) {
                initDetail = describeSceneClasses(p.getDefaultClassLoader());
            }
            Log.e(TAG,"unsupported SystemUI at "+initStage,failure);
        }
    }

    private static String describeSceneClasses(ClassLoader loader) {
        StringBuilder sb = new StringBuilder();
        try {
            appendMembers(sb, loader, HOST + ".keyguard.ui.viewmodel.KeyguardMediaViewModel", "KMVM", null);
            appendMembers(sb, loader, HOST + ".media.remedia.ui.viewmodel.MediaViewModel", "MVM", null);
            appendMembers(sb, loader, HOST + ".media.remedia.ui.compose.MediaKt", "MediaKt",
                    name -> name.equals("Media") || name.equals("CardCarousel"));
        } catch (Throwable ignored) {}
        return sb.length() > 700 ? sb.substring(0, 700) : sb.toString();
    }

    private static void appendMembers(StringBuilder sb, ClassLoader loader, String className,
                                      String label, java.util.function.Predicate<String> methodFilter) {
        if (sb.length() >= 700) return;
        try {
            Class<?> c = loader.loadClass(className);
            if (sb.length() > 0) sb.append(" | ");
            sb.append(label).append(':');
            if (methodFilter == null) {
                sb.append("f[");
                boolean first = true;
                for (Field f : c.getDeclaredFields()) {
                    if (!first) sb.append(',');
                    first = false;
                    sb.append(f.getName());
                    if (sb.length() >= 700) return;
                }
                sb.append("]m[");
            } else {
                sb.append("m[");
            }
            boolean first = true;
            for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                if (methodFilter != null && !methodFilter.test(m.getName())) continue;
                if (!first) sb.append(',');
                first = false;
                sb.append(m.getName());
                if (methodFilter != null) sb.append('/').append(m.getParameterCount());
                if (sb.length() >= 700) return;
            }
            sb.append(']');
        } catch (Throwable missing) {
            if (sb.length() > 0) sb.append(" | ");
            sb.append(label).append(":missing");
        }
    }

    private void onMediaNotification(StatusBarNotification sbn) {
        try {
            if (sbn==null || !(android.app.Notification.MediaStyle.class.getName().equals(sbn.getNotification().extras.getString(android.app.Notification.EXTRA_TEMPLATE))
                    || android.app.Notification.CATEGORY_TRANSPORT.equals(sbn.getNotification().category))) return;
            cards.accept(sbn.getNotification(), () -> {
                if (host!=null && !host.closed) host.refresh();
            });
        } catch (Throwable error) { Log.w(TAG,"Cannot read media thumbnail",error); }
    }

    private void schedule(Object instance) {
        try {
            ViewGroup v=(ViewGroup)instance;
            Gen.postOn(v,() -> attach(v));
            if (!v.isAttachedToWindow()) {
                Gen.weakAttachState(v, new android.view.View.OnAttachStateChangeListener() {
                    @Override public void onViewAttachedToWindow(android.view.View view) {
                        Gen.unattachState(view, this);
                        Gen.postOn(view, () -> attach(v));
                    }
                    @Override public void onViewDetachedFromWindow(android.view.View view) {}
                });
            }
        } catch (Throwable failure) { Log.e(TAG,"attach scheduling",failure); }
    }

    private void attach(ViewGroup root) {
        try {
            if (!root.isAttachedToWindow() || host != null && host.root == root && !host.closed) return;
            if (host != null) host.close();
            registerReport(root.getContext());
            if (scene == null && !viewWatcher) {
                viewWatcher = true;
                watchView(root.getContext());
            }
            host = new PixelHost(this, root, getRemotePreferences("pixel_lock"));
            mark("host-start");
            host.start();
            if (probe!=null) probe.watch(root);
        } catch (Throwable failure) {
            if (host != null) host.close();
            report.add(android.os.SystemClock.elapsedRealtime(),"attach-failed-"+failure.getClass().getSimpleName(),
                    -1,-1,0,false,false);
            Log.e(TAG,"host unavailable",failure);
        }
    }
}
