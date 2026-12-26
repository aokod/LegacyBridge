package org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6;

import io.netty.buffer.ByteBuf;
import java.util.Arrays;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

final class SignData {

    static final int LINES = 4;
    static final int LINE_LENGTH = 15;

    private static final String ID = "Sign";
    private static final String TEXT = "Text";

    private SignData() {
    }

    static void write(int x, int y, int z, String[] lines, ByteBuf out) {
        final ByteBuf nbt = SavedData.block(ID, x, y, z);
        for (int i = 0; i < LINES; i++) {
            SavedData.tag(SavedData.STRING, TEXT + (i + 1), nbt);
            LegacyTypes.writeUtf(nbt, lines[i]);
        }
        nbt.writeByte(SavedData.END);
        SavedData.pack(nbt, out);
    }

    static String[] read(ByteBuf in) {
        if (in.readByte() != SavedData.COMPOUND) {
            return null;
        }
        LegacyTypes.readUtf(in);
        final String[] lines = new String[LINES];
        Arrays.fill(lines, "");
        boolean sign = false;
        for (byte type = in.readByte(); type != SavedData.END; type = in.readByte()) {
            final String name = LegacyTypes.readUtf(in);
            switch (type) {
                case SavedData.INT -> in.skipBytes(4);
                case SavedData.STRING -> {
                    final String value = LegacyTypes.readUtf(in);
                    sign |= name.equals("id") && value.equals(ID);
                    for (int i = 0; i < LINES; i++) {
                        if (name.equals(TEXT + (i + 1))) {
                            lines[i] = LegacyTypes.truncate(value, LINE_LENGTH);
                        }
                    }
                }
                default -> { // a sign has nothing else
                    return null;
                }
            }
        }
        return sign ? lines : null;
    }
}
