package org.aokod.legacybridge.protocol.r1_5_2tor1_4_6_7;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;

public final class Protocolr1_5_2Tor1_4_6_7 implements LegacyStep {

    private static final int CHEST_WINDOW = 0;
    private static final int DISPENSER_WINDOW = 3;
    private static final int HOPPER_WINDOW = 9;
    private static final int DROPPER_WINDOW = 10;
    private static final int HOPPER_SLOTS = 5;
    /** A hopper opens as a chest row: 9 slots, so the player's own start 4 later. */
    private static final int FILLER_SLOTS = 9 - HOPPER_SLOTS;
    private static final int MINECART = 10;
    private static final int NONE = Integer.MIN_VALUE;

    /** The open window shown as a chest row in place of a hopper (a signed window id), or NONE. */
    private int hopperWindow = NONE;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int id = packet.getUnsignedByte(packet.readerIndex());
        switch (id) {
            case 0x01, 0x09 -> { // login, respawn: no window is open in a new world
                hopperWindow = NONE;
                out.add(packet);
            }
            case 0x17 -> spawnObject(packet, out);
            case 0x3F, 0xCE, 0xCF, 0xD0, 0xD1 -> { // particles, objectives, scores, display slots, teams: 1.5
            }
            case 0x64 -> openWindow(packet, out);
            case 0x65 -> { // close window
                if (packet.getByte(packet.readerIndex() + 1) == hopperWindow) {
                    hopperWindow = NONE;
                }
                out.add(packet);
            }
            case 0x67 -> setSlot(packet, out);
            case 0x68 -> windowItems(packet, out);
            default -> out.add(packet);
        }
    }

    private static void spawnObject(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        if (in.getUnsignedByte(base + 5) != MINECART) {
            out.add(in);
            return;
        }
        final int kind = in.getInt(base + 20);
        final ByteBuf o = out.begin(0x17);
        o.writeBytes(in, base + 1, 4); // entity id
        o.writeByte(kind == 1 || kind == 2 ? MINECART + kind : MINECART);
        o.writeBytes(in, base + 6, 14); // x, y, z, pitch, yaw
        o.writeInt(0);
    }

    private void openWindow(ByteBuf in, LegacyPacketBuffer out) {
        in.skipBytes(1);
        final byte window = in.readByte();
        int type = in.readUnsignedByte();
        String title = LegacyTypes.readString(in, Short.MAX_VALUE);
        int slots = in.readUnsignedByte();
        final boolean givenTitle = in.readBoolean();
        hopperWindow = NONE;
        if (type == HOPPER_WINDOW) {
            hopperWindow = window;
            type = CHEST_WINDOW;
            slots = HOPPER_SLOTS + FILLER_SLOTS;
            if (!givenTitle) {
                title = "Hopper"; // 1.4.7 has no "container.hopper" to translate
            }
        } else if (type == DROPPER_WINDOW) {
            type = DISPENSER_WINDOW; // the same 3 x 3 grid; the client names it itself
        }
        final ByteBuf o = out.begin(0x64);
        o.writeByte(window);
        o.writeByte(type);
        LegacyTypes.writeString(o, title, 32);
        o.writeByte(slots);
    }

    private void setSlot(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final short slot = in.getShort(base + 2);
        if (hopperWindow == NONE || in.getByte(base + 1) != hopperWindow || slot < HOPPER_SLOTS) {
            out.add(in);
            return;
        }
        final ByteBuf o = out.begin(0x67);
        o.writeByte(hopperWindow);
        o.writeShort(slot + FILLER_SLOTS);
        o.writeBytes(in, base + 4, in.writerIndex() - base - 4);
    }

    private void windowItems(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int count = in.getShort(base + 2);
        if (hopperWindow == NONE || in.getByte(base + 1) != hopperWindow || count < HOPPER_SLOTS) {
            out.add(in);
            return;
        }
        in.readerIndex(base + 4);
        for (int i = 0; i < HOPPER_SLOTS; i++) {
            skipItem(in);
        }
        final int fillerAt = in.readerIndex();
        final ByteBuf o = out.begin(0x68);
        o.writeByte(hopperWindow);
        o.writeShort(count + FILLER_SLOTS);
        o.writeBytes(in, base + 4, fillerAt - base - 4);
        for (int i = 0; i < FILLER_SLOTS; i++) {
            o.writeShort(-1); // empty
        }
        o.writeBytes(in, fillerAt, in.writerIndex() - fillerAt);
    }

    private static void skipItem(ByteBuf in) {
        if (in.readShort() < 0) {
            return;
        }
        in.skipBytes(3);
        final int nbt = in.readShort();
        if (nbt > 0) {
            in.skipBytes(nbt);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int id = packet.getUnsignedByte(packet.readerIndex());
        switch (id) {
            case 0x65 -> { // close window
                if (packet.getByte(packet.readerIndex() + 1) == hopperWindow) {
                    hopperWindow = NONE;
                }
                out.add(packet);
            }
            case 0x66 -> clickWindow(packet, out);
            default -> out.add(packet);
        }
    }

    private void clickWindow(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final short slot = in.getShort(base + 2);
        if (hopperWindow == NONE || in.getByte(base + 1) != hopperWindow || slot < HOPPER_SLOTS) {
            out.add(in); // also slot -999, outside the window
            return;
        }
        if (slot < HOPPER_SLOTS + FILLER_SLOTS) {
            // A filler slot, which the server does not have. Whatever the client put there is still
            // the server's (on the cursor), and back in the inventory once the window closes.
            return;
        }
        final ByteBuf o = out.begin(0x66);
        o.writeByte(hopperWindow);
        o.writeShort(slot - FILLER_SLOTS);
        o.writeBytes(in, base + 4, in.writerIndex() - base - 4);
    }

    Integer hopperWindow() {
        return hopperWindow == NONE ? null : hopperWindow;
    }
}
