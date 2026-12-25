package com.os4.musiccover;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.TreeSet;

/** A single string works for both the local and LSPosed preference stores.
 * Package names never contain commas. Match exactly, including the app variant. */
public final class PlayerExclusions {
    public static final String KEY = "excluded_players";

    private PlayerExclusions() {}

    public static Set<String> decode(String value) {
        if (value == null || value.isBlank()) return Collections.emptySet();
        Set<String> packages = new HashSet<>();
        for (String item : value.split(",")) {
            String pkg = item.trim();
            if (!pkg.isEmpty()) packages.add(pkg);
        }
        return Collections.unmodifiableSet(packages);
    }

    public static String encode(Set<String> packages) {
        return String.join(",", new TreeSet<>(packages));
    }
}
