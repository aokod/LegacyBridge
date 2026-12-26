package org.aokod.legacybridge.protocol.r1_7_6_10tor1_6_4;

import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import org.aokod.legacybridge.protocol.LegacyProtocolException;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

final class ChunkRewriter1_6_4 {

    private static final int BLOCKS = 4096;
    private static final int NIBBLES = 2048;
    private static final byte[] NO_SKY_LIGHT = new byte[16 * NIBBLES];

    private final Remapper1_6_4 remap;
    private final UnderwaterPlants plants;
    private final boolean splitBulksWithoutSky;
    private final boolean r1_2_5;
    private final Inflater inflater = new Inflater();
    private final Deflater deflater;
    private byte[] data = new byte[0];
    private byte[] compressed = new byte[0];

    ChunkRewriter1_6_4(Remapper1_6_4 remap, UnderwaterPlants plants, int compressionLevel, boolean splitBulksWithoutSky, boolean r1_2_5) {
        this.remap = remap;
        this.plants = plants;
        this.splitBulksWithoutSky = splitBulksWithoutSky;
        this.r1_2_5 = r1_2_5;
        this.deflater = new Deflater(compressionLevel);
    }

    void release() {
        inflater.end();
        deflater.end();
    }

    /** 1.7.2 Chunk Data (0x21) -> 1.6.4 Map Chunk (0x33). */
    void chunkData(ByteBuf in, LegacyPacketBuffer packets) {
        final int x = in.readInt();
        final int z = in.readInt();
        final boolean full = in.readBoolean();
        final int primary = in.readUnsignedShort();
        final int add = in.readUnsignedShort();
        final int compressedSize = in.readInt();
        if (compressedSize < 0 || compressedSize > in.readableBytes()) {
            throw new LegacyProtocolException("Bad chunk data size " + compressedSize);
        }
        final int dataIndex = in.readerIndex();
        in.skipBytes(compressedSize);

        final ByteBuf out = packets.begin(0x33);
        out.writeInt(x);
        out.writeInt(z);
        out.writeBoolean(full);
        out.writeShort(primary);
        out.writeShort(add);

        final int sections = Integer.bitCount(primary);
        final int fixed = Integer.bitCount(add) * NIBBLES + (full ? 256 : 0);
        final int withSky = sections * (BLOCKS + 3 * NIBBLES) + fixed;
        final int withoutSky = sections * (BLOCKS + 2 * NIBBLES) + fixed;

        final int length = inflate(in, dataIndex, compressedSize, withSky);
        final boolean sky;
        if (length == withSky) {
            sky = true;
        } else if (length == withoutSky) {
            sky = false;
        } else if (r1_2_5) {
            throw new LegacyProtocolException("Chunk of " + length + " bytes, expected " + withSky + " or " + withoutSky);
        } else {
            // Not a layout we understand: pass it through untouched rather than corrupt it.
            if (full) {
                plants.unload(x, z);
            }
            out.writeInt(compressedSize);
            out.writeBytes(in, dataIndex, compressedSize);
            return;
        }

        final boolean addSky = r1_2_5 && !sky && sections > 0;
        if (rewriteColumn(x, z, 0, primary, add, sky, full) || addSky) {
            final int newSize = addSky ? deflateWithSky(0, length, sections) : deflate(length);
            out.writeInt(newSize);
            out.writeBytes(compressed, 0, newSize);
        } else {
            out.writeInt(compressedSize);
            out.writeBytes(in, dataIndex, compressedSize);
        }
    }

    /** 1.7.2 Map Chunk Bulk (0x26) -> 1.6.4 Map Chunk Bulk (0x38). */
    void mapChunkBulk(ByteBuf in, LegacyPacketBuffer packets) {
        final int count = in.readShort();
        final int dataLength = in.readInt();
        final boolean sky = in.readBoolean();
        if (count < 0 || dataLength < 0 || dataLength > in.readableBytes()) {
            throw new LegacyProtocolException("Bad chunk bulk header " + count + "/" + dataLength);
        }
        final int dataIndex = in.readerIndex();
        in.skipBytes(dataLength);
        if (in.readableBytes() < count * 12) {
            throw new LegacyProtocolException("Chunk bulk metadata truncated");
        }
        final int metaIndex = in.readerIndex();
        final int[] x = new int[count];
        final int[] z = new int[count];
        final int[] primary = new int[count];
        final int[] add = new int[count];
        int total = 0;
        for (int i = 0; i < count; i++) {
            x[i] = in.readInt();
            z[i] = in.readInt();
            primary[i] = in.readUnsignedShort();
            add[i] = in.readUnsignedShort();
            total += Integer.bitCount(primary[i]) * (BLOCKS + (sky ? 3 : 2) * NIBBLES)
                + Integer.bitCount(add[i]) * NIBBLES + 256;
        }

        final int length = inflate(in, dataIndex, dataLength, total);
        if ((r1_2_5 || !sky && splitBulksWithoutSky) && length == total) {
            splitBulk(count, x, z, primary, add, sky, packets);
            return;
        }
        if (r1_2_5) {
            throw new LegacyProtocolException("Chunk bulk of " + length + " bytes, expected " + total);
        }
        final ByteBuf out = packets.begin(0x38);
        out.writeShort(count);
        boolean changed = false;
        if (length == total) {
            int offset = 0;
            for (int i = 0; i < count; i++) {
                changed |= rewriteColumn(x[i], z[i], offset, primary[i], add[i], sky, true);
                offset += Integer.bitCount(primary[i]) * (BLOCKS + (sky ? 3 : 2) * NIBBLES)
                    + Integer.bitCount(add[i]) * NIBBLES + 256;
            }
        }
        if (changed) {
            final int newSize = deflate(length);
            out.writeInt(newSize);
            out.writeBoolean(sky);
            out.writeBytes(compressed, 0, newSize);
        } else {
            out.writeInt(dataLength);
            out.writeBoolean(sky);
            out.writeBytes(in, dataIndex, dataLength);
        }
        out.writeBytes(in, metaIndex, count * 12);
    }

    private void splitBulk(int count, int[] x, int[] z, int[] primary, int[] add, boolean sky,
                           LegacyPacketBuffer packets) {
        int offset = 0;
        for (int i = 0; i < count; i++) {
            final int sections = Integer.bitCount(primary[i]);
            final int length = sections * (BLOCKS + (sky ? 3 : 2) * NIBBLES) + Integer.bitCount(add[i]) * NIBBLES + 256;
            rewriteColumn(x[i], z[i], offset, primary[i], add[i], sky, true);
            final ByteBuf out = packets.begin(0x33);
            out.writeInt(x[i]);
            out.writeInt(z[i]);
            out.writeBoolean(true);
            out.writeShort(primary[i]);
            out.writeShort(add[i]);
            final int size = r1_2_5 && !sky ? deflateWithSky(offset, length, sections) : deflate(offset, length);
            out.writeInt(size);
            out.writeBytes(compressed, 0, size);
            offset += length;
        }
    }

    private boolean rewriteColumn(int x, int z, int base, int primary, int add, boolean sky, boolean full) {
        final int sections = Integer.bitCount(primary);
        final int metaBase = base + sections * BLOCKS;
        final int addBase = base + sections * (BLOCKS + (sky ? 3 : 2) * NIBBLES);
        final int biomeBase = addBase + Integer.bitCount(add) * NIBBLES;
        boolean changed = plants.column(x, z, full, primary, data, base, metaBase);
        int section = 0;
        int addSection = 0;
        for (int y = 0; y < 16; y++) {
            final int addOffset = (add & 1 << y) != 0 ? addBase + addSection++ * NIBBLES : -1;
            if ((primary & 1 << y) == 0) {
                continue;
            }
            changed |= rewriteSection(data, base + section * BLOCKS, metaBase + section * NIBBLES, addOffset);
            section++;
        }
        if (full) {
            for (int i = biomeBase; i < biomeBase + 256; i++) {
                final int biome = data[i] & 0xFF;
                if (Remapper1_6_4.biomeNeedsRemap(biome)) {
                    data[i] = (byte) Remapper1_6_4.biome(biome);
                    changed = true;
                }
            }
        }
        return changed;
    }

    private boolean rewriteSection(byte[] data, int idOffset, int metaOffset, int addOffset) {
        boolean changed = false;
        for (int i = 0; i < BLOCKS; i++) {
            final int id = data[idOffset + i] & 0xFF;
            final int metaIndex = metaOffset + (i >> 1);
            final int shift = (i & 1) << 2;
            if (addOffset >= 0) {
                final int addIndex = addOffset + (i >> 1);
                if ((data[addIndex] >> shift & 0xF) != 0) {
                    // Block id above 255: no vanilla 1.7.2 block, nothing the 1.6.4 client knows.
                    data[addIndex] &= (byte) ~(0xF << shift);
                    data[idOffset + i] = 1;
                    data[metaIndex] &= (byte) ~(0xF << shift);
                    changed = true;
                    continue;
                }
            }
            if (!remap.blockNeedsRemap(id)) {
                continue;
            }
            final int meta = data[metaIndex] >> shift & 0xF;
            final int state = id << 4 | meta;
            final int mapped = remap.block(state);
            if (mapped == state) {
                continue;
            }
            data[idOffset + i] = (byte) (mapped >>> 4);
            data[metaIndex] = (byte) (data[metaIndex] & ~(0xF << shift) | (mapped & 0xF) << shift);
            changed = true;
        }
        return changed;
    }

    private int inflate(ByteBuf in, int index, int length, int expected) {
        if (data.length < expected + 1) {
            data = new byte[expected + 1];
        }
        inflater.reset();
        inflater.setInput(in.nioBuffer(index, length));
        int total = 0;
        try {
            while (total < expected + 1 && !inflater.finished()) {
                final int n = inflater.inflate(data, total, expected + 1 - total);
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    break;
                }
                total += n;
            }
        } catch (DataFormatException e) {
            throw new LegacyProtocolException("Bad compressed chunk data", e);
        }
        return total;
    }

    private int deflate(int length) {
        return deflate(0, length);
    }

    private int deflate(int offset, int length) {
        deflater.reset();
        return deflate(data, offset, length, true, 0);
    }

    private int deflateWithSky(int offset, int length, int sections) {
        final int skyAt = sections * (BLOCKS + 2 * NIBBLES);
        deflater.reset();
        int total = deflate(data, offset, skyAt, false, 0);
        total = deflate(NO_SKY_LIGHT, 0, sections * NIBBLES, false, total);
        return deflate(data, offset + skyAt, length - skyAt, true, total);
    }

    private int deflate(byte[] from, int offset, int length, boolean last, int total) {
        deflater.setInput(from, offset, length);
        if (last) {
            deflater.finish();
        }
        while (last ? !deflater.finished() : !deflater.needsInput()) {
            if (compressed.length - total < 64) {
                compressed = Arrays.copyOf(compressed, Math.max(total * 2, length + (length >> 8) + 128));
            }
            total += deflater.deflate(compressed, total, compressed.length - total);
        }
        return total;
    }
}
