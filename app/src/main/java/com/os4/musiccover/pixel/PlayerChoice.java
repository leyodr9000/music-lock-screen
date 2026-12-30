package com.os4.musiccover.pixel;

import java.util.Set;

/** Rank the displayed session before applying exclusions. Simply filtering the
 * session list would let a paused music app take over an excluded video card. */
final class PlayerChoice {
    private final Set<String> excluded;
    private final String owner;
    private final boolean view;
    private boolean nativeCard, nativeSession;
    int score;

    PlayerChoice(Set<String> excluded,String owner,boolean view) {
        this.excluded=excluded;
        this.owner=owner;
        this.view=view;
        nativeCard=excluded.contains(owner);
    }

    boolean accepts(String pkg) {
        // Scene already resolved its token (possibly from a delegated player).
        return !nativeCard && (!view || excluded.isEmpty() || owner.isEmpty() || owner.equals(pkg));
    }

    boolean consider(String pkg,int rank,boolean titleMatches) {
        boolean skip=excluded.contains(pkg);
        // Older View builds may expose just a title. If that title is ambiguous
        // and an excluded app matches, let the system display its own card.
        if (view && owner.isEmpty() && titleMatches && skip) nativeCard=true;
        int next=rank+(titleMatches ? 4 : 0);
        if (next<=score) return false;
        score=next;
        nativeSession=skip;
        return true;
    }

    boolean excluded() { return nativeCard || nativeSession; }
}
