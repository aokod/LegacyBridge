package org.aokod.legacybridge.protocol;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import java.util.ArrayList;
import java.util.List;
import org.aokod.legacybridge.protocol.a1_0_17_1_0_17_4toa1_0_16_2.Protocola1_0_17_1_0_17_4Toa1_0_16_2;
import org.aokod.legacybridge.protocol.a1_1_0_1_1_2_1toa1_0_17_1_0_17_4.Protocola1_1_0_1_1_2_1Toa1_0_17_1_0_17_4;
import org.aokod.legacybridge.protocol.a1_2_0_1_2_1_1toa1_1_0_1_1_2_1.Protocola1_2_0_1_2_1_1Toa1_1_0_1_1_2_1;
import org.aokod.legacybridge.protocol.a1_2_2toa1_2_0_1_2_1_1.Protocola1_2_2Toa1_2_0_1_2_1_1;
import org.aokod.legacybridge.protocol.a1_2_3_1_2_3_4toa1_2_2.Protocola1_2_3_1_2_3_4Toa1_2_2;
import org.aokod.legacybridge.protocol.a1_2_3_5_1_2_6toa1_2_3_1_2_3_4.Protocola1_2_3_5_1_2_6Toa1_2_3_1_2_3_4;
import org.aokod.legacybridge.protocol.a1_2_3_5_1_2_6toa1_2_3_1_2_3_4.StartPosition;
import org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6.ContainerBlocks;
import org.aokod.legacybridge.protocol.b1_0_1_1_1toa1_2_3_5_1_2_6.Protocolb1_0_1_1_1Toa1_2_3_5_1_2_6;
import org.aokod.legacybridge.protocol.b1_2_0_2tob1_1_2.Protocolb1_2_0_2Tob1_1_2;
import org.aokod.legacybridge.protocol.b1_3_0_1tob1_2_0_2.Protocolb1_3_0_1Tob1_2_0_2;
import org.aokod.legacybridge.protocol.b1_4_0_1tob1_3_0_1.Protocolb1_4_0_1Tob1_3_0_1;
import org.aokod.legacybridge.protocol.b1_5_0_2tob1_4_0_1.Protocolb1_5_0_2Tob1_4_0_1;
import org.aokod.legacybridge.protocol.b1_6_0_6tob1_5_0_2.Protocolb1_6_0_6Tob1_5_0_2;
import org.aokod.legacybridge.protocol.b1_7_0_3tob1_6_0_6.Protocolb1_7_0_3Tob1_6_0_6;
import org.aokod.legacybridge.protocol.b1_8_0_1tob1_7_0_3.Protocolb1_8_0_1Tob1_7_0_3;
import org.aokod.legacybridge.protocol.flight.GlassFloor;
import org.aokod.legacybridge.protocol.flight.OpenAir;
import org.aokod.legacybridge.protocol.flight.Takeoff;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.r1_0_0_1tob1_8_0_1.Protocolr1_0_0_1Tob1_8_0_1;
import org.aokod.legacybridge.protocol.r1_1tor1_0_0_1.Protocolr1_1Tor1_0_0_1;
import org.aokod.legacybridge.protocol.r1_2_1_3tor1_1.BlockWatcher;
import org.aokod.legacybridge.protocol.r1_2_1_3tor1_1.Protocolr1_2_1_3Tor1_1;
import org.aokod.legacybridge.protocol.r1_2_1_3tor1_1.WatchedBlocks;
import org.aokod.legacybridge.protocol.r1_2_4_5tor1_2_1_3.Protocolr1_2_4_5Tor1_2_1_3;
import org.aokod.legacybridge.protocol.r1_3_1_2tor1_2_4_5.Protocolr1_3_1_2Tor1_2_4_5;
import org.aokod.legacybridge.protocol.r1_4_2tor1_3_1_2.Protocolr1_4_2Tor1_3_1_2;
import org.aokod.legacybridge.protocol.r1_4_4_5tor1_4_2.Protocolr1_4_4_5Tor1_4_2;
import org.aokod.legacybridge.protocol.r1_4_6_7tor1_4_4_5.Protocolr1_4_6_7Tor1_4_4_5;
import org.aokod.legacybridge.protocol.r1_5_2tor1_4_6_7.Protocolr1_5_2Tor1_4_6_7;
import org.aokod.legacybridge.protocol.r1_6_1tor1_5_2.Protocolr1_6_1Tor1_5_2;
import org.aokod.legacybridge.protocol.r1_6_2tor1_6_1.Protocolr1_6_2Tor1_6_1;

final class StepChain {

    interface Failure {
        void failed(boolean clientbound, LegacyStep step, int legacyId, RuntimeException e);
    }

    private static final int TRIM_CAPACITY = 1 << 18;
    private static final int INITIAL_CAPACITY = 1024;

    static LegacyStep[] stepsFor(int protocol, int chunkCompressionLevel, Takeoff glassBlockFlight) {
        final List<LegacyStep> steps = new ArrayList<>();
        final OpenAir air = glassBlockFlight != Takeoff.NONE && protocol <= LegacyProtocolVersion.B1_7
                && protocol >= LegacyProtocolVersion.B1_1 ? new OpenAir() : null;
        final ContainerBlocks containers = new ContainerBlocks();
        final WatchedBlocks switches = new WatchedBlocks(Protocola1_1_0_1_1_2_1Toa1_0_17_1_0_17_4.SWITCHES);
        final boolean allMobs = protocol <= LegacyProtocolVersion.A1_0_16;
        if (protocol <= LegacyProtocolVersion.R1_6_1) {
            steps.add(new Protocolr1_6_2Tor1_6_1());
        }
        if (protocol <= LegacyProtocolVersion.R1_5_2) {
            steps.add(new Protocolr1_6_1Tor1_5_2(protocol <= LegacyProtocolVersion.R1_2_3));
        }
        if (protocol <= LegacyProtocolVersion.R1_4_7) {
            steps.add(new Protocolr1_5_2Tor1_4_6_7());
        }
        if (protocol <= LegacyProtocolVersion.R1_4_5) {
            steps.add(new Protocolr1_4_6_7Tor1_4_4_5());
        }
        if (protocol <= LegacyProtocolVersion.R1_4_2) {
            steps.add(new Protocolr1_4_4_5Tor1_4_2());
        }
        if (protocol <= LegacyProtocolVersion.R1_3_2) {
            steps.add(new Protocolr1_4_2Tor1_3_1_2());
        }
        if (protocol <= LegacyProtocolVersion.R1_2_5) {
            steps.add(new Protocolr1_3_1_2Tor1_2_4_5());
        }
        if (protocol <= LegacyProtocolVersion.R1_2_3) {
            steps.add(new Protocolr1_2_4_5Tor1_2_1_3(air != null));
        }
        if (protocol <= LegacyProtocolVersion.R1_1) {
            steps.add(new Protocolr1_2_1_3Tor1_1(chunkCompressionLevel, protocol <= LegacyProtocolVersion.B1_8,
                    protocol <= LegacyProtocolVersion.A1_2_1 ? BlockWatcher.both(containers, switches)
                            : protocol <= LegacyProtocolVersion.A1_2_6 ? containers : air));
        }
        if (protocol <= LegacyProtocolVersion.R1_0) {
            steps.add(new Protocolr1_1Tor1_0_0_1());
        }
        if (protocol <= LegacyProtocolVersion.B1_8) {
            steps.add(new Protocolr1_0_0_1Tob1_8_0_1());
        }
        if (protocol <= LegacyProtocolVersion.B1_7) {
            steps.add(new Protocolb1_8_0_1Tob1_7_0_3());
        }
        if (air != null) {
            steps.add(new GlassFloor(air, glassBlockFlight));
        }
        if (protocol <= LegacyProtocolVersion.B1_6) {
            steps.add(new Protocolb1_7_0_3Tob1_6_0_6());
        }
        if (protocol <= LegacyProtocolVersion.B1_5) {
            steps.add(new Protocolb1_6_0_6Tob1_5_0_2());
        }
        if (protocol <= LegacyProtocolVersion.B1_4) {
            steps.add(new Protocolb1_5_0_2Tob1_4_0_1());
        }
        if (protocol <= LegacyProtocolVersion.B1_3) {
            steps.add(new Protocolb1_4_0_1Tob1_3_0_1());
        }
        if (protocol <= LegacyProtocolVersion.B1_2) {
            steps.add(new Protocolb1_3_0_1Tob1_2_0_2());
        }
        if (protocol <= LegacyProtocolVersion.B1_1) {
            steps.add(new Protocolb1_2_0_2Tob1_1_2());
        }
        if (protocol <= LegacyProtocolVersion.A1_2_6) {
            steps.add(new Protocolb1_0_1_1_1Toa1_2_3_5_1_2_6(containers, protocol >= LegacyProtocolVersion.A1_2_3));
        }
        if (protocol <= LegacyProtocolVersion.A1_2_3) {
            steps.add(new Protocola1_2_3_5_1_2_6Toa1_2_3_1_2_3_4());
        }
        if (protocol <= LegacyProtocolVersion.A1_2_2) {
            steps.add(new Protocola1_2_3_1_2_3_4Toa1_2_2());
        }
        if (protocol <= LegacyProtocolVersion.A1_2_1) {
            steps.add(new Protocola1_2_2Toa1_2_0_1_2_1_1(allMobs, containers, switches));
        }
        if (protocol <= LegacyProtocolVersion.A1_1) {
            steps.add(new Protocola1_2_0_1_2_1_1Toa1_1_0_1_1_2_1(allMobs));
        }
        if (protocol <= LegacyProtocolVersion.A1_0_17) {
            steps.add(new Protocola1_1_0_1_1_2_1Toa1_0_17_1_0_17_4(containers, switches));
        }
        if (protocol <= LegacyProtocolVersion.A1_0_16) {
            steps.add(new Protocola1_0_17_1_0_17_4Toa1_0_16_2());
        }
        if (protocol <= LegacyProtocolVersion.A1_2_3) {
            steps.add(new StartPosition()); // the last one, as the others must not hear of it
        }
        return steps.toArray(LegacyStep[]::new);
    }

    private final LegacyStep[] steps;
    private final Failure failure;
    private final LegacyPacketBuffer[] down;
    private final LegacyPacketBuffer[] up;
    private final LegacyPacketBuffer answers;

    StepChain(LegacyStep[] steps, ByteBufAllocator alloc, Failure failure) {
        this.steps = steps;
        this.failure = failure;
        this.down = new LegacyPacketBuffer[steps.length];
        this.up = new LegacyPacketBuffer[Math.max(1, steps.length)];
        this.answers = new LegacyPacketBuffer(alloc.heapBuffer(64));
        for (int i = 0; i < down.length; i++) {
            down[i] = new LegacyPacketBuffer(alloc.heapBuffer(INITIAL_CAPACITY));
        }
        for (int i = 0; i < up.length; i++) {
            up[i] = new LegacyPacketBuffer(alloc.heapBuffer(64));
        }
    }

    LegacyPacketBuffer clientboundInput(LegacyPacketBuffer out) {
        if (steps.length == 0) {
            return out;
        }
        down[0].clear();
        return down[0];
    }

    void clientbound(LegacyPacketBuffer out) {
        clientbound(0, out);
        for (LegacyPacketBuffer stage : down) {
            trim(stage);
        }
    }

    private void clientbound(int first, LegacyPacketBuffer out) {
        for (int s = first; s < steps.length; s++) {
            final LegacyPacketBuffer in = down[s];
            final LegacyPacketBuffer next = s + 1 < steps.length ? down[s + 1] : out;
            if (next != out) {
                next.clear();
            }
            for (int i = 0; i < in.size(); i++) {
                run(true, steps[s], in.packet(i), next);
            }
        }
    }

    LegacyPacketBuffer answers() {
        answers.clear();
        for (int s = 0; s < steps.length; s++) {
            final LegacyPacketBuffer next = s + 1 < steps.length ? down[s + 1] : answers;
            if (next != answers) {
                next.clear();
            }
            steps[s].answer(next);
            if (next != answers && next.size() > 0) {
                clientbound(s + 1, answers);
            }
        }
        return answers;
    }

    LegacyPacketBuffer serverbound(ByteBuf packet) {
        final int last = steps.length - 1;
        up[Math.max(0, last)].clear();
        if (last < 0) {
            up[0].add(packet);
            return up[0];
        }
        run(false, steps[last], packet, up[last]);
        for (int s = last - 1; s >= 0; s--) {
            up[s].clear();
            for (int i = 0; i < up[s + 1].size(); i++) {
                run(false, steps[s], up[s + 1].packet(i), up[s]);
            }
        }
        return up[0];
    }

    LegacyPacketBuffer idle() {
        up[0].clear();
        for (int s = steps.length - 1; s >= 0; s--) {
            up[s].clear();
            for (int i = 0; s + 1 < steps.length && i < up[s + 1].size(); i++) {
                run(false, steps[s], up[s + 1].packet(i), up[s]);
            }
            steps[s].idle(up[s]);
        }
        return up[0];
    }

    private void run(boolean clientbound, LegacyStep step, ByteBuf packet, LegacyPacketBuffer out) {
        final int mark = out.buf().writerIndex();
        final int id = packet.getUnsignedByte(packet.readerIndex());
        try {
            if (clientbound) {
                step.clientbound(packet, out);
            } else {
                step.serverbound(packet, out);
            }
        } catch (RuntimeException e) {
            out.truncate(mark);
            failure.failed(clientbound, step, id, e);
        }
    }

    private static void trim(LegacyPacketBuffer stage) {
        if (stage.buf().capacity() > TRIM_CAPACITY) {
            stage.clear();
            stage.buf().capacity(INITIAL_CAPACITY);
        }
    }

    void release() {
        for (LegacyStep step : steps) {
            step.release();
        }
        for (LegacyPacketBuffer stage : down) {
            stage.buf().release();
        }
        for (LegacyPacketBuffer stage : up) {
            stage.buf().release();
        }
        answers.buf().release();
    }
}
