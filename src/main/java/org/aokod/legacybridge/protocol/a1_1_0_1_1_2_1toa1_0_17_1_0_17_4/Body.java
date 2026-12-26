package org.aokod.legacybridge.protocol.a1_1_0_1_1_2_1toa1_0_17_1_0_17_4;

import io.netty.buffer.ByteBuf;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;

final class Body {

    private enum State {
        ALIVE,
        DEAD,
        RETURNING
    }

    static final double EYE_HEIGHT = 1.62F;
    private static final double LYING = 0.5;
    private static final double SPAWN = 8.5;
    private static final float SPAWN_YAW = -180;
    private static final double FAR = 4;
    private static final int RETURN_TICKS = 100;
    private static final int ANSWER_TICKS = 60;

    private State state = State.ALIVE;
    private double x;
    private double y;
    private double z;
    private float yaw;
    private float pitch;
    private boolean unanswered;
    private int waited;
    private boolean due;
    private int returning;

    boolean isAlive() {
        return state == State.ALIVE;
    }

    boolean isDead() {
        return state == State.DEAD;
    }

    boolean put(ByteBuf packet) {
        final int base = packet.readerIndex();
        x = packet.getDouble(base + 1);
        y = packet.getDouble(base + 9) - EYE_HEIGHT;
        z = packet.getDouble(base + 25);
        yaw = packet.getFloat(base + 33);
        pitch = packet.getFloat(base + 37);
        unanswered = true;
        waited = 0;
        due = state == State.RETURNING;
        return state == State.ALIVE;
    }

    boolean move(ByteBuf packet, LegacyPacketBuffer out) {
        final int base = packet.readerIndex();
        final int id = packet.getUnsignedByte(base);
        boolean respawned = false;
        if (id == 0x0B || id == 0x0D) { // double x, double feet, double eyes, double z, ...
            final boolean lying = packet.getDouble(base + 17) - packet.getDouble(base + 9) < LYING;
            if (lying) {
                state = State.DEAD;
            } else if (state == State.DEAD || state == State.ALIVE && id == 0x0D && isNew(packet)) {
                state = State.RETURNING;
                returning = 0;
                due = true;
                respawned = true;
            } else if (state == State.RETURNING && packet.getDouble(base + 1) == x && packet.getDouble(base + 25) == z) {
                state = State.ALIVE;
            }
        }
        if (state == State.ALIVE) {
            follow(id, packet);
            out.add(packet);
            return false;
        }
        if (state == State.RETURNING && ++returning % RETURN_TICKS == 0) {
            due = true;
        }
        stand(out);
        return respawned;
    }

    void stand(LegacyPacketBuffer out) {
        if (state == State.DEAD && unanswered) {
            unanswered = false;
            out.begin(0x0D).writeDouble(x).writeDouble(y).writeDouble(y + EYE_HEIGHT).writeDouble(z).writeFloat(yaw).writeFloat(pitch)
                    .writeBoolean(true);
        } else {
            out.begin(0x0A).writeBoolean(true);
        }
    }

    private void follow(int id, ByteBuf packet) {
        final int base = packet.readerIndex();
        if (id == 0x0B || id == 0x0D) {
            if (unanswered && (packet.getDouble(base + 1) != x || packet.getDouble(base + 25) != z) && ++waited < ANSWER_TICKS) {
                return; // it does not know yet
            }
            unanswered = false;
            x = packet.getDouble(base + 1);
            y = packet.getDouble(base + 9);
            z = packet.getDouble(base + 25);
        }
        final int look = id == 0x0D ? base + 33 : base + 1;
        if (id == 0x0C || id == 0x0D) {
            yaw = packet.getFloat(look);
            pitch = packet.getFloat(look + 4);
        }
    }

    private boolean isNew(ByteBuf packet) {
        final int base = packet.readerIndex();
        return packet.getDouble(base + 1) == SPAWN && packet.getDouble(base + 25) == SPAWN && packet.getFloat(base + 33) == SPAWN_YAW
                && packet.getFloat(base + 37) == 0 && Math.max(Math.abs(x - SPAWN), Math.abs(z - SPAWN)) > FAR;
    }

    void answer(LegacyPacketBuffer out) {
        if (due) {
            due = false;
            out.begin(0x0D).writeDouble(x).writeDouble(y + EYE_HEIGHT).writeDouble(y).writeDouble(z).writeFloat(yaw).writeFloat(pitch)
                    .writeBoolean(true);
        }
    }

    double x() {
        return x;
    }

    double eyes() {
        return y + EYE_HEIGHT;
    }

    double z() {
        return z;
    }
}
