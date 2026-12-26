package org.aokod.legacybridge.protocol.r1_2_1_3tor1_1;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class WatchedBlocks implements BlockWatcher {

    private static final int BLOCKS = 16 * 16 * 16;
    private static final int HEIGHT = 128;

    private static final int IDS = 256;

    private final boolean[] watched = new boolean[IDS];
    private final Map<Long, Map<Integer, Integer>> columns = new HashMap<>();

    public WatchedBlocks(Set<Integer> ids) {
        ids.forEach(id -> watched[id] = true);
    }

    private static long key(int chunkX, int chunkZ) {
        return (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
    }

    @Override
    public void clear() {
        columns.clear();
    }

    @Override
    public void load(int chunkX, int chunkZ) {
        columns.put(key(chunkX, chunkZ), new HashMap<>(0));
    }

    @Override
    public void unload(int chunkX, int chunkZ) {
        columns.remove(key(chunkX, chunkZ));
    }

    @Override
    public void write(int chunkX, int chunkZ, boolean full, int primary, byte[] blocks) {
        final Map<Integer, Integer> column = columns.get(key(chunkX, chunkZ));
        if (column == null) {
            return;
        }
        if (!column.isEmpty()) {
            column.keySet().removeIf(position -> full || (primary & 1 << (position >> 12)) != 0);
        }
        int index = 0;
        for (int section = 0; section < 16; section++) {
            if ((primary & 1 << section) == 0) {
                continue;
            }
            for (int i = 0; i < BLOCKS; i++, index++) {
                final int id = blocks[index] & 0xFF;
                if (watched[id]) {
                    column.put(section << 12 | i, id);
                }
            }
        }
    }

    @Override
    public void set(int x, int y, int z, int id) {
        final Map<Integer, Integer> column = columns.get(key(x >> 4, z >> 4));
        if (column == null) {
            return;
        }
        if (watched[id]) {
            column.put(position(x, y, z), id);
        } else {
            column.remove(position(x, y, z));
        }
    }

    public int at(int x, int y, int z) {
        final Map<Integer, Integer> column = columns.get(key(x >> 4, z >> 4));
        return column == null ? 0 : column.getOrDefault(position(x, y, z), 0);
    }

    public int[] nearest(int id, double x, double y, double z, double reach) {
        int[] nearest = null;
        double least = reach * reach;
        for (int blockX = (int) Math.floor(x - reach); blockX <= x + reach; blockX++) {
            for (int blockZ = (int) Math.floor(z - reach); blockZ <= z + reach; blockZ++) {
                for (int blockY = Math.max(0, (int) Math.floor(y - reach)); blockY <= Math.min(HEIGHT - 1, y + reach); blockY++) {
                    final double dx = blockX + 0.5 - x;
                    final double dy = blockY + 0.5 - y;
                    final double dz = blockZ + 0.5 - z;
                    final double distance = dx * dx + dy * dy + dz * dz;
                    if (distance <= least && at(blockX, blockY, blockZ) == id) {
                        nearest = new int[] {blockX, blockY, blockZ};
                        least = distance;
                    }
                }
            }
        }
        return nearest;
    }

    private static int position(int x, int y, int z) {
        return y << 8 | (z & 0xF) << 4 | x & 0xF;
    }
}
