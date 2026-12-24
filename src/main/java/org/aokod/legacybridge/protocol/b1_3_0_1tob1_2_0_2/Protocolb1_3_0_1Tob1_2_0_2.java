package org.aokod.legacybridge.protocol.b1_3_0_1tob1_2_0_2;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.LegacyStep;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

public final class Protocolb1_3_0_1Tob1_2_0_2 implements LegacyStep {

    private static final int CLICK = 0;
    private static final int HIT = 1;
    private static final int RELEASE = 2;
    private static final int BROKEN = 3;
    private static final int START = 0;
    private static final int ABORT = 1;
    private static final int FINISH = 2;

    private static final int HIT_DELAY = 5;

    private static final int LEAVE_BED = 3;
    private static final int WAKE_UP = 3;

    private int player;
    private boolean leaveBed;

    private boolean digging;
    private int x;
    private int y;
    private int z;
    private int face;
    private int hitDelay;
    private boolean hit;

    @Override
    public void clientbound(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        switch (packet.getUnsignedByte(base)) {
            case 0x01 -> { // login: int entity, ...
                player = packet.getInt(base + 1);
                newPlayer();
                out.add(packet);
            }
            case 0x09 -> { // respawn
                newPlayer();
                out.add(packet);
            }
            case 0x11 -> leaveBed |= packet.getInt(base + 1) == player; // use bed: int entity, ...
            case 0x12 -> { // animation: int entity, byte animation
                if (packet.getByte(base + 5) != WAKE_UP) {
                    out.add(packet);
                }
            }
            case 0x35 -> { // block change: int x, byte y, int z, byte id, byte metadata
                if (packet.getByte(base + 10) == 0
                        && isDigging(packet.getInt(base + 1), packet.getUnsignedByte(base + 5), packet.getInt(base + 6))) {
                    digging = false; // it broke at the first hit, or someone else was faster
                }
                out.add(packet);
            }
            default -> out.add(packet);
        }
    }

    private void newPlayer() {
        leaveBed = false;
        digging = false;
        hitDelay = 0;
        hit = false;
    }

    @Override
    public void serverbound(ByteBuf packet, LegacyPacketBuffer out) {
        if (leaveBed) {
            leaveBed = false;
            out.begin(0x13).writeInt(player).writeByte(LEAVE_BED);
        }
        final int base = packet.readerIndex();
        if (packet.getUnsignedByte(base) != 0x0E) {
            out.add(packet);
            return;
        }
        // digging: byte status, int x, byte y, int z, byte face
        final int status = packet.getUnsignedByte(base + 1);
        final int blockX = packet.getInt(base + 2);
        final int blockY = packet.getUnsignedByte(base + 6);
        final int blockZ = packet.getInt(base + 7);
        final int blockFace = packet.getUnsignedByte(base + 11);
        switch (status) {
            case CLICK -> start(blockX, blockY, blockZ, blockFace, out);
            case HIT -> {
                if (hitDelay > 0) {
                    hitDelay--;
                } else {
                    start(blockX, blockY, blockZ, blockFace, out);
                }
            }
            case RELEASE -> {
                abort(out);
                hitDelay = 0;
            }
            case BROKEN -> {
                start(blockX, blockY, blockZ, blockFace, out);
                digging = false;
                dig(FINISH, out);
                if (hit) {
                    hitDelay = HIT_DELAY;
                }
            }
            default -> out.add(packet); // drop the held item
        }
        hit = status == HIT;
    }

    private boolean isDigging(int blockX, int blockY, int blockZ) {
        return digging && blockX == x && blockY == y && blockZ == z;
    }

    private void start(int blockX, int blockY, int blockZ, int blockFace, LegacyPacketBuffer out) {
        if (isDigging(blockX, blockY, blockZ)) {
            return;
        }
        abort(out);
        digging = true;
        x = blockX;
        y = blockY;
        z = blockZ;
        face = blockFace;
        dig(START, out);
    }

    private void abort(LegacyPacketBuffer out) {
        if (digging) {
            digging = false;
            dig(ABORT, out);
        }
    }

    private void dig(int status, LegacyPacketBuffer out) {
        out.begin(0x0E).writeByte(status).writeInt(x).writeByte(y).writeInt(z).writeByte(face);
    }
}
