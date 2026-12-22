package org.aokod.legacybridge.protocol.r1_2_1_3tor1_1;

import java.util.HashMap;
import java.util.Map;

final class OldDoors {

    private static final int WOODEN_DOOR = 64;
    private static final int IRON_DOOR = 71;
    private static final int UPPER = 8;
    private static final int OPEN = 4;
    private static final int LAYER = 256;

    private final Map<Long, Map<Integer, Integer>> columns = new HashMap<>();

    static boolean isDoor(int id) {
        return id == WOODEN_DOOR || id == IRON_DOOR;
    }

    static int position(int x, int y, int z) {
        return y << 8 | (z & 0xF) << 4 | x & 0xF;
    }

    private static long key(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    void clear() {
        columns.clear();
    }

    void load(int chunkX, int chunkZ) {
        columns.put(key(chunkX, chunkZ), new HashMap<>(0));
    }

    void unload(int chunkX, int chunkZ) {
        columns.remove(key(chunkX, chunkZ));
    }

    Map<Integer, Integer> column(int chunkX, int chunkZ) {
        final Map<Integer, Integer> column = columns.get(key(chunkX, chunkZ));
        return column != null ? column : new HashMap<>(0);
    }

    static void set(Map<Integer, Integer> column, int position, int id, int meta) {
        if (isDoor(id)) {
            column.put(position, id << 4 | meta);
        } else {
            column.remove(position);
        }
    }

    static int otherHalf(Map<Integer, Integer> column, int position) {
        final int door = column.get(position);
        final int other = position + ((door & UPPER) != 0 ? -LAYER : LAYER);
        final Integer found = column.get(other);
        return found != null && ((found ^ door) & ~7) == UPPER ? other : -1;
    }

    static int metadata(Map<Integer, Integer> column, int position) {
        final int door = column.get(position);
        final int otherAt = otherHalf(column, position);
        final int other = otherAt < 0 ? 0 : column.get(otherAt);
        final boolean upper = (door & UPPER) != 0;
        final int lower = upper ? other : door;
        final boolean otherHinge = ((upper ? door : other) & 1) != 0;
        final int state = otherHinge ? (lower - 1 & 3) | ~lower & OPEN : lower & 7;
        return upper ? UPPER | state : state;
    }
}
