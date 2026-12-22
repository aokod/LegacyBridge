package org.aokod.legacybridge.protocol.r1_7_6_10tor1_6_4;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.io.LegacyTypes;
import org.aokod.legacybridge.protocol.io.ModernTypes;

public final class ServerboundTranslator1_6_4 {

    public enum Result {
        TRANSLATED,
        DROPPED,
        DISCONNECT
    }

    private static final int MAX = Short.MAX_VALUE;
    /** Vanilla 1.7.2 servers kick for chat messages longer than this. */
    private static final int CHAT_MAX = 100;

    private ServerboundTranslator1_6_4() {
    }

    public static Result translate(ByteBuf in, ByteBuf out) {
        final int id = in.readUnsignedByte();
        switch (id) {
            case 0x00 -> { // keep alive
                ModernTypes.writeVarInt(out, 0x00);
                out.writeInt(in.readInt());
            }
            case 0x03 -> { // chat
                ModernTypes.writeVarInt(out, 0x01);
                ModernTypes.writeString(out, LegacyTypes.truncate(LegacyTypes.readString(in, MAX), CHAT_MAX));
            }
            case 0x07 -> { // use entity: drop the player's own id
                in.skipBytes(4);
                ModernTypes.writeVarInt(out, 0x02);
                out.writeInt(in.readInt()); // target
                out.writeByte(in.readByte()); // 0 interact, 1 attack
            }
            case 0x0A -> copy(0x03, in, out); // player (on ground)
            case 0x0B -> copy(0x04, in, out); // position: x, feet y, stance, z, on ground
            case 0x0C -> copy(0x05, in, out); // look
            case 0x0D -> copy(0x06, in, out); // position and look
            case 0x0E -> copy(0x07, in, out); // digging
            case 0x0F -> { // block placement
                ModernTypes.writeVarInt(out, 0x08);
                out.writeBytes(in, 10); // x, y, z, direction
                Types1_6_4.copyItemToModern(in, out);
                out.writeBytes(in, 3); // cursor position
            }
            case 0x10 -> copy(0x09, in, out); // held item change
            case 0x12 -> copy(0x0A, in, out); // animation
            case 0x13 -> copy(0x0B, in, out); // entity action
            case 0x1B -> copy(0x0C, in, out); // steer vehicle
            case 0x65 -> copy(0x0D, in, out); // close window
            case 0x66 -> { // click window
                ModernTypes.writeVarInt(out, 0x0E);
                out.writeBytes(in, 7); // window, slot, button, action, mode
                Types1_6_4.copyItemToModern(in, out);
            }
            case 0x6A -> copy(0x0F, in, out); // confirm transaction
            case 0x6B -> { // creative inventory action
                ModernTypes.writeVarInt(out, 0x10);
                out.writeShort(in.readShort());
                Types1_6_4.copyItemToModern(in, out);
            }
            case 0x6C -> copy(0x11, in, out); // enchant item
            case 0x82 -> { // update sign
                ModernTypes.writeVarInt(out, 0x12);
                out.writeInt(in.readInt());
                out.writeShort(in.readShort());
                out.writeInt(in.readInt());
                for (int i = 0; i < 4; i++) {
                    ModernTypes.writeString(out, LegacyTypes.truncate(LegacyTypes.readString(in, MAX), 15));
                }
            }
            case 0xCA -> copy(0x13, in, out); // player abilities
            case 0xCB -> { // tab complete
                ModernTypes.writeVarInt(out, 0x14);
                ModernTypes.writeString(out, LegacyTypes.readString(in, MAX));
            }
            case 0xCC -> clientSettings(in, out);
            case 0xCD -> { // client statuses: 0 = initial spawn (login only), 1 = respawn
                if (in.readByte() != 1) {
                    return Result.DROPPED;
                }
                ModernTypes.writeVarInt(out, 0x16);
                out.writeByte(0); // perform respawn
            }
            case 0xFA -> {
                return pluginMessage(in, out);
            }
            case 0xFF -> {
                in.skipBytes(in.readableBytes());
                return Result.DISCONNECT;
            }
            default -> {
                in.skipBytes(in.readableBytes());
                return Result.DROPPED;
            }
        }
        return Result.TRANSLATED;
    }

    private static void clientSettings(ByteBuf in, ByteBuf out) {
        final String locale = LegacyTypes.readString(in, MAX);
        final int viewDistance = in.readByte();
        final int chatFlags = in.readByte();
        final int difficulty = in.readByte();
        final boolean showCape = in.readBoolean();
        ModernTypes.writeVarInt(out, 0x15);
        ModernTypes.writeString(out, LegacyTypes.truncate(locale, 7));
        // 1.6.4 sends a setting (0 far … 3 tiny); 1.7 sends chunks. "Far" renders ~12 chunks.
        out.writeByte(switch (viewDistance) {
            case 0 -> 12;
            case 1 -> 8;
            case 2 -> 4;
            default -> 2;
        });
        out.writeByte(chatFlags & 7); // chat visibility
        out.writeBoolean((chatFlags & 8) != 0); // chat colors
        out.writeByte(difficulty);
        out.writeBoolean(showCape);
    }

    private static Result pluginMessage(ByteBuf in, ByteBuf out) {
        final String channel = LegacyTypes.readString(in, MAX);
        final int length = in.readShort();
        final ByteBuf data = length > 0 ? in.readSlice(length) : in.readSlice(0);
        ModernTypes.writeVarInt(out, 0x17);
        ModernTypes.writeString(out, LegacyTypes.truncate(channel, 20));
        if (channel.equals("MC|AdvCdm") && data.readableBytes() >= 12) {
            // 1.6.4: int x, y, z, UTF-16 command. 1.7.2: byte type (0 = block), x, y, z, UTF-8 command.
            final int lengthIndex = out.writerIndex();
            out.writeShort(0);
            final int start = out.writerIndex();
            out.writeByte(0);
            out.writeBytes(data, 12);
            ModernTypes.writeString(out, LegacyTypes.readString(data, MAX));
            out.setShort(lengthIndex, out.writerIndex() - start);
            return Result.TRANSLATED;
        }
        out.writeShort(data.readableBytes());
        out.writeBytes(data);
        return Result.TRANSLATED;
    }

    private static void copy(int modernId, ByteBuf in, ByteBuf out) {
        ModernTypes.writeVarInt(out, modernId);
        out.writeBytes(in);
    }
}
