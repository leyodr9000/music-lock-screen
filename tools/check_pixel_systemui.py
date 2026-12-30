"""Report declared SystemUI classes and selected methods from a local APK, no device changes."""
import argparse, struct, sys, zipfile, re, subprocess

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
        if name not in targets and not name.startswith(ui+'media.remedia.'): continue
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
    ui+'shade.QuickSettingsControllerImpl':['mExpansionHeight F','mMinExpansionHeight I','mMaxExpansionHeight I',
        'mLockscreenShadeTransitionController Lcom/android/systemui/statusbar/LockscreenShadeTransitionController;'],
    ui+'statusbar.LockscreenShadeTransitionController':['goToLockedShade(Landroid/view/View;Z)V'],
    ui+'statusbar.notification.stack.MediaContainerView':['parent Lcom/android/systemui/statusbar/notification/row/ExpandableView;'],
    ui+'media.controls.ui.view.MediaScrollView':['parent Landroid/widget/HorizontalScrollView;'],
    ui+'statusbar.notification.SourceType$Companion$from$1':['from(Ljava/lang/String;)Lcom/android/systemui/statusbar/notification/SourceType$Companion$from$1;'],
    ui+'statusbar.notification.SourceType':['from(Ljava/lang/String;)Lcom/android/systemui/statusbar/notification/SourceType;'],
    ui+'statusbar.notification.SourceType$Companion':['from(Ljava/lang/String;)Lcom/android/systemui/statusbar/notification/SourceType;'],
    ui+'statusbar.notification.Roundable':[],
    ui+'statusbar.notification.row.ExpandableNotificationRow':['canViewBeDismissed()Z'],
    ui+'statusbar.notification.row.NotificationBackgroundView':[]
}
stock={
    media+'compose.MediaUiBehavior':[],
    compose+'graphics.GraphicsLayerModifierKt':['graphicsLayer(Landroidx/compose/ui/Modifier;Lkotlin/jvm/functions/Function1;)Landroidx/compose/ui/Modifier;'],
    'androidx.compose.runtime.ParcelableSnapshotMutableFloatState':['<init>(F)V'],
    'androidx.compose.runtime.SnapshotMutableFloatStateImpl':['getFloatValue()F','setFloatValue(F)V'],
    compose+'graphics.ReusableGraphicsLayerScope':['setTranslationY(F)V','setShape(Landroidx/compose/ui/graphics/Shape;)V','setClip(Z)V'],
    compose+'graphics.AndroidPath':['<init>(Landroid/graphics/Path;)V'],
    compose+'graphics.Outline$Generic':[],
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
    media+'compose.MediaKt':[],
    media+'viewmodel.MediaViewModel':['getCards()Ljava/util/List;','getCurrentIndex()I'],
    media+'viewmodel.MediaCardViewModel':['getTitle()Ljava/lang/String;'],
    media+'viewmodel.MediaViewModel$cards$2$1$1':[],
    ui+'media.remedia.domain.model.MediaSessionModel':[],
    ui+'common.shared.model.Icon$Loaded':['drawable Landroid/graphics/drawable/Drawable;'],
    ui+'media.remedia.data.model.MediaDataModel':['token Landroid/media/session/MediaSession$Token;'],
    compose+'layout.LayoutCoordinates':[],
    compose+'layout.LayoutCoordinatesKt':['boundsInWindow(Landroidx/compose/ui/layout/LayoutCoordinates;Z)Landroidx/compose/ui/geometry/Rect;'],
    compose+'layout.OnGloballyPositionedModifierKt':['onGloballyPositioned(Landroidx/compose/ui/Modifier;Lkotlin/jvm/functions/Function1;)Landroidx/compose/ui/Modifier;'],
    compose+'geometry.Rect':['left F','top F','right F','bottom F'],
    'kotlin.jvm.functions.Function1':['invoke(Ljava/lang/Object;)Ljava/lang/Object;'],
    'kotlin.Unit':['INSTANCE Lkotlin/Unit;']
}
targets=set(common)|set(view)|set(stock)|{'androidx.compose.runtime.snapshots.SnapshotStateList',
                                        'kotlin.jvm.internal.CallableReference'}

def field_type(found, owner, field):
    for member in found.get(owner, ()):
        if member.startswith(field+' L') and member.endswith(';'):
            return member[len(field)+2:-1].replace('/','.')
    return None

def card_path(found):
    """Follow the same named fields as SceneCardData. Do not certify unknown R8 shapes."""
    vm=media+'viewmodel.MediaViewModel'
    indexed=vm+'$toCardViewModel$1'
    data=ui+'media.remedia.data.model.MediaDataModel'
    token='token Landroid/media/session/MediaSession$Token;'
    if field_type(found,indexed,'$sessionKey'):
        interactor=field_type(found,vm,'interactor')
        repo=field_type(found,interactor,'repository')
        state=field_type(found,repo,'_currentMedia')
        requirements=[
            (indexed,'title Ljava/lang/String;'), (indexed,'$cardPackageName Ljava/lang/String;'),
            (data,'packageName Ljava/lang/String;'), (data,token)]
        missing=[name+'.'+member.split()[0] for name,member in requirements
                 if member not in found.get(name,())]
        if field_type(found,indexed,'$sessionKey')!=field_type(found,data,'instanceId'):
            missing.append('$sessionKey / instanceId type')
        if not any(m.startswith('toList()L') for m in found.get(state,())):
            missing.append('interactor.repository._currentMedia.toList()')
        return 'indexed',missing
    direct=vm+'$cards$2$1$1'
    session=field_type(found,direct,'$session')
    source=field_type(found,session,'$dataModel')
    if source and token in found.get(source,()) and 'title Ljava/lang/String;' in found.get(direct,()):
        return 'direct',[]
    return 'unverified',['session mapping requires a runtime sample']

def check_view_resources(apk, aapt2):
    def dump(*args):
        return subprocess.check_output([aapt2,'dump',*args],encoding='utf8',errors='replace')
    ids={name:value for value,name in re.findall(r'resource (0x[0-9a-f]+) id/(\w+)',dump('resources',apk))}
    expected={
        'super_notification_shade': (legacy, ['scrim_behind','keyguard_bouncer_container']),
        'keyguard_media_container': (ui+'statusbar.notification.stack.MediaContainerView', []),
        'media_carousel': ('FrameLayout', ['media_carousel_scroller']),
        'media_session_view_with_suggestion': (None, ['album_art','header_title','header_artist',
                                                      'actionNext','actionPrev','actionPlayPause']),
    }
    required=set('start_button end_button notification_stack_scroller device_entry_icon_view device_entry_icon_fg device_entry_icon_bg bc_smartspace_view date_smartspace_view'.split())
    failures=[]
    for layout,(root,children) in expected.items():
        required.update(children)
        tree=dump('xmltree',apk,'--file','res/layout/'+layout+'.xml')
        elements=re.findall(r'E: (\S+)',tree)
        if root and elements[:1]!=[root]: failures.append((layout,root))
        if layout=='media_carousel' and elements[1:3]!=[ui+'media.controls.ui.view.MediaScrollView','LinearLayout']:
            failures.append((layout,'carousel strip'))
        bound=set(re.findall(r'android:id\(0x010100d0\)=@(0x[0-9a-f]+)',tree))
        failures.extend((layout,key) for key in children if ids.get(key) not in bound)
    failures.extend(('id',name) for name in sorted(required-ids.keys()))
    print('View resources:',len(required & ids.keys()),'/',len(required),'IDs,',len(expected),'layouts,',len(failures),'mismatches')
    for item in failures: print('MISSING',*item)
    return not failures

def has_any(found, options):
    return any(item in found.get(name,set()) for name,item in options)

def check(apk,aapt2=None):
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
    skip_legacy_bouncer = mode is stock and has_any(found, [(ui+'shade.NotificationShadeWindowState','bouncerShowing Z')])
    expected=[]
    missing=[]
    optional_stock={
        ui+'scene.shared.model.Scenes',
        'com.android.compose.animation.scene.content.state.TransitionState$Idle',
        'androidx.compose.runtime.SnapshotMutableFloatStateImpl',
        ui+'keyguard.ui.viewmodel.KeyguardMediaViewModel',
        media+'viewmodel.MediaViewModel',
        compose+'layout.LayoutCoordinatesKt',
        media+'viewmodel.MediaCardViewModel',
        ui+'media.remedia.domain.model.MediaSessionModel',
        ui+'media.remedia.data.model.MediaDataModel',
    }
    for group in (common,mode):
        for name,items in group.items():
            if group is view and name in (ui+'statusbar.notification.SourceType$Companion$from$1',
                                          ui+'statusbar.notification.SourceType',
                                          ui+'statusbar.notification.SourceType$Companion'):
                continue
            if skip_legacy_bouncer and name in ('com.android.keyguard.KeyguardUpdateMonitor',):
                continue
            if group is stock and name in optional_stock:
                continue
            for item in items:
                if skip_legacy_bouncer and name==controller and item.startswith('mKeyguardUpdateMonitor '):
                    continue
                expected.append((name,item))
                if item not in found.get(name,set()):
                    missing.append((name,item))
    if mode is view:
        source_opts=[
            (ui+'statusbar.notification.SourceType$Companion$from$1','from(Ljava/lang/String;)Lcom/android/systemui/statusbar/notification/SourceType$Companion$from$1;'),
            (ui+'statusbar.notification.SourceType','from(Ljava/lang/String;)Lcom/android/systemui/statusbar/notification/SourceType;'),
            (ui+'statusbar.notification.SourceType$Companion','from(Ljava/lang/String;)Lcom/android/systemui/statusbar/notification/SourceType;'),
        ]
        expected.append((ui+'statusbar.notification.SourceType','from(String)'))
        if not has_any(found,source_opts): missing.append((ui+'statusbar.notification.SourceType','from(String)'))
        round_opts=[
            (ui+'statusbar.notification.Roundable','requestRoundness(FFLcom/android/systemui/statusbar/notification/SourceType$Companion$from$1;Z)Z'),
            (ui+'statusbar.notification.Roundable','requestRoundness(FFLcom/android/systemui/statusbar/notification/SourceType;Z)Z'),
        ]
        expected.append((ui+'statusbar.notification.Roundable','requestRoundness(...)'))
        if not has_any(found,round_opts): missing.append((ui+'statusbar.notification.Roundable','requestRoundness(...)'))
        bg_opts=[
            (ui+'statusbar.notification.row.NotificationBackgroundView','getActualHeight$1()I'),
            (ui+'statusbar.notification.row.NotificationBackgroundView','getActualHeight()I'),
        ]
        expected.append((ui+'statusbar.notification.row.NotificationBackgroundView','getActualHeight()I'))
        if not has_any(found,bg_opts): missing.append((ui+'statusbar.notification.row.NotificationBackgroundView','getActualHeight()I'))
    if mode is stock:
        kmvm=ui+'keyguard.ui.viewmodel.KeyguardMediaViewModel'
        kmvm_members=found.get(kmvm,set())
        expected.append((kmvm,'isMediaVisible or isMediaVisible$delegate'))
        if not any(m=='isMediaVisible()Z' or m.startswith('isMediaVisible$delegate ') for m in kmvm_members):
            missing.append((kmvm,'isMediaVisible or isMediaVisible$delegate'))
        expected.append((kmvm,'media behavior or verified lockscreen route'))
        behavior_type='Lcom/android/systemui/media/remedia/ui/compose/MediaUiBehavior;'
        behavior_member=any(
            m.endswith(' '+behavior_type) or m.startswith('getMediaUiBehavior()'+behavior_type)
            for m in kmvm_members
        )
        behavior_class=ui+'media.remedia.ui.compose.MediaUiBehavior' in found
        behavior_carousel=any(
            m.startswith('CardCarousel(') and behavior_type in m
            for m in found.get(media+'compose.MediaKt',set())
        )
        if not behavior_member:
            lock_route=any(m.startswith('Media(') and m.count(behavior_type)==1
                           and m.count('/Media$Location;')==1 for m in found.get(media+'compose.MediaKt',()))
            if not (behavior_class and behavior_carousel and lock_route):
                missing.append((kmvm,'media behavior or verified lockscreen route'))
            else:
                print('Media behavior: location route (no owner field)')
        mvm=media+'viewmodel.MediaViewModel'
        mvm_members=found.get(mvm,set())
        expected.append((mvm,'getCards() or cards$delegate'))
        if not any(m=='getCards()Ljava/util/List;' or m.startswith('cards$delegate ') for m in mvm_members):
            missing.append((mvm,'getCards() or cards$delegate'))
        expected.append((mvm,'getCurrentIndex() or currentIndex$delegate'))
        if not any(m=='getCurrentIndex()I' or m.startswith('currentIndex$delegate ') for m in mvm_members):
            missing.append((mvm,'getCurrentIndex() or currentIndex$delegate'))
        expected.append((compose+'layout.LayoutCoordinatesKt','boundsInWindow(coords[,clip])'))
        if not has_any(found,[
            (compose+'layout.LayoutCoordinatesKt','boundsInWindow(Landroidx/compose/ui/layout/LayoutCoordinates;Z)Landroidx/compose/ui/geometry/Rect;'),
            (compose+'layout.LayoutCoordinatesKt','boundsInWindow(Landroidx/compose/ui/layout/LayoutCoordinates;)Landroidx/compose/ui/geometry/Rect;'),
        ]):
            missing.append((compose+'layout.LayoutCoordinatesKt','boundsInWindow(coords[,clip])'))
        path, problems=card_path(found)
        print('Card model:',path)
        expected.append((mvm,'session mapping'))
        if problems:
            missing.append((mvm,', '.join(problems)))
        for getter in ('getFloatValue()F','setFloatValue(F)V'):
            expected.append(('androidx.compose.runtime.ParcelableSnapshotMutableFloatState',getter))
            if not has_any(found,[
                ('androidx.compose.runtime.ParcelableSnapshotMutableFloatState',getter),
                ('androidx.compose.runtime.SnapshotMutableFloatStateImpl',getter),
            ]):
                missing.append(('androidx.compose.runtime.ParcelableSnapshotMutableFloatState',getter))
        expected.append((compose+'graphics.Outline$Generic','<init>(Path|AndroidPath)'))
        if not has_any(found,[
            (compose+'graphics.Outline$Generic','<init>(Landroidx/compose/ui/graphics/AndroidPath;)V'),
            (compose+'graphics.Outline$Generic','<init>(Landroidx/compose/ui/graphics/Path;)V'),
        ]):
            missing.append((compose+'graphics.Outline$Generic','<init>(Path|AndroidPath)'))
        expected.append((compose+'layout.LayoutCoordinates','isAttached()Z'))
        if not has_any(found,[
            (compose+'layout.LayoutCoordinates','isAttached$1()Z'),
            (compose+'layout.LayoutCoordinates','isAttached()Z'),
        ]):
            missing.append((compose+'layout.LayoutCoordinates','isAttached()Z'))
        expected.append((ui+'scene.shared.model.Scenes','Lockscreen'))
        if not has_any(found,[
            (ui+'scene.shared.model.Scenes','Lockscreen Lcom/android/compose/animation/scene/SceneKey;'),
            (ui+'scene.shared.model.Scenes','getLockscreen()Lcom/android/compose/animation/scene/SceneKey;'),
        ]):
            missing.append((ui+'scene.shared.model.Scenes','Lockscreen'))
        for field_name,getter_name in [
            ('currentScene Lcom/android/compose/animation/scene/SceneKey;','getCurrentScene()Lcom/android/compose/animation/scene/SceneKey;'),
            ('currentOverlays ', 'getCurrentOverlays()Ljava/util/Set;'),
        ]:
            idle_cls='com.android.compose.animation.scene.content.state.TransitionState$Idle'
            expected.append((idle_cls,field_name.strip()))
            idle_members=found.get(idle_cls,set())
            if not any(m==getter_name or (field_name.endswith(' ') and m.startswith(field_name)) or m==field_name for m in idle_members):
                missing.append((idle_cls,field_name.strip()))
        init=(scene,'init(...SceneDataSourceDelegator...)')
        expected.append(init)
        if not any(m.startswith('init(') and '/SceneDataSourceDelegator;' in m for m in found[scene]):
            missing.append(init)
        signatures=[m for m in found.get(media+'compose.MediaKt',set()) if m.startswith('Media(')
                    and m.count('/MediaUiBehavior;')==1 and m.count('/Media$Location;')==1]
        print('Location-aware Media overloads:',len(signatures))
        if not signatures: missing.append((media+'compose.MediaKt','Media(...MediaUiBehavior...Media$Location...)'))
        expected.append((media+'compose.MediaKt','Media'))
        carousels=[m for m in found.get(media+'compose.MediaKt',set()) if m.startswith('CardCarousel(')
                   and 'Lcom/android/systemui/media/remedia/ui/viewmodel/MediaViewModel;' in m
                   and 'Lcom/android/systemui/media/remedia/ui/compose/MediaUiBehavior;' in m
                   and 'Landroidx/compose/ui/Modifier;' in m
                   and 'Landroidx/compose/runtime/Composer;I' in m
                   and m.endswith(')V')]
        print('CardCarousel overloads:',len(carousels))
        expected.append((media+'compose.MediaKt','CardCarousel'))
        if not carousels: missing.append((media+'compose.MediaKt','CardCarousel(...MediaViewModel...MediaUiBehavior...Modifier...Composer...I)V'))
    print(apk, 'Scene' if mode is stock else 'View',len(expected)-len(missing),'/',len(expected))
    for item in missing: print('MISSING',*item)
    layouts_ok=mode is stock or not aapt2 or check_view_resources(apk,aapt2)
    return not missing and layouts_ok

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--aapt2',help='Also check View resource IDs and compiled XML layouts')
    parser.add_argument('apk',nargs='+')
    args=parser.parse_args()
    sys.exit(0 if all([check(path,args.aapt2) for path in args.apk]) else 1)
