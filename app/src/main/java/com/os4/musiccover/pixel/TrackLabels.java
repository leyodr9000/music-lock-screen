package com.os4.musiccover.pixel;

/** The native NetEase card follows DISPLAY_TITLE even when Bluetooth sends lyrics in TITLE. */
final class TrackLabels {
    static final TrackLabels EMPTY=new TrackLabels("","",null);
    final String title,artist,combined;
    final String card;
    private final String externalLine;
    final String liveTranslation;

    private TrackLabels(String title,String artist,String combined) {
        this.title=title;
        this.artist=artist;
        this.combined=combined;
        card=title;
        externalLine=null;
        liveTranslation="";
    }

    TrackLabels(com.os4.musiccover.lyrics.NeriMetadata neri) {
        title=neri.song;
        artist=neri.artist;
        card=neri.card;
        externalLine=neri.line;
        liveTranslation=neri.translation;
        combined=null;
    }

    boolean matchesTitle(String label) { return title.equals(label) || card.equals(label); }

    // Only the combined artist form identifies NetEase's Bluetooth lyric channel.
    // The same display name on a normal card is never a lyric.
    String liveLine(String rawTitle,String rawArtist) {
        if (externalLine!=null) return card.equals(rawTitle) ? externalLine : null;
        if (combined==null || !combined.equals(rawArtist) || rawTitle==null) return null;
        String line=rawTitle.strip();
        if (line.isEmpty() || line.length()>512 || line.equals(title.strip()) || line.equals(combined)
                || line.equals(artist) || line.equals("纯音乐，请欣赏")) return null;
        return line;
    }

    boolean matchesCard(String song,String by) {
        return !title.isBlank() && title.equals(song) && !artist.isBlank()
                && (artist.equals(by) || combined!=null && combined.equals(by));
    }

    static TrackLabels read(String pkg,String title,String artist,String display,String subtitle) {
        return read(pkg,title,artist,display,subtitle,null);
    }

    static TrackLabels read(String pkg,String title,String artist,String display,String subtitle,String carTitle) {
        // On reconnect both title fields can become different lyric lines.
        // Only trust UCAR when the combined label independently confirms it.
        if ("com.netease.cloudmusic".equals(pkg) && carTitle!=null && !carTitle.isBlank()
                && artist!=null && artist.equals(subtitle) && artist.startsWith(carTitle+" - "))
            display=carTitle;
        String name=title==null ? "" : title;
        String by=artist==null ? "" : artist;
        if ("com.netease.cloudmusic".equals(pkg) && display!=null && !display.isBlank()) {
            name=display;
            String prefix=display+" - ";
            if (by.startsWith(prefix) && by.length()>prefix.length())
                return new TrackLabels(name,by.substring(prefix.length()),by);
            if (by.isEmpty() && subtitle!=null) by=subtitle;
            // SystemUI may keep the previous Bluetooth label after the
            // session has already gone back to publishing the artist alone.
            if (!by.isEmpty() && by.equals(subtitle))
                return new TrackLabels(name,by,prefix+by);
        }
        return new TrackLabels(name,by,null);
    }
}
