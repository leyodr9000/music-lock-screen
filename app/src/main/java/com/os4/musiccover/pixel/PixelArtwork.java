package com.os4.musiccover.pixel;

import android.graphics.*;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.text.*;
import android.view.View;

/** Lock screen artwork and lyrics, rendered behind the native Pixel views. */
final class PixelArtwork extends View {
    private final PixelHost host;
    final float dp;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final TextPaint ink=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box=new RectF();
    private final Rect source=new Rect();
    private final Matrix squareMatrix=new Matrix();
    private Bitmap squareArt;
    private BitmapShader squareShader,previousShader;
    private RenderNode blur=new RenderNode("Album wash"),oldWash=new RenderNode("Previous album");
    // Only the module's own artwork/lyric drawing commands. Do not record
    // the system player, wallpaper, notifications or credential surface.
    private final RenderNode foreground=new RenderNode("Lock artwork");
    private Bitmap outgoing;
    private float shadeFade;
    private int blurStep;
    private final RenderEffect[] shadeBlur=new RenderEffect[9];

    void shade(float pull) {
        float next=PixelMotion.range(pull,.005f,.205f);
        if (next==shadeFade) return;
        shadeFade=next;
        // Blur the rear artwork only. SystemUI draws and blurs the actual
        // wallpaper, while text and buttons stay in their own sharp layers.
        int step=Math.round(8*next);
        if (step!=blurStep) {
            if (step>0 && shadeBlur[step]==null) {
                float r=dp*step*1.35f;
                shadeBlur[step]=RenderEffect.createBlurEffect(r,r,Shader.TileMode.CLAMP);
            }
            setRenderEffect(shadeBlur[step]);
            blurStep=step;
        }
        invalidate();
    }

    private long changedAt;
    private float mix=1;
    private int direction;
    private static final int RADIUS=10;
    private static final class Neighbor {
        final RenderNode node=new RenderNode("Lyric row");
        String title,translation;
        int align;
        float baseline,size;
        Neighbor(RenderEffect blur) { node.setRenderEffect(blur); }

        boolean matches(String text,String sub,int gravity,float font,float px,int width,int height) {
            return node.hasDisplayList() && title!=null && title.equals(text) && translation.equals(sub)
                    && align==gravity && baseline==font && size==px
                    && node.getWidth()==width && node.getHeight()==height;
        }
    }
    // Split once at the larger font size. A focus change must never move
    // a word between rows or resize the type. Very long tails can still pan.
    private static final class Wrap {
        String value,first,second;
        float size,width;
        void measure(TextPaint paint,String text,float font,float available) {
            if (size==font && width==available && text.equals(value)) return;
            size=font;
            width=available;
            first=value=text;
            second=null;
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            paint.setTextSize(font);
            int n=paint.breakText(text,true,available,null);
            if (n<=0 || n>=text.length()) return;
            if (Character.isLowSurrogate(text.charAt(n))) n--;
            int space=text.lastIndexOf(' ',n);
            if (space>n*.65f) n=space+1;
            if (n<=0 || n>=text.length()) return;
            first=text.substring(0,n);
            second=text.substring(n);
        }
    }
    private final Wrap[] wraps=new Wrap[2*RADIUS+1];
    private final float[] extensions=new float[2*RADIUS+1];
    private final Neighbor[] neighbors=new Neighbor[RADIUS*2+1];
    private final RenderEffect haze;
    private final Paint fade=new Paint();
    private Bitmap cached;
    private int cachedWidth,cachedHeight;
    private Shader shade;
    private float amount,position,presence=1,page,touch;
    private boolean presented=true,pressed;
    private final SpringDriver appearance=new SpringDriver(v -> {presence=v;invalidate();});
    private final SpringDriver pageMotion=new SpringDriver(v -> {page=v;invalidate();});
    private final SpringDriver pressure=new SpringDriver(v -> {touch=v;invalidate();});
    private boolean target,lastLive;
    private float liveOffset,liveStart;
    private int focus=-1,origin=-1;
    private boolean paired;
    private float spread;
    private final SpringDriver pairing=new SpringDriver(v -> {spread=v;invalidate();});
    private final SpringDriver flip=new SpringDriver(v -> {amount=v;invalidate();});
    private final SpringDriver follow=new SpringDriver(v -> {position=v;invalidate();});
    private final Shader coverMask=new LinearGradient(0,0,0,1,new int[]{0,Color.BLACK,Color.BLACK,0},
            new float[]{0,.18f,.8f,1},Shader.TileMode.CLAMP);
    private final Shader lyricMask=new LinearGradient(0,0,0,1,
            new int[]{0,0x22ffffff,Color.BLACK,Color.BLACK,0x22ffffff,0},
            new float[]{0,.083f,.215f,LyricLayout.FADE_START,.917f,1},Shader.TileMode.CLAMP);
    private final Matrix maskMatrix=new Matrix();
    private final Shader sungMask=new LinearGradient(-1,0,1,0,Color.WHITE,0x88ffffff,Shader.TileMode.CLAMP);
    private final Matrix sungMatrix=new Matrix();
    private void mask(Shader shader,float top,float bottom) {
        maskMatrix.setScale(1,Math.max(1,bottom-top));
        maskMatrix.postTranslate(0,top);
        shader.setLocalMatrix(maskMatrix);
        fade.setShader(shader);
    }

    void touch(boolean down) {
        if (pressed==down) return;
        pressed=down;
        pressure.press(touch,down);
    }

    void present(boolean show) {
        if (presented==show) return;
        presented=show;
        appearance.move(presence,show?1:0,MotionSpring.ART,false,0,0);
    }

    void resetPage() {
        appearance.cancel();
        pageMotion.cancel();
        pressure.cancel();
        pressed=false;
        touch=0;
        presented=!host.wallpaper && host.motion.open>0;
        presence=presented?1:0;
        flip.cancel();
        follow.cancel();
        pairing.cancel();
        paired=false;
        spread=0;
        target=!host.wallpaper && host.words();
        page=amount=target ? 1 : 0;
        focus=-1;
    }

    PixelArtwork(PixelHost owner) {
        super(owner.root.getContext());
        host=owner;
        dp=getResources().getDisplayMetrics().density;
        blur.setRenderEffect(RenderEffect.createBlurEffect(44*dp,44*dp,Shader.TileMode.CLAMP));
        oldWash.setRenderEffect(RenderEffect.createBlurEffect(44*dp,44*dp,Shader.TileMode.CLAMP));
        haze=RenderEffect.createBlurEffect(dp,dp,Shader.TileMode.CLAMP);
        fade.setBlendMode(BlendMode.DST_IN);
    }

    @Override protected void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        host.updateLanguage(configuration);
        host.dock.palette.refreshSystem();
    }

    void changeArt(Bitmap old,Bitmap next,long start,int travel) {
        if (old==null || old.isRecycled() || next==null || old!=cached || !blur.hasDisplayList()) return;
        previousShader=old==squareArt ? squareShader : null;
        squareArt=null;
        squareShader=null;
        RenderNode spare=oldWash;
        oldWash=blur; blur=spare;
        cached=null;
        outgoing=old;
        if (presented && !target && !host.wallpaper)
            appearance.move(presence,1,MotionSpring.ART,false,0,-9);
        changedAt=start;
        direction=travel;
        mix=0;
    }

    float lyricAmount() { return amount; }

    void clearTransition() {
        previousShader=null;
        if (outgoing!=null) oldWash.discardDisplayList();
        outgoing=null; mix=1; direction=0;
    }

    int draws;
    @Override protected void onDraw(Canvas c) {
        draws++;
        try {
            if (host.wakeWash || host.shadeWash) {
                // Never reuse the outgoing track's blur after a sleeping track change.
                Bitmap art=host.image;
                if (art!=null && !art.isRecycled()) background(c,art,getWidth(),getHeight());
                else c.drawColor(0xff182438);
                return;
            }
            if (host.credentialWash) {
                c.drawColor(0xff182438);
                if (blur.hasDisplayList() && c.isHardwareAccelerated()) c.drawRenderNode(blur);
                c.drawColor(Color.argb(.27f+.23f*amount,0f,0f,0f));
                if (host.entry.scene==null && c.isHardwareAccelerated() && foreground.hasDisplayList()) {
                    if (host.albumSwipe.alpha>0 && cached==host.image && foreground.getWidth()==getWidth()
                            && foreground.getHeight()==getHeight()) drawForeground(c);
                    else foreground.discardDisplayList();
                }
                return;
            }
            if (!host.visible || host.motion.open<=0) return;
            float w=getWidth(),h=getHeight(),a=host.stageTop,b=host.stageBottom;
            if (host.entry.scene==null && host.sceneContent<1 && host.sceneContent>0)
                b=Math.max(b,host.unfoldedArtBottom);
            long now=SystemClock.elapsedRealtime();
            boolean words=host.words();
            if (target!=words) {
                target=words;
                flip.to(amount,target?1:0,MotionSpring.SLOW);
                pageMotion.move(page,target?1:0,MotionSpring.ART,false,0,0);
                if (target && amount==0) focus=-1;
            }
            if (outgoing!=null) {
                mix=PixelMotion.artBlend(now-changedAt);
                if (mix>=1 || outgoing.isRecycled()) clearTransition();
                else postInvalidateOnAnimation();
            }
            Bitmap art=host.image;
            boolean album=host.style!=2 && art!=null && !art.isRecycled();
            if (host.style!=1 && !host.tablet.split || !album || art!=squareArt) {
                squareArt=null;
                squareShader=null;
            }
            if (album) background(c,art,(int)w,(int)h);
            else if (target || amount>0) c.drawColor(host.style==2 ? 0xbb080e17 : 0xff0d121b);
            if (host.entry.scene==null && c.isHardwareAccelerated()) {
                foreground.setPosition(0,0,getWidth(),getHeight());
                RecordingCanvas content=foreground.beginRecording();
                try { renderStage(content,w,h,a,b,now,art,album); }
                finally { foreground.endRecording(); }
                drawForeground(c);
            } else renderStage(c,w,h,a,b,now,art,album);
        } catch(Throwable t) { host.fail(t); }
    }

    private void drawForeground(Canvas c) {
        float alpha=host.albumSwipe.alpha;
        foreground.setAlpha(alpha);
        foreground.setTranslationY(-18*dp*(1-alpha));
        c.drawRenderNode(foreground);
    }

    private void renderStage(Canvas c,float w,float h,float a,float b,long now,Bitmap art,boolean album) {
        int columnSave=c.getSaveCount();
        if (host.coverWindow.columnWidth>0 && host.coverWindow.columnWidth<w) {
            c.save();
            w=host.coverWindow.columnWidth;
            c.translate(host.coverWindow.columnLeft,0);
            c.clipRect(0,0,w,h);
        }
        if (album) {
            if (b-a>28*dp && amount<1 && host.sceneContent>0) {
                int save=c.save();
                float zoom=ShadeMotion.coverScale(presence,page,touch,host.style==1)-.075f*shadeFade;
                if (host.sceneContent<1)
                    c.saveLayerAlpha(0,a-6*dp,w,b+6*dp,Math.round(255*host.sceneContent));
                // Clip the bounce to the stage, away from the date and player.
                float overshoot=host.entry.scene==null ? 6*dp : 0;
                c.clipRect(0,a-overshoot,w,b+overshoot);
                c.translate(0,((1-presence)*24-host.motion.exit*24-page*13)*dp);
                c.scale(zoom,zoom,w/2,(a+b)/2);
                if (outgoing!=null) cover(c,outgoing,w,a,b,1,-direction*mix);
                cover(c,art,w,a,b,mix,direction*(1-mix));
                c.restoreToCount(save);
            }
        }
        boolean report=target && amount>.8f && host.sceneContent>.95f && shadeFade<.1f;
        if (!report || !host.hasWords() || b-a<=54*dp || host.playback==null)
            host.resolver.resetRendering();
        if (report && (b-a<=54*dp || host.playback==null))
            host.resolver.frame(host.playback==null ? "no-playback" : "no-space");
        if (amount>0 && b-a>54*dp && host.playback!=null && host.sceneContent>0) {
            int saved=c.save();
            // Layer bounds alone do not clip text during page/line animations.
            if (host.entry.scene!=null || host.tablet.split) c.clipRect(0,a,w,b);
            if (host.sceneContent<1)
                c.saveLayerAlpha(0,a-6*dp,w,b+6*dp,Math.round(255*host.sceneContent));
            if (host.hasWords()) {
                boolean drawn=lyrics(c,w,a,b,now);
                if (report) host.resolver.frame(drawn ? "drawn" : "no-visible-line");
            } else if (target) {
                if (report) host.resolver.frame(host.resolver.loading() ? "waiting" : "empty");
                // Avoid flashing a loading message between two wallpaper lyric frames.
                if (!host.waitingForTrack && !host.track.holdingLyricLayout()) {
                    String message=host.resolver.loading() ? host.text.loading : host.text.empty;
                    text(c,w,message,(a+b)/2,17*dp,.72f*amount*(1-shadeFade),false,-1,host.align);
                }
            }
            c.restoreToCount(saved);
        }
        c.restoreToCount(columnSave);
    }

    private void background(Canvas c,Bitmap art,int w,int h) {
        if (cached!=art || cachedWidth!=w || cachedHeight!=h || !blur.hasDisplayList()) {
            cached=art; cachedWidth=w; cachedHeight=h;
            blur.setPosition(0,0,w,h);
            RecordingCanvas layer=blur.beginRecording();
            try {
                float scale=Math.max((float)w/art.getWidth(),(float)h/art.getHeight());
                float x=(w-art.getWidth()*scale)/2,y=(h-art.getHeight()*scale)/2;
                box.set(x,y,w-x,h-y);
                paint.setAlpha(255);
                layer.drawBitmap(art,null,box,paint);
            } finally { blur.endRecording(); }
            shade=new LinearGradient(0,0,0,h,new int[]{0x57000000,0,0x29000000},null,Shader.TileMode.CLAMP);
        }
        c.drawColor(0xff182438);
        if (c.isHardwareAccelerated()) {
            float weight=LyricLayout.backdropWeight(host.style==1,amount);
            if (outgoing!=null && oldWash.hasDisplayList()) {
                oldWash.setAlpha(weight*(1-mix)/(1-weight*mix));
                c.drawRenderNode(oldWash);
            }
            blur.setAlpha(weight*mix);
            c.drawRenderNode(blur);
        }
        c.drawColor(Color.argb(.27f+.23f*amount,0f,0f,0f));
        paint.setShader(shade);paint.setAlpha(255);
        c.drawRect(0,0,w,h,paint);
        paint.setShader(null);
    }

    private void cover(Canvas c,Bitmap art,float w,float top,float bottom,float opacity,float travel) {
        if (art.isRecycled() || w<=0 || bottom<=top || opacity<=0) return;
        // A full-width crop below the tablet clock would show only a thin
        // slice. Fit the whole cover while retaining the full-window backdrop.
        boolean square=host.style==1 || host.tablet.split && w>1.5f*(bottom-top);
        CoverWindow window=host.coverWindow;
        window.fit(w,top,bottom,square,host.coverHeight,host.bias);
        float edge=window.edge,x=window.left,y=window.top;
        if (!Float.isFinite(edge) || edge<=0) return;
        int side=Math.min(art.getWidth(),art.getHeight());
        int left=(art.getWidth()-side)/2, upper=(art.getHeight()-side)/2;
        source.set(left,upper,left+side,upper+side);
        box.set(x,y,x+edge,y+edge);
        paint.setAlpha(Math.round(255*opacity*(1-amount)*(1-shadeFade)*PixelMotion.range(host.motion.open,.01f,.59f)));
        if (square) {
            // Draw the rounded bitmap in one pass, without a per-frame path clip.
            // The mask stays still while the texture pans between tracks.
            try {
                BitmapShader shader;
                if (art==outgoing) {
                    if (previousShader==null) previousShader=new BitmapShader(art,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                    shader=previousShader;
                } else {
                    if (squareArt!=art) {
                        squareShader=new BitmapShader(art,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                        squareArt=art;
                    }
                    shader=squareShader;
                }
                float overscan=Math.abs(travel)*edge*.085f;
                float scale=(edge+2*overscan)/side;
                squareMatrix.setScale(scale,scale);
                squareMatrix.postTranslate(x-overscan+travel*edge*.08f-left*scale,y-overscan-upper*scale);
                shader.setLocalMatrix(squareMatrix);
                paint.setShader(shader);
                float corner=Math.min(34*dp,edge*.103f);
                c.drawRoundRect(box,corner,corner,paint);
            } catch (RuntimeException unavailable) {
                paint.setShader(null);
                if (squareFallback==null) squareFallback=unavailable.getClass().getSimpleName();
                if (!art.isRecycled()) c.drawBitmap(art,source,box,paint);
            } finally { paint.setShader(null); }
            return;
        }
        int save=c.save();
        try {
            // Fade inside the visible area even when the vertical bias crops the bitmap.
            float start=window.start,end=window.end;
            c.clipRect(0,start,w,end);
            c.saveLayer(box,null);
            c.drawBitmap(art,source,box,paint);
            mask(coverMask,start,end);
            c.drawRect(box,fade);
        } finally { c.restoreToCount(save); }
    }

    String squareFallback;

    private boolean lyrics(Canvas c,float w,float a,float b,long now) {
        boolean drawn=false;
        PlaybackState state=host.playback;
        boolean playing=state.getState()==PlaybackState.STATE_PLAYING;
        long ms=host.position(now);
        boolean live=host.resolver.usingLive();
        if (live!=lastLive) {
            focus=-1;
            lastLive=live;
        }
        int index=host.resolver.index(ms);
        if (target && amount>.8f && host.sceneContent>.95f && shadeFade<.1f && !live)
            host.resolver.rendered(index,playing,now,ms);
        boolean split=host.duet && host.resolver.hasDuet();
        int partner=split ? host.resolver.otherVoice(index,ms) : -1;
        if (partner>=0 && !host.resolver.singing(index,ms)) {
            // A short response ended while the first voice still holds a note.
            index=partner;
            partner=-1;
        }
        boolean pair=partner>=0;
        if (focus<0 || index<0 || Math.abs(index-focus)>1) {
            pairing.cancel();
            spread=pair?1:0;
        } else if (paired!=pair) {
            pairing.to(spread,pair?1:0,MotionSpring.LYRIC);
        }
        paired=pair;
        if (index!=focus) {
            origin=focus;
            liveStart=liveOffset;
            if (focus>=0 && index>=0 && Math.abs(focus-index)==1) {
                follow.move(position,index,MotionSpring.LYRIC,false,0,0);
            } else {
                follow.cancel();
                position=index;
            }
            focus=index;
        }
        float center=(a+b)/2+((1-page)*40+(1-presence)*30+touch*5
                -(host.entry.scene==null?0:24*host.motion.exit))*dp;
        float height=b-a;
        float lineHeight=host.resolver.hasTranslations()?1.95f:1.18f;
        float current=Math.min(host.size*dp,height/lineHeight);
        float other=Math.min(host.neighborSize*dp,height/lineHeight);
        float gap=host.gap*dp;
        if (spread>0) {
            gap=Math.min(gap,height*.16f/spread);
            current=Math.min(current,(height-gap*spread)/((1+spread)*lineHeight));
        }
        float font=Math.max(current,other);
        int radius=LyricLayout.radius(height,font,other*lineHeight+gap,live,RADIUS);
        float emphasis=Math.max(Math.min(origin,index),Math.min(Math.max(origin,index),position));
        // Extra height above and below each center. Interpolate the anchor
        // as the focus moves, so an incoming double line has room to settle.
        float extra=0,historyHeight=0,activeHeight=current*lineHeight;
        boolean wrap=height>=font*(lineHeight+1.2f) && spread==0 && !pair;
        for (int i=index-radius;i<=index+radius;i++) {
            int slot=Math.floorMod(i,wraps.length);
            Wrap item=wraps[slot];
            if (item==null) wraps[slot]=item=new Wrap();
            item.measure(ink,host.resolver.text(i),font,wrap?w-52*dp:Float.MAX_VALUE);
            float add=item.second==null ? 0 : font*1.14f;
            if (live && i<index && !item.value.isEmpty()) historyHeight+=other*lineHeight+gap+add;
            if (i==index) activeHeight+=add;
            extensions[i-index+radius]=extra+add*.5f;
            extra+=add;
        }
        if (live) {
            float goal=LyricLayout.liveOffset(height,historyHeight,activeHeight);
            // Follow the same spring as the rows as the history fills or wraps.
            float progress=origin>=0 && index==origin+1 ? emphasis-origin : 1;
            liveOffset=liveStart+(goal-liveStart)*progress;
            center+=liveOffset;
        }
        float anchor=Math.max(0,Math.min(2*radius-.001f,position-index+radius));
        int near=(int)anchor;
        float offset=extensions[near]+(extensions[near+1]-extensions[near])*(anchor-near);
        boolean sweeping=false;
        int save=c.saveLayerAlpha(0,a,w,b,(int)(255*amount*(1-shadeFade)));
        for (int i=index-radius;i<=index+radius;i++) {
            // A sustained voice may span several short replies. Keep it adjacent
            // to the current reply without drawing completed replies in between.
            int row=pair && i<index ? partner+(i-index+1) : i;
            String title=host.resolver.text(row);
            if (title.isEmpty()) continue;
            float off=i-position;
            float y=center+LyricLayout.distance(off,spread,current,other,gap,lineHeight)
                    +extensions[i-index+radius]-offset;
            // Keep the active font steady as the baseline springs past center.
            float strength=LyricLayout.focus(i-emphasis,spread);
            float size=LyricLayout.size(current,other,strength);
            boolean active=i==index || pair && i==index-1;
            float sung=active ? host.resolver.highlight(row,ms,split) : -1;
            if (active && sung<title.length()) sweeping=true;
            int align=split ? host.resolver.alignment(row,host.align) : host.align;
            String translation=host.translation ? host.resolver.translation(row) : "";
            float opacity=.31f+.69f*strength;
            if (y<a-font*1.8f || y>b+font*1.8f) continue;
            if (y>a && y<b) drawn=true;
            y-=translation.isEmpty()?0:size*.39f;
            Wrap wrapped=wraps[Math.floorMod(i,wraps.length)];
            if (wrap && wrapped.second!=null) {
                float half=size*.57f;
                int cut=wrapped.first.length();
                text(c,w,wrapped.first,y-half,size,opacity,true,Math.min(sung,cut),align);
                drawLine(c,w,wrapped.second,translation,y+half,size,opacity,
                        active?Math.max(0,sung-cut):-1,align);
                continue;
            }
            if (strength>=.5f || !c.isHardwareAccelerated()) {
                drawLine(c,w,title,translation,y,size,opacity,sung,align);
                continue;
            }
            // Keep the same slot when the active index advances. Logical rather
            // than source indices keep sustained duet replies in distinct slots.
            int slot=Math.floorMod(i,neighbors.length);
            Neighbor cache=neighbors[slot];
            if (cache==null) neighbors[slot]=cache=new Neighbor(haze);
            RenderNode rows=cache.node;
            int heightPx=(int)(font*2.7f+4);
            boolean stable=!active && strength==0;
            if (!stable || !cache.matches(title,translation,align,font,size,(int)w,heightPx)) {
                cache.title=null;
                rows.setPosition(0,0,(int)w,heightPx);
                Canvas out=rows.beginRecording();
                try { drawLine(out,w,title,translation,font,size,opacity,sung,align); }
                finally { rows.endRecording(); }
                if (stable) {
                    cache.title=title;
                    cache.translation=translation;
                    cache.align=align;
                    cache.baseline=font;
                    cache.size=size;
                }
            }
            c.save(); c.translate(0,y-font); c.drawRenderNode(rows); c.restore();
        }
        mask(lyricMask,a,b);
        c.drawRect(0,a,w,b,fade);
        c.restoreToCount(save);
        if (!follow.running() && !pairing.running() && playing) {
            if (sweeping && host.sweep)
                postInvalidateOnAnimation();
            else if (sweeping || !live) {
                long delay=host.resolver.frameDelay(ms,state.getPlaybackSpeed());
                if (delay==0) postInvalidateOnAnimation();
                else postInvalidateDelayed(delay);
            }
        }
        return drawn;
    }

    private void drawLine(Canvas out,float w,String title,String translation,float base,float size,
                          float opacity,float sung,int align) {
        text(out,w,title,base,size,opacity,true,sung,align);
        if (!translation.isEmpty()) text(out,w,translation,base+size*.95f,size*.56f,opacity*.77f,false,-1,align);
    }

    private void text(Canvas c,float w,String label,float cy,float size,float alpha,boolean bold,float fill,int align) {
        ink.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        ink.setTextSize(size);ink.setColor(Color.WHITE);
        float max=w-52*dp;
        boolean active=fill>=0;
        String value=label;
        float width=ink.measureText(label);
        if (!active && width>max) {
            value=TextUtils.ellipsize(label,ink,max,TextUtils.TruncateAt.END).toString();
            width=ink.measureText(value);
        }
        float x=align==0 ? 26*dp : align==2 ? w-26*dp-width : (w-width)*.5f;
        float advance=width;
        if (active && fill<value.length()) {
            int whole=(int)fill;
            if (whole>0 && Character.isLowSurrogate(value.charAt(whole))) whole--;
            int next=whole+Character.charCount(value.codePointAt(whole));
            float left=ink.getRunAdvance(value,0,value.length(),0,value.length(),false,whole);
            float right=ink.getRunAdvance(value,0,value.length(),0,value.length(),false,next);
            advance=left+(right-left)*(fill-whole)/(next-whole);
        }
        // Keep the sung word in view without shrinking long lines.
        boolean pan=active && width>max+1;
        if (pan) {
            c.save();
            c.clipRect(26*dp,cy-size,w-26*dp,cy+size);
            x=26*dp-LyricLayout.scroll(advance,width,max);
        }
        if (host.sweep && active && fill<value.length()) {
            float edge=x+advance;
            float band=Math.max(2,ink.getTextSize()*.19f);
            sungMatrix.setScale(band,1);
            sungMatrix.postTranslate(edge,0);
            sungMask.setLocalMatrix(sungMatrix);
            ink.setShader(sungMask);
        }
        ink.setAlpha((int)(alpha*255));
        c.drawText(value,x,cy-(ink.ascent()+ink.descent())*.5f,ink);
        ink.setShader(null);
        if (pan) c.restore();
    }
}
