package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufInputStream;
import io.netty.buffer.ByteBufOutputStream;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

final class SavedData {

    static final byte END = 0;
    static final byte BYTE = 1;
    static final byte SHORT = 2;
    static final byte INT = 3;
    static final byte STRING = 8;
    static final byte LIST = 9;
    static final byte COMPOUND = 10;

    private static final int MAX_LENGTH = 4096;

    private SavedData() {
    }

    static ByteBuf block(String id, int x, int y, int z) {
        final ByteBuf nbt = Unpooled.buffer(256);
        tag(COMPOUND, "", nbt);
        tag(STRING, "id", nbt);
        LegacyTypes.writeUtf(nbt, id);
        tag(INT, "x", nbt).writeInt(x);
        tag(INT, "y", nbt).writeInt(y);
        tag(INT, "z", nbt).writeInt(z);
        return nbt;
    }

    static ByteBuf tag(byte type, String name, ByteBuf nbt) {
        nbt.writeByte(type);
        LegacyTypes.writeUtf(nbt, name);
        return nbt;
    }

    static void pack(ByteBuf nbt, ByteBuf out) {
        final int start = out.writerIndex();
        out.writeShort(0);
        try (GZIPOutputStream gzip = new GZIPOutputStream(new ByteBufOutputStream(out))) {
            nbt.readBytes(gzip, nbt.readableBytes());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        out.setShort(start, out.writerIndex() - start - 2);
    }

    static ByteBuf unpack(ByteBuf data) {
        final byte[] bytes = new byte[MAX_LENGTH + 1];
        final int length;
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteBufInputStream(data))) {
            length = gzip.readNBytes(bytes, 0, bytes.length);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return length > MAX_LENGTH ? null : Unpooled.wrappedBuffer(bytes, 0, length);
    }
}
