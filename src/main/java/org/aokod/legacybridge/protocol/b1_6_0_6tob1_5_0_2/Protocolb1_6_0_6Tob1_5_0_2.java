package org.aokod.legacybridge.protocol.b1_6_0_6tob1_5_0_2;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocolb1_6_0_6Tob1_5_0_2 implements LegacyStep {

    private static final int OVERWORLD = 0;
    private static final int NETHER = -1;
    private static final long NOON = 6000;
    private static final long MIDNIGHT = 18000;

    private static final int SNOWBALL = 61;
    private static final int FIREBALL = 63;

    private static final int NO_BED = 0;
    private static final int LEAVE_BED = 3;
    private static final int WAKE_UP = 3;

    private byte[] login;
    private int player;
    private int dimension;
    private boolean terrainScreen;
    private int closing;
    private int slot;
    private boolean inBed;
    private boolean wakeDue;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        if (wakeDue && id != 0x01 && id != 0x09 && id != 0xFF) {
            wakeDue = false;
            out.begin(0x12).writeInt(player).writeByte(WAKE_UP);
        }
        switch (id) {
            case 0x01 -> { // login: int entity, string username, long seed, byte dimension
                final boolean first = login == null;
                final int end = packet.writerIndex() - 1;
                login = ByteBufUtil.getBytes(packet, base + 1, end - base - 1);
                player = packet.getInt(base + 1);
                dimension = packet.getByte(end);
                newWorld(first, out);
            }
            case 0x04 -> { // time: long
                if (dimension == OVERWORLD) {
                    out.add(packet);
                } else {
                    time(out);
                }
            }
            case 0x09 -> { // respawn: byte dimension
                final int newDimension = packet.getByte(base + 1);
                if (newDimension != dimension) {
                    dimension = newDimension;
                    newWorld(false, out);
                } else { // the client keeps its world
                    newPlayer();
                    out.begin(0x09);
                }
            }
            case 0x0D -> { // position and look
                out.add(packet);
                if (terrainScreen) {
                    terrainScreen = false;
                    closing++;
                    out.begin(0x65).writeByte(0);
                }
            }
            case 0x11 -> { // use bed: int entity, ...
                inBed |= packet.getInt(base + 1) == player;
                out.add(packet);
            }
            case 0x12 -> { // animation: int entity, byte animation
                if (packet.getInt(base + 1) == player && packet.getByte(base + 5) == WAKE_UP) {
                    inBed = false;
                }
                out.add(packet);
            }
            case 0x17 -> spawnObject(packet, out);
            case 0x3D, 0x83 -> { // effect, map data: Beta 1.6
            }
            case 0x46 -> { // game state: byte reason; it only rains in the Overworld
                if (dimension == OVERWORLD || packet.getByte(base + 1) == NO_BED) {
                    out.add(packet);
                }
            }
            default -> out.add(packet);
        }
    }

    private void newWorld(boolean first, LegacyPacketBuffer out) {
        newPlayer();
        out.begin(0x01).writeBytes(login).writeByte(OVERWORLD);
        if (!first) {
            out.begin(0x09);
            terrainScreen = true;
        }
        if (dimension != OVERWORLD) {
            time(out);
        }
    }

    private void newPlayer() {
        slot = 0;
        inBed = false;
        wakeDue = false;
    }

    private void time(LegacyPacketBuffer out) {
        out.begin(0x04).writeLong(dimension == NETHER ? MIDNIGHT : NOON);
    }

    private static void spawnObject(ByteBuf in, LegacyPacketBuffer out) {
        final int base = in.readerIndex();
        final int type = in.getUnsignedByte(base + 5);
        final ByteBuf o = out.begin(0x17);
        o.writeInt(in.getInt(base + 1));
        o.writeByte(type == FIREBALL ? SNOWBALL : type);
        o.writeBytes(in, base + 6, 12);
        if (in.getInt(base + 18) > 0) { // velocity: int entity, 3 shorts; an arrow turns to where it flies
            out.begin(0x1C).writeInt(in.getInt(base + 1)).writeBytes(in, base + 22, 6);
        }
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x09 -> out.begin(0x09).writeByte(dimension); // respawn
            case 0x10 -> { // held item change: short slot
                slot = packet.getShort(base + 1);
                out.add(packet);
            }
            case 0x13 -> { // entity action: int entity, byte action
                wakeDue |= packet.getByte(base + 5) == LEAVE_BED && !inBed;
                out.add(packet);
            }
            case 0x65 -> { // close window: byte window
                if (closing == 0) {
                    out.add(packet);
                    return;
                }
                closing--;
                out.begin(0x10).writeShort(slot);
            }
            default -> out.add(packet);
        }
    }
}
