package com.os4.musiccover.lyrics;

import android.media.MediaMetadata;

/** Neri can mirror a timed line into the AVRCP title instead of the song name. */
public final class NeriMetadata {
    static final String PACKAGE="moe.ouom.neriplayer";
    public final String song,artist,line,card,translation;

    private NeriMetadata(String song,String artist,String line,String card,String translation) {
        this.song=song;
        this.artist=artist;
        this.line=line;
        this.card=card;
        this.translation=translation;
    }

    public static NeriMetadata from(String pkg,MediaMetadata m) {
        if (!PACKAGE.equals(pkg) || m==null) return null;
        return parse(m.getString(MediaMetadata.METADATA_KEY_TITLE),
                m.getString(MediaMetadata.METADATA_KEY_ARTIST),
                m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE),
                m.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE),
                m.getString(MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION),
                m.getString(MediaMetadata.METADATA_KEY_ALBUM));
    }

    static NeriMetadata parse(String title,String artist,String display,String subtitle,
                              String description,String album) {
        return parse(title,artist,display,subtitle,description,album,null);
    }

    private static NeriMetadata rejected(StringBuilder out,String why) {
        if (out!=null) out.append(why);
        return null;
    }

    static NeriMetadata parse(String title,String artist,String display,String subtitle,
                              String description,String album,StringBuilder out) {
        if (title==null || title.isBlank()) return rejected(out,"no-title");
        if (!title.equals(display)) return rejected(out,"display-mismatch");
        if (artist==null || artist.isBlank()) return rejected(out,"no-artist");
        if (!artist.equals(subtitle)) return rejected(out,"subtitle-mismatch");
        // Song + lyrics mode repeats the lyric suffix in DISPLAY_DESCRIPTION.
        boolean described=description!=null && !description.isBlank();
        if (described && title.endsWith(" | "+description)) {
            String song=title.substring(0,title.length()-description.length()-3).strip();
            int split=description.indexOf(" | ");
            String line=(split<0 ? description : description.substring(0,split)).strip();
            if (song.isEmpty() || line.isEmpty() || line.equals(song)) return rejected(out,"invalid-suffix");
            if (out!=null) out.append(split<0 ? "suffix" : "translated-suffix");
            return new NeriMetadata(song,artist,line,title,split<0 ? "" : description.substring(split+3).strip());
        }
        // Lyrics-only mode: the artist field carries the song identity unless
        // it carries the translation, in which case album and description agree.
        if (described ? !description.equals(album) : album!=null && !album.isBlank()) return rejected(out,"album-mismatch");
        String identity=described ? description : artist;
        int split=identity.lastIndexOf(" - ");
        if (split<=0) return rejected(out,"no-identity");
        String song=identity.substring(0,split).strip();
        String by=identity.substring(split+3).strip();
        if (song.isEmpty() || by.isEmpty() || title.equals(song) || title.equals(identity)
                || title.equals(by) || title.length()>512) return rejected(out,"invalid-identity");
        if (out!=null) out.append(described ? "album-identity" : "artist-identity");
        return new NeriMetadata(song,by,title,title,artist.equals(identity) || artist.equals(by) ? "" : artist);
    }
}
