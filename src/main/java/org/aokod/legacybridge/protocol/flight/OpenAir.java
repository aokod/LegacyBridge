package org.aokod.legacybridge.protocol.flight;

import java.util.HashMap;
import java.util.Map;
import org.aokod.legacybridge.protocol.r1_2_1_3tor1_1.BlockWatcher;

public final class OpenAir implements BlockWatcher {

    public static final int HEIGHT = 128;
    private static final int SECTIONS = HEIGHT / 16;
    private static final int BLOCKS = 16 * 16 * 16;

    private final Map<Long, long[][]> columns = new HashMap<>();

    private static long key(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    @Override
    public void clear() {
        columns.clear();
    }

    @Override
    public void load(int chunkX, int chunkZ) {
        columns.put(key(chunkX, chunkZ), new long[SECTIONS][]);
    }

    @Override
    public void unload(int chunkX, int chunkZ) {
        columns.remove(key(chunkX, chunkZ));
    }

    @Override
    public void write(int chunkX, int chunkZ, boolean full, int primary, byte[] blocks) {
        final long[][] column = columns.get(key(chunkX, chunkZ));
        if (column == null) {
            return;
        }
        int index = 0;
        for (int section = 0; section < SECTIONS; section++) {
            if ((primary & 1 << section) == 0) {
                if (full) {
                    column[section] = null;
                }
                continue;
            }
            final long[] solid = new long[BLOCKS / Long.SIZE];
            for (int i = 0; i < BLOCKS; i++, index++) {
                if (blocks[index] != 0) {
                    solid[i >> 6] |= 1L << i;
                }
            }
            column[section] = solid;
        }
    }

    @Override
    public void set(int x, int y, int z, int id) {
        final long[][] column = columns.get(key(x >> 4, z >> 4));
        if (column == null || y >= HEIGHT) {
            return;
        }
        final int section = y >> 4;
        if (column[section] == null) {
            if (id == 0) {
                return;
            }
            column[section] = new long[BLOCKS / Long.SIZE];
        }
        final int i = index(x, y, z);
        if (id == 0) {
            column[section][i >> 6] &= ~(1L << i);
        } else {
            column[section][i >> 6] |= 1L << i;
        }
    }

    public boolean isAir(int x, int y, int z) {
        if (y < 0 || y >= HEIGHT) {
            return false;
        }
        final long[][] column = columns.get(key(x >> 4, z >> 4));
        if (column == null) {
            return false;
        }
        final long[] solid = column[y >> 4];
        final int i = index(x, y, z);
        return solid == null || (solid[i >> 6] & 1L << i) == 0;
    }

    private static int index(int x, int y, int z) {
        return (y & 0xF) << 8 | (z & 0xF) << 4 | x & 0xF;
    }
}
