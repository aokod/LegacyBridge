package org.aokod.legacybridge.protocol.r1_2_1_3tor1_1;

import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import java.util.Map;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import org.aokod.legacybridge.protocol.LegacyProtocolException;
import org.aokod.legacybridge.protocol.flight.OpenAir;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

final class OldChunkWriter {

    /** The sections of 1.1's 128 blocks. */
    private static final int SECTIONS = 8;
    private static final int AREA = 16 * 16;
    private static final int BLOCKS = 16 * AREA;
    private static final int NIBBLES = BLOCKS / 2;
    /** Block id, and 4 bits each of metadata, block light and sky light; halved, times 5. */
    private static final int FULL_COLUMN = SECTIONS * BLOCKS * 5 / 2;
    private static final int FULL_LIGHT = 15;

    private final Inflater inflater = new Inflater();
    private final Deflater deflater;
    private byte[] in = new byte[0];
    private final byte[] out = new byte[FULL_COLUMN];
    private byte[] compressed = new byte[8192];

    OldChunkWriter(int compressionLevel) {
        deflater = new Deflater(compressionLevel);
    }

    void release() {
        inflater.end();
        deflater.end();
    }

    void write(ByteBuf packet, boolean sky, boolean bright, OldDoors doors, OpenAir air, LegacyPacketBuffer packets) {
        packet.skipBytes(1);
        final int chunkX = packet.readInt();
        final int chunkZ = packet.readInt();
        final boolean full = packet.readBoolean();
        final int primary = packet.readUnsignedShort();
        final int add = packet.readUnsignedShort();
        final int size = packet.readInt();
        packet.skipBytes(4);
        final int sections = Integer.bitCount(primary);
        inflate(packet, size, sections * (BLOCKS + 3 * NIBBLES) + Integer.bitCount(add) * NIBBLES + (full ? AREA : 0));

        final Map<Integer, Integer> column = doors.column(chunkX, chunkZ);
        findDoors(primary, full, column);
        if (air != null) {
            air.write(chunkX, chunkZ, full, primary, in);
        }
        if (full) {
            writeBox(chunkX, chunkZ, 0, SECTIONS, primary, sky, bright, column, packets);
            return;
        }
        for (int first = 0; first < SECTIONS; first++) {
            int count = 0;
            while (first + count < SECTIONS && (primary & 1 << first + count) != 0) {
                count++;
            }
            if (count > 0) {
                writeBox(chunkX, chunkZ, first, count, primary, sky, bright, column, packets);
                first += count;
            }
        }
    }

    private void findDoors(int primary, boolean full, Map<Integer, Integer> column) {
        if (!column.isEmpty()) {
            column.keySet().removeIf(position -> full || (primary & 1 << (position >> 12)) != 0);
        }
        final int metadata = Integer.bitCount(primary) * BLOCKS;
        int index = 0;
        for (int section = 0; section < 16; section++) {
            if ((primary & 1 << section) == 0) {
                continue;
            }
            for (int i = 0; i < BLOCKS; i++, index++) {
                if (OldDoors.isDoor(in[index] & 0xFF)) {
                    OldDoors.set(column, section << 12 | i, in[index] & 0xFF, nibble(metadata, index));
                }
            }
        }
    }

    private void writeBox(int chunkX, int chunkZ, int first, int count, int primary, boolean sky, boolean bright,
                          Map<Integer, Integer> column, LegacyPacketBuffer packets) {
        final int height = count * 16;
        final int volume = height * AREA;
        final int length = volume * 5 / 2;
        Arrays.fill(out, 0, length, (byte) 0);

        final int metadataIn = Integer.bitCount(primary) * BLOCKS;
        final int blockLightIn = metadataIn + metadataIn / 2;
        final int skyLightIn = blockLightIn + metadataIn / 2;
        final int metadataOut = volume;
        final int blockLightOut = metadataOut + volume / 2;
        final int skyLightOut = blockLightOut + volume / 2;
        if (bright) {
            Arrays.fill(out, skyLightOut, length, (byte) 0xFF);
        }

        for (int section = first; section < first + count; section++) {
            final boolean present = (primary & 1 << section) != 0;
            final int sectionIn = Integer.bitCount(primary & (1 << section) - 1) * BLOCKS;
            final int above = primary >>> section;
            final int nextIn = above == 0 ? -1 : sectionIn;
            for (int zx = 0; zx < AREA; zx++) {
                int to = ((zx & 0xF) << 4 | zx >> 4) * height + (section - first) * 16;
                if (!present) {
                    if (sky && (nextIn < 0 || nibble(skyLightIn, nextIn + zx) == FULL_LIGHT)) {
                        Arrays.fill(out, skyLightOut + (to >> 1), skyLightOut + (to >> 1) + 8, (byte) 0xFF);
                    }
                    continue;
                }
                for (int from = sectionIn + zx; from < sectionIn + BLOCKS; from += AREA, to++) {
                    final int id = in[from] & 0xFF;
                    final int metadata = OldDoors.isDoor(id)
                        ? OldDoors.metadata(column, section << 12 | from - sectionIn)
                        : nibble(metadataIn, from);
                    final int shift = (to & 1) << 2;
                    out[to] = (byte) id;
                    out[metadataOut + (to >> 1)] |= (byte) (metadata << shift);
                    out[blockLightOut + (to >> 1)] |= (byte) (nibble(blockLightIn, from) << shift);
                    out[skyLightOut + (to >> 1)] |= (byte) (nibble(skyLightIn, from) << shift);
                }
            }
        }

        final int size = deflate(length);
        final ByteBuf o = packets.begin(0x33);
        o.writeInt(chunkX << 4);
        o.writeShort(first * 16);
        o.writeInt(chunkZ << 4);
        o.writeByte(16 - 1);
        o.writeByte(height - 1);
        o.writeByte(16 - 1);
        o.writeInt(size);
        o.writeBytes(compressed, 0, size);
    }

    private int nibble(int start, int index) {
        return in[start + (index >> 1)] >> ((index & 1) << 2) & 0xF;
    }

    private void inflate(ByteBuf packet, int size, int expected) {
        if (size < 0 || size > packet.readableBytes()) {
            throw new LegacyProtocolException("Bad chunk data size " + size);
        }
        if (in.length < expected) {
            in = new byte[expected];
        }
        inflater.reset();
        inflater.setInput(packet.nioBuffer(packet.readerIndex(), size));
        int length = 0;
        try {
            while (length < expected && !inflater.finished()) {
                final int n = inflater.inflate(in, length, expected - length);
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    break;
                }
                length += n;
            }
        } catch (DataFormatException e) {
            throw new LegacyProtocolException("Bad compressed chunk data", e);
        }
        if (length != expected) {
            throw new LegacyProtocolException("Chunk of " + length + " bytes, expected " + expected);
        }
    }

    private int deflate(int length) {
        deflater.reset();
        deflater.setInput(out, 0, length);
        deflater.finish();
        int total = 0;
        while (!deflater.finished()) {
            if (compressed.length - total < 64) {
                compressed = Arrays.copyOf(compressed, compressed.length * 2);
            }
            total += deflater.deflate(compressed, total, compressed.length - total);
        }
        return total;
    }
}
