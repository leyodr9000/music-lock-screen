package com.os4.musiccover.pixel;

/** Resolve a lockscreen card against one snapshot of the active sessions. */
final class SceneSelection {
    private final Object token;
    private final String pkg, title;
    private int exact=-1, alternative=-1;

    SceneSelection(Object token, String pkg, String title) {
        this.token=token;
        this.pkg=pkg;
        this.title=title;
    }

    void consider(int i,Object candidate,String owner,String song) {
        if (token!=null && token.equals(candidate)) {
            exact=i;
        } else if (!pkg.isEmpty() && pkg.equals(owner) && !title.isBlank() && title.equals(song)) {
            alternative=alternative==-1 ? i : -2;
        }
    }

    int selected() { return exact>=0 ? exact : Math.max(-1,alternative); }
    boolean fallback() { return exact<0 && alternative>=0; }

    // During list replacement Compose can publish an index from the old list.
    static int page(int index,int count,int marked) {
        if (index>=0 && index<count) return index;
        if (count==1) return 0;
        return marked>=0 && marked<count ? marked : -1;
    }
}
