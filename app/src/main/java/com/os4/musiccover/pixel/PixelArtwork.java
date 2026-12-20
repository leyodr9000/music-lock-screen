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
    private long flipStart,focusStart;
    private float from,amount;
    private boolean target, lastLive;
    private int focus=-1,previous=-1;
    private static float clamp(float v) { return Math.max(0,Math.min(1,v)); }

    PixelArtwork(PixelHost owner) {
        super(owner.root.getContext());
        host=owner;
        dp=getResources().getDisplayMetrics().density;
        blur.setRenderEffect(RenderEffect.createBlurEffect(44*dp,44*dp,Shader.TileMode.CLAMP));
        oldWash.setRenderEffect(RenderEffect.createBlurEffect(44*dp,44*dp,Shader.TileMode.CLAMP));
        haze=RenderEffect.createBlurEffect(dp,dp,Shader.TileMode.CLAMP);
        fade.setBlendMode(BlendMode.DST_IN);
    }

    void changeArt(Bitmap old,Bitmap next,long start,int travel) {
        if (old==null || old.isRecycled() || next==null || old!=cached || !blur.hasDisplayList()) return;
        RenderNode spare=oldWash;
        oldWash=blur; blur=spare;
        cached=null;
        outgoing=old;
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
            if (target!=host.words()) {
                target=!target;
                from=amount; flipStart=now;
                if (target) previous=focus=-1;
            }
            float t=clamp((now-flipStart)/380f);
            amount=from+((target?1:0)-from)*t*t*(3-2*t);
            if (t<1) postInvalidateOnAnimation();
            if (outgoing!=null) {
                mix=PixelMotion.range(now-changedAt,0,PixelMotion.ART_MS);
                if (mix>=1 || outgoing.isRecycled()) clearTransition();
                else postInvalidateOnAnimation();
            }
            Bitmap art=host.image;
            if (host.style!=2 && art!=null && !art.isRecycled()) {
                background(c,art,(int)w,(int)h);
                if (b-a>28*dp && amount<1 && host.sceneContent>0) {
                    int save=c.save();
                    float open=host.motion.open;
                    float zoom=1-.15f*(1-open)-.035f*amount-.075f*shadeFade;
                    if (host.sceneContent<1)
                        c.saveLayerAlpha(0,a-6*dp,w,b+6*dp,Math.round(255*host.sceneContent));
                    c.translate(0,((1-open)*18-host.motion.exit*24)*dp);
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
            if (amount>0 && b-a>54*dp && host.playback!=null && host.sceneContent>0) {
                int saved=c.getSaveCount();
                if (host.sceneContent<1)
                    c.saveLayerAlpha(0,a-6*dp,w,b+6*dp,Math.round(255*host.sceneContent));
                if (host.hasWords()) lyrics(c,w,a,b,now);
                else if (target) {
                    String message=host.resolver.loading() ? "正在读取歌词…" : "暂时没有歌词";
                    text(c,w,message,(a+b)/2,17*dp,.72f*amount*(1-shadeFade),false,-1);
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
            fade.setShader(new LinearGradient(0,start,0,end,new int[]{0,Color.BLACK,Color.BLACK,0},
                new float[]{0,.18f,.8f,1},Shader.TileMode.CLAMP));
            c.drawRect(box,fade);
        }
        c.restoreToCount(save);
    }

    private void lyrics(Canvas c,float w,float a,float b,long now) {
        PlaybackState state=host.playback;
        boolean playing=state.getState()==PlaybackState.STATE_PLAYING;
        long ms=host.position(now);
        boolean live=host.resolver.usingLive();
        if (live!=lastLive) {
            previous=focus=-1;
            lastLive=live;
        }
        int index=host.resolver.index(ms);
        if (index!=focus) {
            previous=Math.abs(focus-index)==1 && focus>=0 ? focus : index;
            focus=index; focusStart=now;
        }
        float progress=clamp((now-focusStart)/480f);
        float easing=1-(float)Math.pow(1-progress,3);
        float center=(a+b)/2+(1-amount)*14*dp;
        float height=b-a;
        float lineHeight=host.resolver.hasTranslations()?1.95f:1.18f;
        float current=Math.min(host.size*dp,height/lineHeight);
        float other=Math.min(host.neighborSize*dp,height/lineHeight);
        float gap=host.gap*dp;
        float font=Math.max(current,other);
        int radius=Math.min(RADIUS,2+(int)Math.ceil((height*.5f+font)/(other*lineHeight+gap)));
        float sung=index<0 ? 0 : host.resolver.highlight(index,ms);
        int save=c.saveLayerAlpha(0,a,w,b,(int)(255*amount*(1-shadeFade)));
        for (int i=index-radius;i<=index+radius;i++) {
            String title=host.resolver.text(i);
            if (title.isEmpty()) continue;
            float off=i-previous-(index-previous)*easing;
            float y=center+LyricLayout.distance(off,current,other,gap,lineHeight);
            float strength=LyricLayout.focus(off);
            float size=LyricLayout.size(current,other,strength);
            boolean active=i==index;
            String translation=host.translation ? host.resolver.translation(i) : "";
            float opacity=.31f+.69f*strength;
            if (y<a-font*1.2f || y>b+font*1.2f) continue;
            y-=translation.isEmpty()?0:size*.39f;
            boolean soft=!active && c.isHardwareAccelerated();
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
                text(out,w,title,base,size,opacity,true,active?sung:-1);
                if (!translation.isEmpty()) text(out,w,translation,base+size*.95f,size*.56f,opacity*.77f,false,-1);
            } finally {
                if (soft) rows.endRecording();
            }
            if (soft) {
                c.save(); c.translate(0,y-font); c.drawRenderNode(rows); c.restore();
            }
        }
        fade.setShader(new LinearGradient(0,a,0,b,new int[]{0,0x22ffffff,Color.BLACK,Color.BLACK,0x22ffffff,0},
            new float[]{0,.083f,.215f,.785f,.917f,1},Shader.TileMode.CLAMP));
        c.drawRect(0,a,w,b,fade);
        c.restoreToCount(save);
        if (progress<1) postInvalidateOnAnimation();
        else if (playing) {
            if (index>=0 && sung<host.resolver.text(index).length())
                postInvalidateDelayed(16);
            else if (!live) postInvalidateDelayed(40);
        }
    }

    private void text(Canvas c,float w,String label,float cy,float size,float alpha,boolean bold,float fill) {
        ink.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        ink.setTextSize(size);ink.setColor(Color.WHITE);
        float max=w-52*dp;
        boolean active=fill>=0;
        String value=active ? label : TextUtils.ellipsize(label,ink,max,TextUtils.TruncateAt.END).toString();
        float width=ink.measureText(value);
        float x=host.align==0 ? 26*dp : host.align==2 ? w-26*dp-width : (w-width)*.5f;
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
