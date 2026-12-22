package org.aokod.legacybridge.protocol.io;

import io.netty.buffer.ByteBuf;
import java.util.Arrays;

public final class LegacyPacketBuffer {

    private final ByteBuf buf;
    private int[] starts = new int[8];
    private int count;

    public LegacyPacketBuffer(ByteBuf buf) {
        this.buf = buf;
    }

    public ByteBuf buf() {
        return buf;
    }

    public ByteBuf begin(int id) {
        mark();
        buf.writeByte(id);
        return buf;
    }

    public void add(ByteBuf packet) {
        mark();
        buf.writeBytes(packet, packet.readerIndex(), packet.readableBytes());
    }

    private void mark() {
        if (count == starts.length) {
            starts = Arrays.copyOf(starts, count * 2);
        }
        starts[count++] = buf.writerIndex();
    }

    public int size() {
        return count;
    }

    public ByteBuf packet(int i) {
        if (i < 0 || i >= count) {
            throw new IndexOutOfBoundsException(i);
        }
        final int end = i + 1 < count ? starts[i + 1] : buf.writerIndex();
        return buf.slice(starts[i], end - starts[i]);
    }

    public void truncate(int writerIndex) {
        while (count > 0 && starts[count - 1] >= writerIndex) {
            count--;
        }
        buf.writerIndex(writerIndex);
    }

    public void clear() {
        count = 0;
        buf.clear();
    }
}
