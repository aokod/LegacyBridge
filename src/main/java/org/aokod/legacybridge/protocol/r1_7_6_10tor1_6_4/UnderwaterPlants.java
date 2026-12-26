package org.aokod.legacybridge.protocol.r1_7_6_10tor1_6_4;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

final class UnderwaterPlants {

    private static final int SECTIONS = 16;
    private static final int BLOCKS = 16 * 16 * 16;
    private static final int HEIGHT = 16 * SECTIONS;

    private static final int FLOWING_WATER = 8;
    private static final int WATER = 9;
    private static final int BUBBLES = 15;
    private static final int WATER_SOURCE = WATER << 4;

    private static final int DOUBLE_PLANT = 175;
    private static final boolean[] PLANTS = new boolean[256];

    static {
        for (int id : new int[] {31, 32, 127, DOUBLE_PLANT}) {
            PLANTS[id] = true;
        }
    }

    private final Map<Long, long[][]> columns = new HashMap<>();

    private byte[] data;
    private final int[] ids = new int[SECTIONS];
    private final int[] metadata = new int[SECTIONS];
    private long[][] sources;
    private int[] plants = new int[64];
    private int[] turned = new int[64];
    private int turnedCount;

    private static long key(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    void clear() {
        columns.clear();
    }

    void unload(int chunkX, int chunkZ) {
        columns.remove(key(chunkX, chunkZ));
    }

    boolean column(int chunkX, int chunkZ, boolean full, int primary, byte[] data, int idsAt, int metadataAt) {
        final long key = key(chunkX, chunkZ);
        final long[][] before = full ? null : columns.get(key);
        this.data = data;
        sources = before == null ? new long[SECTIONS][] : before;
        int plantCount = 0;
        int index = 0;
        for (int section = 0; section < SECTIONS; section++) {
            if ((primary & 1 << section) == 0) {
                ids[section] = -1;
                continue;
            }
            ids[section] = idsAt + index * BLOCKS;
            metadata[section] = metadataAt + index * (BLOCKS / 2);
            index++;
            long[] found = null;
            for (int i = 0; i < BLOCKS; i++) {
                final int id = data[ids[section] + i] & 0xFF;
                if (PLANTS[id]) {
                    if (plantCount == plants.length) {
                        plants = Arrays.copyOf(plants, plantCount * 2);
                    }
                    plants[plantCount++] = section << 12 | i;
                } else if ((id == WATER || id == FLOWING_WATER)
                        && isSource(id << 4 | data[metadata[section] + (i >> 1)] >> ((i & 1) << 2) & 0xF)) {
                    if (found == null) {
                        found = new long[BLOCKS / Long.SIZE];
                    }
                    found[i >> 6] |= 1L << i;
                }
            }
            sources[section] = found;
        }
        columns.put(key, sources);

        boolean changed = false;
        for (int i = 0; i < plantCount; i++) {
            final int plant = plants[i];
            if (isPlant(plant) && touchesSource(chunkX << 4 | plant & 0xF, plant >> 8, chunkZ << 4 | plant >> 4 & 0xF)) {
                flood(plant);
                changed = true;
            }
        }

        boolean any = false;
        for (long[] section : sources) {
            any |= section != null;
        }
        if (!any) {
            columns.remove(key);
        }
        this.data = null;
        sources = null;
        return changed;
    }

    private void flood(int first) {
        turnedCount = 0;
        turn(first);
        while (turnedCount > 0) {
            final int block = turned[--turnedCount];
            final int x = block & 0xF;
            final int z = block >> 4 & 0xF;
            if (x > 0) {
                turn(block - 1);
            }
            if (x < 15) {
                turn(block + 1);
            }
            if (z > 0) {
                turn(block - 16);
            }
            if (z < 15) {
                turn(block + 16);
            }
            turn(block - 256);
        }
    }

    private void turn(int block) {
        for (boolean isTall = true; isTall && isPlant(block); block += 256) {
            isTall = id(block) == DOUBLE_PLANT && block + 256 < HEIGHT << 8 && id(block + 256) == DOUBLE_PLANT;
            final int section = block >> 12;
            final int i = block & BLOCKS - 1;
            data[ids[section] + i] = WATER;
            data[metadata[section] + (i >> 1)] &= (byte) ~(0xF << ((i & 1) << 2));
            if (sources[section] == null) {
                sources[section] = new long[BLOCKS / Long.SIZE];
            }
            sources[section][i >> 6] |= 1L << i;
            if (turnedCount == turned.length) {
                turned = Arrays.copyOf(turned, turnedCount * 2);
            }
            turned[turnedCount++] = block;
        }
    }

    private boolean isPlant(int block) {
        return block >= 0 && PLANTS[id(block)];
    }

    private int id(int block) {
        final int start = ids[block >> 12];
        return start < 0 ? 0 : data[start + (block & BLOCKS - 1)] & 0xFF;
    }

    int block(int x, int y, int z, int state) {
        final int id = state >> 4;
        final boolean isPlant = id < PLANTS.length && PLANTS[id];
        final int shown = isPlant && (isSource(x, y, z) || touchesSource(x, y, z)) ? WATER_SOURCE : state;
        remember(x, y, z, isSource(shown));
        return shown;
    }

    private void remember(int x, int y, int z, boolean isSource) {
        if (y >= HEIGHT || isSource == isSource(x, y, z)) {
            return;
        }
        final long[][] column = columns.computeIfAbsent(key(x >> 4, z >> 4), key -> new long[SECTIONS][]);
        if (column[y >> 4] == null) {
            column[y >> 4] = new long[BLOCKS / Long.SIZE];
        }
        final int i = index(x, y, z);
        column[y >> 4][i >> 6] ^= 1L << i;
    }

    private static boolean isSource(int state) {
        return state == WATER_SOURCE || state == FLOWING_WATER << 4 || state == (WATER_SOURCE | BUBBLES);
    }

    private boolean isSource(int x, int y, int z) {
        final long[][] column = columns.get(key(x >> 4, z >> 4));
        if (column == null || y >= HEIGHT || column[y >> 4] == null) {
            return false;
        }
        final int i = index(x, y, z);
        return (column[y >> 4][i >> 6] & 1L << i) != 0;
    }

    private boolean touchesSource(int x, int y, int z) {
        return isSource(x, y + 1, z) || isSource(x - 1, y, z) || isSource(x + 1, y, z)
                || isSource(x, y, z - 1) || isSource(x, y, z + 1);
    }

    private static int index(int x, int y, int z) {
        return (y & 0xF) << 8 | (z & 0xF) << 4 | x & 0xF;
    }
}
