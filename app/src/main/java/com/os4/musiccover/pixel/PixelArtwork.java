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
    private final Path corners=new Path();
    private RenderNode blur=new RenderNode("Album wash"),oldWash=new RenderNode("Previous album");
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
    private final RenderNode[] neighbors=new RenderNode[RADIUS*2+1];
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
            new float[]{0,.083f,.215f,.785f,.917f,1},Shader.TileMode.CLAMP);
    private final Matrix maskMatrix=new Matrix();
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
    }

    void changeArt(Bitmap old,Bitmap next,long start,int travel) {
        if (old==null || old.isRecycled() || next==null || old!=cached || !blur.hasDisplayList()) return;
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
        if (outgoing!=null) oldWash.discardDisplayList();
        outgoing=null; mix=1; direction=0;
    }

    @Override protected void onDraw(Canvas c) {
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
            if (host.style!=2 && art!=null && !art.isRecycled()) {
                background(c,art,(int)w,(int)h);
                if (b-a>28*dp && amount<1 && host.sceneContent>0) {
                    int save=c.save();
                    float zoom=ShadeMotion.coverScale(presence,page,touch,host.style==1)-.075f*shadeFade;
                    if (host.sceneContent<1)
                        c.saveLayerAlpha(0,a-6*dp,w,b+6*dp,Math.round(255*host.sceneContent));
                    // Clip the bounce to the stage, away from the date and player.
                    c.clipRect(0,a-6*dp,w,b+6*dp);
                    c.translate(0,((1-presence)*24-host.motion.exit*24-page*13)*dp);
                    c.scale(zoom,zoom,w/2,(a+b)/2);
                    if (outgoing!=null) cover(c,outgoing,w,a,b,1,-direction*mix);
                    cover(c,art,w,a,b,mix,direction*(1-mix));
                    c.restoreToCount(save);
                }
            } else if (target || amount>0) {
                // The session can publish text without a bitmap. Never put white
                // lyrics directly on bright wallpaper, even during the first frame.
                c.drawColor(host.style==2 ? 0xbb080e17 : 0xff0d121b);
            }
            boolean report=target && amount>.8f && host.sceneContent>.95f && shadeFade<.1f;
            if (report && (b-a<=54*dp || host.playback==null))
                host.resolver.frame(host.playback==null ? "no-playback" : "no-space");
            if (amount>0 && b-a>54*dp && host.playback!=null && host.sceneContent>0) {
                int saved=c.getSaveCount();
                if (host.sceneContent<1)
                    c.saveLayerAlpha(0,a-6*dp,w,b+6*dp,Math.round(255*host.sceneContent));
                if (host.hasWords()) {
                    boolean drawn=lyrics(c,w,a,b,now);
                    if (report) host.resolver.frame(drawn ? "drawn" : "no-visible-line");
                } else if (target) {
                    if (report) host.resolver.frame(host.resolver.loading() ? "waiting" : "empty");
                    String message=host.resolver.loading() ? host.text.loading : host.text.empty;
                    text(c,w,message,(a+b)/2,17*dp,.72f*amount*(1-shadeFade),false,-1,host.align);
                }
                c.restoreToCount(saved);
            }
        } catch(Throwable t) { host.fail(t); }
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
        float room=bottom-top;
        boolean square=host.style==1;
        float edge=square ? Math.min(w*.85f,room*.96f) : w;
        float x=(w-edge)/2;
        float y=top+(room-edge)*.5f+(square?0:(host.bias-.34f)*room*.23f);
        float pad=Math.min(art.getWidth(),art.getHeight())*.5f;
        int dx=art.getWidth()/2,dy=art.getHeight()/2,r=(int)pad;
        source.set(dx-r,dy-r,dx+r,dy+r);
        box.set(x,y,x+edge,y+edge);
        paint.setAlpha(Math.round(255*opacity*(1-amount)*(1-shadeFade)*PixelMotion.range(host.motion.open,.01f,.59f)));
        int save=c.save();
        if (square) {
            corners.reset();
            float corner=Math.min(34*dp,edge*.103f);
            corners.addRoundRect(box,corner,corner,Path.Direction.CW);
            c.clipPath(corners);
            // Pan within a fixed mask. Overscan keeps both edges covered.
            float overscan=Math.abs(travel)*edge*.085f;
            box.inset(-overscan,-overscan);
            box.offset(travel*edge*.08f,0);
            c.drawBitmap(art,source,box,paint);
        } else {
            // Fade inside the visible area even when the vertical bias crops the bitmap.
            float start=Math.max(y,top-6*dp),end=Math.min(y+edge,bottom+6*dp);
            c.clipRect(0,start,w,end);
            c.saveLayer(box,null);
            c.drawBitmap(art,source,box,paint);
            mask(coverMask,start,end);
            c.drawRect(box,fade);
        }
        c.restoreToCount(save);
    }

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
            if (focus>=0 && index>=0 && Math.abs(focus-index)==1) {
                follow.move(position,index,MotionSpring.LYRIC,false,0,0);
            } else {
                follow.cancel();
                position=index;
            }
            focus=index;
        }
        float center=(a+b)/2+((1-page)*40+(1-presence)*30+touch*5)*dp;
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
        int radius=Math.min(RADIUS,2+(int)Math.ceil((height*.5f+font)/(other*lineHeight+gap)));
        float emphasis=Math.max(Math.min(origin,index),Math.min(Math.max(origin,index),position));
        boolean sweeping=false;
        int save=c.saveLayerAlpha(0,a,w,b,(int)(255*amount*(1-shadeFade)));
        for (int i=index-radius;i<=index+radius;i++) {
            // A sustained voice may span several short replies. Keep it adjacent
            // to the current reply without drawing completed replies in between.
            int row=pair && i<index ? partner+(i-index+1) : i;
            String title=host.resolver.text(row);
            if (title.isEmpty()) continue;
            float off=i-position;
            float y=center+LyricLayout.distance(off,spread,current,other,gap,lineHeight);
            // Keep the active font steady as the baseline springs past center.
            float strength=LyricLayout.focus(i-emphasis,spread);
            float size=LyricLayout.size(current,other,strength);
            boolean active=i==index || pair && i==index-1;
            float sung=active ? host.resolver.highlight(row,ms,split) : -1;
            if (active && sung<title.length()) sweeping=true;
            int align=split ? host.resolver.alignment(row,host.align) : host.align;
            String translation=host.translation ? host.resolver.translation(row) : "";
            float opacity=.31f+.69f*strength;
            if (y<a-font*1.2f || y>b+font*1.2f) continue;
            if (y>a && y<b) drawn=true;
            y-=translation.isEmpty()?0:size*.39f;
            boolean soft=strength<.5f && c.isHardwareAccelerated();
            int slot=i-index+RADIUS;
            RenderNode rows=neighbors[slot];
            int heightPx=(int)(font*2.7f+4);
            Canvas out=c;
            if (soft) {
                if (rows==null) neighbors[slot]=rows=new RenderNode("Lyric row");
                rows.setPosition(0,0,(int)w,heightPx);
                rows.setRenderEffect(haze);
                out=rows.beginRecording();
            }
            try {
                float base=soft ? font : y;
                text(out,w,title,base,size,opacity,true,sung,align);
                if (!translation.isEmpty()) text(out,w,translation,base+size*.95f,size*.56f,opacity*.77f,false,-1,align);
            } finally {
                if (soft) rows.endRecording();
            }
            if (soft) {
                c.save(); c.translate(0,y-font); c.drawRenderNode(rows); c.restore();
            }
        }
        mask(lyricMask,a,b);
        c.drawRect(0,a,w,b,fade);
        c.restoreToCount(save);
        if (!follow.running() && !pairing.running() && playing) {
            if (sweeping)
                postInvalidateDelayed(16);
            else if (!live) postInvalidateDelayed(40);
        }
        return drawn;
    }

    private void text(Canvas c,float w,String label,float cy,float size,float alpha,boolean bold,float fill,int align) {
        ink.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        ink.setTextSize(size);ink.setColor(Color.WHITE);
        float max=w-52*dp;
        boolean active=fill>=0;
        String value=active ? label : TextUtils.ellipsize(label,ink,max,TextUtils.TruncateAt.END).toString();
        float width=ink.measureText(value);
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
            ink.setShader(new LinearGradient(edge-band,0,edge+band,0,Color.WHITE,0x88ffffff,Shader.TileMode.CLAMP));
        }
        ink.setAlpha((int)(alpha*255));
        c.drawText(value,x,cy-(ink.ascent()+ink.descent())*.5f,ink);
        ink.setShader(null);
        if (pan) c.restore();
    }
}
