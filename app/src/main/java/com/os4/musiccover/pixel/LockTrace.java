package com.os4.musiccover.pixel;

import java.util.ArrayDeque;

/** Shared across host replacements. Keep representative pages independently of rapid transitions. */
final class LockTrace {
    static final int LIMIT=128;
    private final long epoch;
    private final ArrayDeque<String> recent=new ArrayDeque<>();
    private final String[] pages=new String[4];
    private int dropped;
    private String media="";
    LockTrace(long epoch) { this.epoch=epoch; }

    synchronized void add(long now,String detail,int page) {
        if (recent.size()==LIMIT) { recent.removeLast(); dropped++; }
        String line="+"+(now-epoch)+"ms "+detail;
        recent.addFirst(line);
        if (page>=0 && page<pages.length) pages[page]=line;
    }
    synchronized void media(long now,String detail,boolean change) {
        if (!change && detail.equals(media)) return;
        media=detail;
        add(now,detail,-1);
    }
    synchronized String digest() {
        StringBuilder out=new StringBuilder("lockProbe dropped=").append(dropped);
        if (!media.isEmpty()) out.append("\n").append(media);
        if (!recent.isEmpty()) out.append("\nlatest ").append(recent.getFirst());
        for (String page:pages) if (page!=null) out.append("\nlast ").append(page);
        return out.toString();
    }
    synchronized String history() { return String.join("\n",recent); }

    // Keep each section useful even if a chat client, clipboard or binder limits large reports.
    static String section(String title,String text,int limit,boolean newestLast) {
        if (text.length()<=limit) return "\n"+title+"\n"+text;
        int cut=newestLast ? text.indexOf('\n',text.length()-limit) : text.lastIndexOf('\n',limit);
        if (cut<0) return "\n"+title+"\n[omitted: oversized line]";
        return "\n"+title+"\n"+(newestLast ? "[older entries omitted]"+text.substring(cut)
                : text.substring(0,cut)+"\n[older entries omitted]");
    }
}
