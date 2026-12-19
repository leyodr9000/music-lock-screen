package com.os4.musiccover.pixel;

import com.os4.musiccover.Gen;
import android.app.Notification;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.media.session.MediaSession;
import android.os.Handler;
import java.util.LinkedHashMap;

/** Only the native media pipeline's in-memory thumbnails, keyed by session. */
final class CardArtwork {
    private final LinkedHashMap<MediaSession.Token,Art> items=new LinkedHashMap<>();
    private static final class Art {
        final String title,artist;
        final Icon icon;
        Bitmap bitmap;
        Art(String title,String artist,Icon icon) {
            this.title=title; this.artist=artist; this.icon=icon;
        }
    }

    private final Handler main=Gen.handler();

    void accept(Notification note,Runnable refresh) {
        if (note==null || note.extras==null) return;
        MediaSession.Token key=note.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION,MediaSession.Token.class);
        if (key==null) return;
        Icon icon=note.getLargeIcon();
        if (icon==null || icon.getType()!=Icon.TYPE_BITMAP) return;
        String song=note.extras.getCharSequence(Notification.EXTRA_TITLE,"").toString();
        String by=note.extras.getCharSequence(Notification.EXTRA_TEXT,"").toString();
        if (song.isBlank() || by.isBlank()) return;
        main.post(() -> {
            Art old=items.get(key);
            if (old!=null && song.equals(old.title) && by.equals(old.artist)
                    && icon==old.icon) return;
            items.remove(key);
            if (old==null) android.util.Log.i(PixelEntry.TAG,"media notification thumbnail available");
            if (items.size()>=4) items.remove(items.keySet().iterator().next());
            items.put(key,new Art(song,by,icon));
            refresh.run();
        });
    }

    Bitmap find(Context ctx,MediaSession.Token token,TrackLabels labels) {
        Art a=items.get(token);
        if (a==null || !labels.matchesCard(a.title,a.artist)) return null;
        try {
            if (a.bitmap==null) {
                Drawable d=a.icon.loadDrawable(ctx);
                if (d instanceof BitmapDrawable b) a.bitmap=b.getBitmap();
            }
            Bitmap b=a.bitmap;
            return b!=null && !b.isRecycled() && b.getWidth()<=4096 && b.getHeight()<=4096 ? b : null;
        } catch (RuntimeException unavailable) { return null; }
    }
}
