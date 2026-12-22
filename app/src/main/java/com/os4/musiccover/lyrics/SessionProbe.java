package com.os4.musiccover.lyrics;

import android.media.MediaMetadata;
import static android.media.MediaMetadata.*;

/** Summarize only known fields. Never copy metadata, arbitrary key names or IDs into a report. */
final class SessionProbe {
    static boolean lyricKey(String name) {
        if (name==null || name.length()>256) return false;
        String lower=name.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("lyric") || lower.contains("lrc") || lower.contains("ttml");
    }

    static String idShape(String id) {
        if (id!=null && id.matches("(?i)BV[a-z0-9]{10}")) return "BV-like";
        if (id!=null && id.matches("(?i)av[0-9]+")) return "av-like";
        return LyricTrace.idKind(id);
    }

    static String shape(String title,String artist,String display,String subtitle,String description,
                        String album,boolean neri) {
        StringBuilder out=new StringBuilder("title/artist/display/sub/desc/album=");
        for (String value:new String[]{title,artist,display,subtitle,description,album})
            out.append(value==null?'-':value.isBlank()?'0':'1');
        if (neri) {
            out.append(" mirror=");
            NeriMetadata parsed=NeriMetadata.parse(title,artist,display,subtitle,description,album,out);
            if (parsed!=null) out.append(" translated=").append(!parsed.translation.isBlank());
        }
        return out.toString();
    }

    static String describe(MediaMetadata m,String player,String id,boolean live) {
        StringBuilder keys=new StringBuilder();
        for (String key:LyricSource.METADATA_LYRIC_KEYS)
            if (m.containsKey(key)) keys.append(key).append(',');
        int unknown=0;
        for (String key:m.keySet()) {
            if (key==null || key.equals("lyricInfo") || key.equals(LyricSource.KEY_LYRIC_REF)) continue;
            if (lyricKey(key)
                    && !java.util.Arrays.asList(LyricSource.METADATA_LYRIC_KEYS).contains(key)) unknown++;
        }
        return "player="+player+" idShape="+idShape(id)+" "+
                shape(m.getString(METADATA_KEY_TITLE),m.getString(METADATA_KEY_ARTIST),
                        m.getString(METADATA_KEY_DISPLAY_TITLE),m.getString(METADATA_KEY_DISPLAY_SUBTITLE),
                        m.getString(METADATA_KEY_DISPLAY_DESCRIPTION),m.getString(METADATA_KEY_ALBUM),
                        player.startsWith("Neri"))+" liveAccepted="+live+
                " lyricInfo="+m.containsKey("lyricInfo")+" ref="+m.containsKey(LyricSource.KEY_LYRIC_REF)
                +" direct="+(keys.length()==0?"none":keys)+" unknownLyricKeys="+unknown;
    }
}
