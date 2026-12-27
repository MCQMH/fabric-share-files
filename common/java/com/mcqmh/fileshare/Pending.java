package com.mcqmh.fileshare;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class Pending {
    public static final class Item {
        public final long id;
        public final String who;
        public final String file;

        public Item(long id, String who, String file) {
            this.id = id;
            this.who = who;
            this.file = file;
        }
    }

    private static final Map<Long, Set<String>> WHO = new ConcurrentHashMap<>();

    private Pending() {
    }

    public static void add(long id, String who) {
        WHO.computeIfAbsent(id, key -> ConcurrentHashMap.newKeySet()).add(who);
    }

    public static List<Item> list() {
        List<Item> out = new ArrayList<>();
        for (Map.Entry<Long, Set<String>> entry : WHO.entrySet()) {
            ShareRegistry.Entry share = ShareRegistry.byId(entry.getKey());
            if (share == null) {
                continue;
            }
            for (String who : entry.getValue()) {
                out.add(new Item(entry.getKey(), who, share.name()));
            }
        }
        return out;
    }

    public static void remove(long id, String who) {
        Set<String> set = WHO.get(id);
        if (set == null) {
            return;
        }
        set.remove(who);
        if (set.isEmpty()) {
            WHO.remove(id);
        }
    }

    public static void clear(long id) {
        WHO.remove(id);
    }
}
