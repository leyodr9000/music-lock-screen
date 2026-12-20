"""Report declared SystemUI classes and selected methods from a local APK, no device changes."""
import struct, sys, zipfile, re

def scan(d,base):
    def u(i): return struct.unpack_from('<I', d, i)[0]
    def leb(i):
        v = n = 0
        while True:
            b = d[i]
            i += 1
            v |= (b & 127) << n
            if b < 128: return v, i
            n += 7
    def s(j):
        i = leb(u(u(base+60) + j*4))[1]
        return d[i:d.index(b'\0',i)].decode('utf8','replace')
    def typ(j): return s(u(u(base+68) + j*4))
    for k in range(u(base+96)):
        p = u(base+100) + k*32
        name = typ(u(p))[1:-1].replace('/','.')
        if name not in targets: continue
        i = u(p+24)
        methods = ['parent '+typ(u(p+8))]
        if i:
            a,i = leb(i)
            b,i = leb(i)
            c,i = leb(i)
            e,i = leb(i)
            for size in [a,b]:
                idx=0
                for _ in range(size):
                    de,i=leb(i)
                    idx+=de
                    flags,i=leb(i)
                    off=u(base+84)+idx*8
                    methods.append(s(u(off+4))+" "+typ(struct.unpack_from("<H",d,off+2)[0]))
            for size in [c,e]:
                idx = 0
                for _ in range(size):
                    delta,i = leb(i)
                    idx += delta
                    flags,i = leb(i)
                    code,i = leb(i)
                    off = u(base+92)+idx*8
                    method = s(u(off+4))
                    proto = u(base+76)+12*struct.unpack_from('<H',d,off+2)[0]
                    params = u(proto+8)
                    args = ''.join(typ(struct.unpack_from('<H',d,params+4+j*2)[0]) for j in range(u(params))) if params else ''
                    methods.append(hex(code)+' '+method+'('+args+')'+typ(u(proto+4)))
        yield name,methods


ui='com.android.systemui.'
compose='androidx.compose.ui.'
media=ui+'media.remedia.ui.'
scene=ui+'scene.ui.view.SceneWindowRootView'
legacy=ui+'shade.NotificationShadeWindowView'
controller=ui+'statusbar.policy.KeyguardStateControllerImpl'
common={
    controller:['mShowing Z','mKeyguardGoingAway Z','mKeyguardFadingAway Z','mOccluded Z'],
    ui+'statusbar.StatusBarStateControllerImpl':['mIsDreaming Z','mIsDozing Z','mState I'],
    ui+'shade.NotificationShadeWindowControllerImpl':['mCurrentState Lcom/android/systemui/shade/NotificationShadeWindowState;'],
    ui+'shade.NotificationShadeWindowState':['qsExpanded Z'],
    ui+'statusbar.NotificationListener':['onListenerConnected()V','onNotificationPosted(Landroid/service/notification/StatusBarNotification;Landroid/service/notification/NotificationListenerService$RankingMap;)V']
}
touch='dispatchTouchEvent(Landroid/view/MotionEvent;)Z'
view={
    controller:['mPrimaryBouncerShowing Z'],
    legacy:['onAttachedToWindow()V',touch],
    ui+'shade.QuickSettingsControllerImpl':['mExpansionHeight F','mMinExpansionHeight I','mMaxExpansionHeight I']
}
stock={
    compose+'graphics.GraphicsLayerModifierKt':['graphicsLayer(Landroidx/compose/ui/Modifier;Lkotlin/jvm/functions/Function1;)Landroidx/compose/ui/Modifier;'],
    'androidx.compose.runtime.ParcelableSnapshotMutableFloatState':['<init>(F)V','getFloatValue()F','setFloatValue(F)V'],
    compose+'graphics.ReusableGraphicsLayerScope':['setTranslationY(F)V','setShape(Landroidx/compose/ui/graphics/Shape;)V','setClip(Z)V'],
    compose+'graphics.AndroidPath':['<init>(Landroid/graphics/Path;)V'],
    compose+'graphics.Outline$Generic':['<init>(Landroidx/compose/ui/graphics/AndroidPath;)V'],
    compose+'graphics.Shape':['createOutline-Pq9zytI(JLandroidx/compose/ui/unit/LayoutDirection;Landroidx/compose/ui/unit/Density;)Landroidx/compose/ui/graphics/Outline;'],
    ui+'scene.shared.model.SceneDataSourceDelegator':['getTransitionState()Lcom/android/compose/animation/scene/content/state/TransitionState;'],
    ui+'scene.shared.model.Scenes':['Lockscreen Lcom/android/compose/animation/scene/SceneKey;'],
    'com.android.compose.animation.scene.content.state.TransitionState$Idle':[
        'currentScene Lcom/android/compose/animation/scene/SceneKey;',
        'currentOverlays Lcom/android/compose/animation/scene/util/ImmutableArraySet;'],
    media+'compose.Media$Location':['parent Ljava/lang/Enum;', 'LOCKSCREEN Lcom/android/systemui/media/remedia/ui/compose/Media$Location;'],
    ui+'keyguard.ui.composable.elements.MediaElementProvider$MediaCarouselElement':[
        'LockscreenElement(Lcom/android/systemui/plugins/keyguard/ui/composable/elements/LockscreenScope;Landroidx/compose/runtime/Composer;I)V'],
    controller:['mKeyguardUpdateMonitor Lcom/android/keyguard/KeyguardUpdateMonitor;'],
    'com.android.keyguard.KeyguardUpdateMonitor':['mPrimaryBouncerIsOrWillBeShowing Z','mPrimaryBouncerFullyShown Z'],
    ui+'shade.NotificationShadeWindowState':['bouncerShowing Z','shadeOrQsExpanded Z'],
    scene:['<init>(Landroid/content/Context;Landroid/util/AttributeSet;)V',touch],
    ui+'keyguard.ui.viewmodel.KeyguardMediaViewModel':['isMediaVisible()Z','mediaUiBehavior Lcom/android/systemui/media/remedia/ui/compose/MediaUiBehavior;'],
    media+'compose.MediaKt':['CardCarousel(Lcom/android/systemui/media/remedia/ui/viewmodel/MediaViewModel;Lcom/android/systemui/media/remedia/ui/compose/MediaPresentationStyle;Lcom/android/systemui/media/remedia/ui/compose/MediaUiBehavior;Lkotlin/jvm/functions/Function0;Landroidx/compose/ui/Modifier;Lkotlin/jvm/functions/Function0;Lkotlin/jvm/functions/Function0;Lkotlin/jvm/functions/Function0;Lcom/android/compose/animation/scene/ContentScope;Landroidx/compose/foundation/shape/RoundedCornerShape;Landroidx/compose/runtime/Composer;I)V'],
    media+'viewmodel.MediaViewModel':['getCards()Ljava/util/List;','getCurrentIndex()I'],
    media+'viewmodel.MediaViewModel$cards$2$1$1':['$isCurrentSession Z','title Ljava/lang/String;','$session Lcom/android/systemui/media/remedia/domain/interactor/MediaInteractorImpl$toMediaSessionModel$1;'],
    ui+'media.remedia.domain.interactor.MediaInteractorImpl$toMediaSessionModel$1':['$dataModel Lcom/android/systemui/media/remedia/data/model/MediaDataModel;'],
    ui+'common.shared.model.Icon$Loaded':['drawable Landroid/graphics/drawable/Drawable;'],
    ui+'media.remedia.data.model.MediaDataModel':['packageName Ljava/lang/String;','background Lcom/android/systemui/common/shared/model/Icon;','token Landroid/media/session/MediaSession$Token;'],
    compose+'layout.LayoutCoordinates':['isAttached$1()Z'],
    compose+'layout.LayoutCoordinatesKt':['boundsInWindow(Landroidx/compose/ui/layout/LayoutCoordinates;Z)Landroidx/compose/ui/geometry/Rect;'],
    compose+'layout.OnGloballyPositionedModifierKt':['onGloballyPositioned(Landroidx/compose/ui/Modifier;Lkotlin/jvm/functions/Function1;)Landroidx/compose/ui/Modifier;'],
    compose+'geometry.Rect':['left F','top F','right F','bottom F'],
    'kotlin.jvm.functions.Function1':['invoke(Ljava/lang/Object;)Ljava/lang/Object;'],
    'kotlin.Unit':['INSTANCE Lkotlin/Unit;']
}
targets=set(common)|set(view)|set(stock)

def check(apk):
    found={}
    with zipfile.ZipFile(apk) as z:
        for n in z.namelist():
            if not re.fullmatch(r'classes[0-9]*[.]dex',n): continue
            d=z.read(n)
            base=0
            while base<len(d):
                for name,items in scan(d,base):
                    found[name]={re.sub(r'^0x[0-9a-f]+ ','',item) for item in items}
                if d[base+4:base+7]!=b'041': break
                length=struct.unpack_from('<I',d,base+32)[0]
                if length<120: raise ValueError('Bad DEX size')
                base+=length
    mode=stock if scene in found and media+'compose.MediaKt' in found else view
    expected=[(name,item) for group in (common,mode) for name,items in group.items() for item in items]
    missing=[(name,item) for name,item in expected if item not in found.get(name,set())]
    if mode is stock:
        init=(scene,'init(...SceneDataSourceDelegator...)')
        expected.append(init)
        if not any(m.startswith('init(') and '/SceneDataSourceDelegator;' in m for m in found[scene]):
            missing.append(init)
        signatures=[m for m in found.get(media+'compose.MediaKt',set()) if m.startswith('Media(')
                    and m.count('/MediaUiBehavior;')==1 and m.count('/Media$Location;')==1]
        print('Location-aware Media overloads:',len(signatures))
        if not signatures: missing.append((media+'compose.MediaKt','Media(...MediaUiBehavior...Media$Location...)'))
        expected.append((media+'compose.MediaKt','Media'))
    print(apk, 'Scene' if mode is stock else 'View',len(expected)-len(missing),'/',len(expected))
    for item in missing: print('MISSING',*item)
    return not missing

if __name__=='__main__':
    if len(sys.argv)<2: sys.exit('Pass one or more local SystemUI APKs')
    sys.exit(0 if all([check(path) for path in sys.argv[1:]]) else 1)
