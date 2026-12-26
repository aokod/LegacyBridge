package org.aokod.legacybridge.protocol.r1_2_1_3tor1_1;

public interface BlockWatcher {

    void clear();

    void load(int chunkX, int chunkZ);

    void unload(int chunkX, int chunkZ);

    void write(int chunkX, int chunkZ, boolean full, int primary, byte[] blocks);

    void set(int x, int y, int z, int id);

    static BlockWatcher both(BlockWatcher first, BlockWatcher second) {
        return new BlockWatcher() {
            @Override
            public void clear() {
                first.clear();
                second.clear();
            }

            @Override
            public void load(int chunkX, int chunkZ) {
                first.load(chunkX, chunkZ);
                second.load(chunkX, chunkZ);
            }

            @Override
            public void unload(int chunkX, int chunkZ) {
                first.unload(chunkX, chunkZ);
                second.unload(chunkX, chunkZ);
            }

            @Override
            public void write(int chunkX, int chunkZ, boolean full, int primary, byte[] blocks) {
                first.write(chunkX, chunkZ, full, primary, blocks);
                second.write(chunkX, chunkZ, full, primary, blocks);
            }

            @Override
            public void set(int x, int y, int z, int id) {
                first.set(x, y, z, id);
                second.set(x, y, z, id);
            }
        };
    }
}
