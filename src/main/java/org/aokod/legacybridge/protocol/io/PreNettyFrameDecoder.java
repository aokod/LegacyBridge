package org.aokod.legacybridge.protocol.io;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyProtocolException;
import org.aokod.legacybridge.protocol.LegacyProtocolVersion;

public final class PreNettyFrameDecoder {

    private static final class NeedMoreData extends RuntimeException {
        private static final NeedMoreData INSTANCE = new NeedMoreData();

        private NeedMoreData() {
            super(null, null, false, false);
        }
    }

    private PreNettyFrameDecoder() {
    }

    public static int measure(ByteBuf buf) {
        return measure(buf, LegacyProtocolVersion.R1_6_4);
    }

    public static int measure(ByteBuf buf, int protocol) {
        if (!buf.isReadable()) {
            return -1;
        }
        final boolean r1_5_2 = protocol <= LegacyProtocolVersion.R1_5_2;
        final boolean r1_3_2 = protocol <= LegacyProtocolVersion.R1_3_2;
        final boolean r1_2_5 = protocol <= LegacyProtocolVersion.R1_2_5;
        final boolean r1_0 = protocol <= LegacyProtocolVersion.R1_0;
        final boolean b1_8 = protocol <= LegacyProtocolVersion.B1_8;
        final boolean b1_7 = protocol <= LegacyProtocolVersion.B1_7;
        final boolean b1_4 = protocol <= LegacyProtocolVersion.B1_4;
        final boolean b1_1 = protocol <= LegacyProtocolVersion.B1_1;
        final boolean a1_2_6 = protocol <= LegacyProtocolVersion.A1_2_6;
        final boolean a1_2_2 = protocol <= LegacyProtocolVersion.A1_2_2;
        final boolean a1_0_17 = protocol <= LegacyProtocolVersion.A1_0_17;
        final Cursor c = new Cursor(buf, b1_4);
        try {
            final int id = c.u8();
            switch (id) {
                case 0x00 -> c.skip(b1_7 ? 0 : 4); // keep alive: int id (Beta 1.8+)
                case 0x01 -> { // login (1.2.5 and older): int protocol, then what that version has
                    if (protocol != LegacyProtocolVersion.UNKNOWN) {
                        throw unknown(id, protocol);
                    }
                    final int number = c.s32();
                    if (LegacyProtocolVersion.ofLogin(number, true) == LegacyProtocolVersion.UNKNOWN
                            && LegacyProtocolVersion.ofLogin(number, false) == LegacyProtocolVersion.UNKNOWN) {
                        break; // unsupported, and refused on its protocol alone
                    }
                    switch (LegacyProtocolVersion.ofLogin(number, c.startsWithUtf())) {
                        case LegacyProtocolVersion.R1_2_5, LegacyProtocolVersion.R1_2_3 -> {
                            c.string(); // username
                            c.string(); // level type
                            c.skip(4 + 4 + 3); // game mode, dimension, difficulty, world height, max players
                        }
                        case LegacyProtocolVersion.R1_1 -> {
                            c.string(); // username
                            c.skip(8); // seed
                            c.string(); // level type
                            c.skip(4 + 4); // as above, but the dimension is a byte
                        }
                        case LegacyProtocolVersion.R1_0, LegacyProtocolVersion.B1_8 -> {
                            c.string(); // username
                            c.skip(8 + 4 + 4);
                        }
                        case LegacyProtocolVersion.B1_7, LegacyProtocolVersion.B1_6, LegacyProtocolVersion.B1_5 -> {
                            c.string(); // username
                            c.skip(8 + 1); // seed, dimension
                        }
                        case LegacyProtocolVersion.B1_4, LegacyProtocolVersion.B1_3, LegacyProtocolVersion.B1_2,
                             LegacyProtocolVersion.B1_1, LegacyProtocolVersion.A1_2_6, LegacyProtocolVersion.A1_2_3,
                             LegacyProtocolVersion.A1_2_2, LegacyProtocolVersion.A1_2_1 -> {
                            c.utf(); // username
                            c.utf(); // "Password"
                            c.skip(8 + 1);
                        }
                        case LegacyProtocolVersion.A1_1, LegacyProtocolVersion.A1_0_17, LegacyProtocolVersion.A1_0_16,
                             LegacyProtocolVersion.A1_0_15 -> {
                            c.utf();
                            c.utf();
                        }
                        default -> { // refused, too
                        }
                    }
                }
                case 0x02 -> { // handshake: byte protocol, string username, string host, int port
                    if (c.peekU8() == 0) { // 1.2.5 and older: one string, "username;host:port"
                        if (c.startsWithUtf()) {
                            c.utf();
                        } else {
                            c.string();
                        }
                        break;
                    }
                    c.skip(1);
                    c.string();
                    c.string();
                    c.skip(4);
                }
                case 0x03 -> c.string(); // chat
                case 0x05 -> { // inventory (Alpha): int part, short count, items
                    if (!a1_2_6 || a1_0_17) {
                        throw unknown(id, protocol);
                    }
                    c.skip(4);
                    final int count = c.s16();
                    if (count < 0) {
                        throw new LegacyProtocolException("Negative item count " + count);
                    }
                    for (int i = 0; i < count; i++) {
                        c.slot(true, true);
                    }
                }
                case 0x07 -> { // use entity (Alpha 1.2.2+): int player, int target, bool left click (Alpha 1.2.3+)
                    if (a1_2_2 && protocol < LegacyProtocolVersion.A1_2_2) {
                        throw unknown(id, protocol);
                    }
                    c.skip(a1_2_2 ? 8 : 9);
                }
                case 0x09 -> { // respawn (1.2.5 - Alpha 1.2.3): dimension, 2 bytes, short height, seed, string level type
                    if (!r1_2_5 || a1_2_2) {
                        throw unknown(id, protocol);
                    }
                    if (b1_7) { // only the dimension; Beta 1.5: nothing
                        c.skip(protocol <= LegacyProtocolVersion.B1_5 ? 0 : 1);
                        break;
                    }
                    c.skip(protocol <= LegacyProtocolVersion.R1_1 ? 1 + 2 + 2 + 8 : 4 + 2 + 2);
                    if (!r1_0) {
                        c.string();
                    }
                }
                case 0x0A -> c.skip(1); // player: on ground
                case 0x0B -> c.skip(33); // position: x, y, stance, z, on ground
                case 0x0C -> c.skip(9); // look: yaw, pitch, on ground
                case 0x0D -> c.skip(41); // position and look
                case 0x0E -> c.skip(11); // digging: status, x, y, z, face
                case 0x0F -> { // block placement: x, y, z, direction, item, cursor x/y/z (1.3+)
                    if (a1_2_6) { // short item, x, y, z, direction
                        c.skip(12);
                        break;
                    }
                    c.skip(10);
                    if (b1_1) {
                        c.slotB1_1();
                        break;
                    }
                    c.slot(r1_2_5, b1_8);
                    c.skip(r1_2_5 ? 0 : 3);
                }
                case 0x10 -> c.skip(a1_2_6 ? 6 : 2); // held item change: short slot; Alpha: int entity (0), short item
                case 0x12 -> c.skip(5); // animation: int entity, byte animation
                case 0x13 -> { // entity action (Beta 1.2+): int entity, byte action, int jump boost (1.6+)
                    if (b1_1) {
                        throw unknown(id, protocol);
                    }
                    c.skip(r1_5_2 ? 5 : 9);
                }
                case 0x15 -> { // spawn item (Alpha), one the player dropped: int entity, short item, byte count, 3 ints, 3 bytes
                    if (!a1_2_6) {
                        throw unknown(id, protocol);
                    }
                    c.skip(22);
                }
                case 0x1B -> { // steer vehicle: float, float, bool, bool (1.6+); Beta 1.3 - 1.0: an unused position
                    if (r1_0 && protocol > LegacyProtocolVersion.B1_2) {
                        c.skip(18);
                        break;
                    }
                    if (r1_5_2) {
                        throw unknown(id, protocol);
                    }
                    c.skip(10);
                }
                case 0x3B -> { // tile entity (Alpha): int x, short y, int z, unsigned short length, NBT
                    if (!a1_2_6 || a1_0_17) {
                        throw unknown(id, protocol);
                    }
                    c.skip(10);
                    c.skip(c.s16() & 0xFFFF);
                }
                case 0x65 -> { // close window (Beta)
                    if (a1_2_6) {
                        throw unknown(id, protocol);
                    }
                    c.skip(1);
                }
                case 0x66 -> { // click window (Beta): window, slot, button, action, mode (Beta 1.5+), item
                    if (a1_2_6) {
                        throw unknown(id, protocol);
                    }
                    c.skip(b1_4 ? 6 : 7);
                    if (b1_1) {
                        c.slotB1_1();
                        break;
                    }
                    c.slot(r1_2_5, b1_8);
                }
                case 0x6A -> { // confirm transaction (Beta): window, short action, bool
                    if (a1_2_6) {
                        throw unknown(id, protocol);
                    }
                    c.skip(4);
                }
                case 0x6B -> { // creative inventory action (Beta 1.8+): short slot, item; Beta 1.8: 4 shorts
                    if (b1_7) {
                        throw unknown(id, protocol);
                    }
                    c.skip(2);
                    if (b1_8) {
                        c.skip(6);
                    } else {
                        c.slot(r1_2_5, false);
                    }
                }
                case 0x6C -> { // enchant item (1.0+)
                    if (b1_8) {
                        throw unknown(id, protocol);
                    }
                    c.skip(2);
                }
                case 0x82 -> { // update sign (Beta): int x, short y, int z, 4 lines
                    if (a1_2_6) {
                        throw unknown(id, protocol);
                    }
                    c.skip(10);
                    c.string();
                    c.string();
                    c.string();
                    c.string();
                }
                case 0xCA -> { // player abilities: flags, fly and walk speed (floats in 1.6+); 4 bools in 1.2.5
                    if (protocol <= LegacyProtocolVersion.R1_2_3) {
                        throw unknown(id, protocol);
                    }
                    c.skip(r1_2_5 ? 4 : r1_5_2 ? 3 : 9);
                }
                case 0xCB -> { // tab complete (1.3+)
                    if (r1_2_5) {
                        throw unknown(id, protocol);
                    }
                    c.string();
                }
                case 0xCC -> { // client settings (1.3+): locale, view distance, chat flags, difficulty, cape (1.4+)
                    if (r1_2_5) {
                        throw unknown(id, protocol);
                    }
                    c.string();
                    c.skip(r1_3_2 ? 3 : 4);
                }
                case 0xCD -> { // client statuses (1.3+)
                    if (r1_2_5) {
                        throw unknown(id, protocol);
                    }
                    c.skip(1);
                }
                case 0xFA -> { // plugin message (1.1+): string channel, short length, data
                    if (r1_0) {
                        throw unknown(id, protocol);
                    }
                    c.string();
                    final int length = c.s16();
                    if (length > 0) {
                        c.skip(length);
                    }
                }
                case 0xFC -> { // encryption key response: short-prefixed secret and token
                    c.byteArray();
                    c.byteArray();
                }
                case 0xFF -> c.string(); // disconnect
                default -> throw unknown(id, protocol);
            }
            return c.length();
        } catch (NeedMoreData e) {
            return -1;
        }
    }

    private static LegacyProtocolException unknown(int id, int protocol) {
        return new LegacyProtocolException(String.format("Unknown serverbound %s packet 0x%02X",
                protocol != LegacyProtocolVersion.UNKNOWN ? LegacyProtocolVersion.name(protocol) : "legacy", id));
    }

    private static final class Cursor {
        private final ByteBuf buf;
        private final boolean utf;
        private final int start;
        private final int end;
        private int pos;

        Cursor(ByteBuf buf, boolean utf) {
            this.buf = buf;
            this.utf = utf;
            this.start = buf.readerIndex();
            this.end = buf.writerIndex();
            this.pos = this.start;
        }

        int length() {
            return pos - start;
        }

        private void need(int n) {
            if (end - pos < n) {
                throw NeedMoreData.INSTANCE;
            }
        }

        void skip(int n) {
            need(n);
            pos += n;
        }

        int u8() {
            need(1);
            return buf.getUnsignedByte(pos++);
        }

        int peekU8() {
            need(1);
            return buf.getUnsignedByte(pos);
        }

        int s32() {
            need(4);
            final int v = buf.getInt(pos);
            pos += 4;
            return v;
        }

        int s16() {
            need(2);
            final int v = buf.getShort(pos);
            pos += 2;
            return v;
        }

        boolean startsWithUtf() {
            need(2);
            if (buf.getShort(pos) == 0) {
                return false;
            }
            need(3);
            return buf.getByte(pos + 2) != 0;
        }

        void utf() {
            need(2);
            final int length = buf.getUnsignedShort(pos);
            skip(2 + length);
        }

        void string() {
            if (utf) {
                utf();
                return;
            }
            final int length = s16();
            if (length < 0) {
                throw new LegacyProtocolException("Negative string length " + length);
            }
            skip(length * 2);
        }

        void byteArray() {
            final int length = s16();
            if (length < 0) {
                throw new LegacyProtocolException("Negative byte array length " + length);
            }
            skip(length);
        }

        void slotB1_1() {
            if (s16() >= 0) {
                skip(2);
            }
        }

        void slot(boolean r1_2_5, boolean b1_8) {
            final int id = s16();
            if (id >= 0) {
                skip(3);
                if (b1_8 || r1_2_5 && !LegacyItems1_2.hasNbt(id)) {
                    return;
                }
                final int nbtLength = s16();
                if (nbtLength > 0) {
                    skip(nbtLength);
                }
            }
        }
    }
}
