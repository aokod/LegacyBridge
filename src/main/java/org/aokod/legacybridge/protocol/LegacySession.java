package org.aokod.legacybridge.protocol;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import java.security.MessageDigest;
import java.util.BitSet;
import javax.crypto.Cipher;
import org.aokod.legacybridge.protocol.b1_8_0_1tob1_7_0_3.Protocolb1_8_0_1Tob1_7_0_3;
import org.aokod.legacybridge.protocol.crypto.LegacyCrypto;
import org.aokod.legacybridge.protocol.crypto.ServerKeys;
import org.aokod.legacybridge.protocol.flight.Takeoff;
import org.aokod.legacybridge.protocol.io.LegacyPacketBuffer;
import org.aokod.legacybridge.protocol.io.LegacyTypes;
import org.aokod.legacybridge.protocol.io.ModernTypes;
import org.aokod.legacybridge.protocol.io.PreNettyFrameDecoder;
import org.aokod.legacybridge.protocol.r1_7_6_10tor1_6_4.ClientboundTranslator1_6_4;
import org.aokod.legacybridge.protocol.r1_7_6_10tor1_6_4.ServerboundTranslator1_6_4;
import org.aokod.legacybridge.protocol.text.LegacyText;
import org.slf4j.Logger;

public final class LegacySession {

    public enum State {
        HANDSHAKE,
        OLD_LOGIN,
        ENCRYPTION,
        AWAIT_SPAWN,
        PROXY_LOGIN,
        PLAY,
        CLOSED
    }

    public interface Host {
        void sendToClient(ByteBuf data);

        void forwardToProxy(ByteBuf frames);

        void close();
    }

    public record Settings(String unsupportedVersionMessage, String defaultHost, int chunkCompressionLevel,
                           Takeoff glassBlockFlight, boolean debug) {
    }

    private static final int MAX_PENDING_CLIENT_BYTES = 1 << 20;
    private static final int MAX_FRAME_LENGTH = (1 << 21) - 1;
    private static final int DEFAULT_PORT = 25565;
    private static final String PROTOCOL_ERROR_MESSAGE = "§cConnection error (legacy protocol). Please reconnect.";
    /** {@code %s}: the client's version. */
    private static final String ONLINE_MODE_MESSAGE =
            "§cThis server wants to verify your account with Mojang, which Minecraft %s cannot do.";

    private final Host host;
    private final ByteBufAllocator alloc;
    private final ServerKeys keys;
    private final Settings settings;
    private final Logger logger;
    private final String connection;

    private State state = State.HANDSHAKE;
    private ByteBuf inbound;
    private ByteBuf pendingOutbound;
    private ByteBuf scratch;
    private Cipher decrypt;
    private Cipher encrypt;
    private byte[] verifyToken;
    private ClientboundTranslator1_6_4 clientbound;
    private StepChain steps;
    private Beta1_2Probe probe;
    private ByteBuf held;
    private final BitSet warnedPacketIds = new BitSet();

    private int protocol = LegacyProtocolVersion.UNKNOWN;
    private boolean utf;
    private boolean heard;
    private String username;
    private String hostname;
    private int port;

    public LegacySession(Host host, ByteBufAllocator alloc, ServerKeys keys, Settings settings, Logger logger,
                         String connection) {
        this.host = host;
        this.alloc = alloc;
        this.keys = keys;
        this.settings = settings;
        this.logger = logger;
        this.connection = connection;
    }

    public State state() {
        return state;
    }

    public int protocol() {
        return protocol;
    }

    public String username() {
        return username;
    }

    // ---------------------------------------------------------------------------------------------

    /** Handles bytes read from the client's socket. Releases {@code in}. */
    public void onClientBytes(ByteBuf in) {
        try {
            if (state == State.CLOSED) {
                return;
            }
            heard = true;
            if (inbound == null) {
                inbound = alloc.heapBuffer(Math.max(256, in.readableBytes()));
            }
            final int start = inbound.writerIndex();
            final int length = in.readableBytes();
            inbound.writeBytes(in);
            if (decrypt != null) {
                LegacyCrypto.processInPlace(decrypt, inbound, start, length);
            }
            processInbound();
        } catch (RuntimeException e) {
            protocolError("from the client", e);
        } finally {
            in.release();
        }
    }

    private void processInbound() {
        ByteBuf forward = null;
        try {
            while (state != State.CLOSED && inbound.isReadable()) {
                final int length = PreNettyFrameDecoder.measure(inbound, protocol);
                if (length < 0) {
                    if (inbound.readableBytes() > MAX_PENDING_CLIENT_BYTES) {
                        throw new LegacyProtocolException("Incomplete packet longer than " + MAX_PENDING_CLIENT_BYTES);
                    }
                    break;
                }
                final ByteBuf packet = inbound.readSlice(length);
                if (state == State.PLAY) {
                    if (forward == null) {
                        forward = alloc.buffer();
                    }
                    playPacket(packet, forward);
                } else {
                    loginPacket(packet);
                }
            }
        } finally {
            if (forward != null) {
                if (forward.isReadable() && state != State.CLOSED) {
                    host.forwardToProxy(forward);
                } else {
                    forward.release();
                }
            }
            if (inbound != null) {
                if (!inbound.isReadable()) {
                    inbound.clear();
                } else if (inbound.readerIndex() > 8192) {
                    inbound.discardReadBytes();
                }
            }
        }
    }

    private static boolean isOldHandshake(ByteBuf afterId) {
        return afterId.getUnsignedByte(afterId.readerIndex()) == 0x00;
    }

    private String readString(ByteBuf packet, int maxLength) {
        if (!utf) {
            return LegacyTypes.readString(packet, maxLength);
        }
        final String s = LegacyTypes.readUtf(packet);
        if (s.length() > maxLength) {
            throw new LegacyProtocolException("String length " + s.length() + " exceeds " + maxLength);
        }
        return s;
    }

    private void loginPacket(ByteBuf packet) {
        final int id = packet.readUnsignedByte();
        if (id == 0xFF) {
            debug("{} disconnected during login", connection);
            closeQuietly();
            return;
        }
        switch (state) {
            case HANDSHAKE -> {
                if (id == 0x01) {
                    loginWithoutHandshake(packet);
                    return;
                }
                expect(id, 0x02);
                if (isOldHandshake(packet)) {
                    oldHandshake(packet);
                } else {
                    handshake(packet);
                }
            }
            case OLD_LOGIN -> {
                expect(id, 0x01);
                oldLogin(packet);
            }
            case ENCRYPTION -> {
                expect(id, 0xFC);
                encryptionResponse(packet);
            }
            case AWAIT_SPAWN -> {
                if (id == 0xCD && packet.readByte() == 0) {
                    startProxyLogin();
                }
            }
            default -> debug("{} sent 0x{} before joining; ignored", connection, Integer.toHexString(id));
        }
    }

    private void expect(int id, int expected) {
        if (id != expected) {
            throw new LegacyProtocolException(String.format("Expected packet 0x%02X in %s, got 0x%02X",
                    expected, state, id));
        }
    }

    private void handshake(ByteBuf packet) {
        protocol = packet.readUnsignedByte();
        username = LegacyTypes.readString(packet, 16);
        hostname = LegacyTypes.readString(packet, 255);
        port = packet.readInt();
        debug("{} handshake: protocol {}, user {}, host {}:{}", connection, protocol, username, hostname, port);
        if (!LegacyProtocolVersion.isSupported(protocol)) {
            refuse(LegacyProtocolVersion.name(protocol));
            return;
        }
        verifyToken = LegacyCrypto.newVerifyToken();
        final ByteBuf out = alloc.heapBuffer();
        out.writeByte(0xFD);
        LegacyTypes.writeString(out, "-", 20); // "-": offline mode, the client skips the session server
        LegacyTypes.writeByteArray(out, keys.encodedPublicKey());
        LegacyTypes.writeByteArray(out, verifyToken);
        state = State.ENCRYPTION;
        send(out);
    }

    private void refuse(String version) {
        logger.info("Refused {} ({}): Minecraft {} is not supported", username == null ? "a player" : username, connection, version);
        kick(unsupportedVersionMessage(version));
    }

    private void oldHandshake(ByteBuf packet) {
        utf = packet.readableBytes() < 2 + packet.getUnsignedShort(packet.readerIndex()) * 2;
        final String text = readString(packet, 16 + 1 + 255 + 6);
        final int nameEnd = text.indexOf(';');
        username = nameEnd < 0 ? text : text.substring(0, nameEnd);
        hostname = settings.defaultHost();
        port = DEFAULT_PORT;
        if (nameEnd >= 0) {
            final String address = text.substring(nameEnd + 1);
            final int colon = address.lastIndexOf(':');
            if (colon > 0) {
                hostname = address.substring(0, colon);
                try {
                    port = Integer.parseInt(address.substring(colon + 1)) & 0xFFFF;
                } catch (NumberFormatException e) {
                    debug("{}: unreadable port in handshake {}", connection, text);
                }
            }
        }
        debug("{} handshake of 1.2.5 or older: user {}, host {}:{}", connection, username, hostname, port);
        final ByteBuf out = alloc.heapBuffer();
        out.writeByte(0x02);
        final String serverId = "-"; // offline mode: the client skips the session server
        if (utf) {
            LegacyTypes.writeUtf(out, serverId);
        } else {
            LegacyTypes.writeString(out, serverId, 20);
        }
        state = State.OLD_LOGIN;
        send(out);
    }

    private void oldLogin(ByteBuf packet) {
        final int number = packet.readInt();
        protocol = LegacyProtocolVersion.ofLogin(number, utf);
        if (protocol == LegacyProtocolVersion.UNKNOWN) {
            refuse(utf ? "Alpha" : LegacyProtocolVersion.name(number));
            return;
        }
        final String name = readString(packet, 16);
        if (username == null) {
            username = name;
        } else if (!name.equals(username)) {
            throw new LegacyProtocolException("Login as " + name + " after a handshake as " + username);
        }
        startProxyLogin();
    }

    private void loginWithoutHandshake(ByteBuf packet) {
        utf = true;
        hostname = settings.defaultHost();
        port = DEFAULT_PORT;
        oldLogin(packet);
    }

    private void encryptionResponse(ByteBuf packet) {
        final byte[] secret = LegacyCrypto.rsaDecrypt(keys.privateKey(), LegacyTypes.readByteArray(packet, 256));
        final byte[] token = LegacyCrypto.rsaDecrypt(keys.privateKey(), LegacyTypes.readByteArray(packet, 256));
        if (!MessageDigest.isEqual(token, verifyToken)) {
            throw new LegacyProtocolException("Verify token mismatch");
        }
        if (secret.length != LegacyCrypto.SHARED_SECRET_LENGTH) {
            throw new LegacyProtocolException("Shared secret of " + secret.length + " bytes");
        }
        final ByteBuf out = alloc.heapBuffer(5);
        out.writeByte(0xFC);
        out.writeShort(0);
        out.writeShort(0);
        send(out);
        encrypt = LegacyCrypto.aesCfb8(Cipher.ENCRYPT_MODE, secret);
        decrypt = LegacyCrypto.aesCfb8(Cipher.DECRYPT_MODE, secret);
        LegacyCrypto.processInPlace(decrypt, inbound, inbound.readerIndex(), inbound.readableBytes());
        state = State.AWAIT_SPAWN;
    }

    private void startProxyLogin() {
        newTranslators();
        if (protocol == LegacyProtocolVersion.B1_2) {
            probe = new Beta1_2Probe();
        }
        final ByteBuf frames = alloc.buffer();
        final ByteBuf body = alloc.buffer();
        try {
            ModernTypes.writeVarInt(body, 0x00); // handshake
            ModernTypes.writeVarInt(body, LegacyProtocolVersion.MODERN);
            ModernTypes.writeString(body, hostname);
            body.writeShort(port);
            ModernTypes.writeVarInt(body, 2); // next state: login
            appendFrame(frames, body);
            body.clear();
            ModernTypes.writeVarInt(body, 0x00); // login start
            ModernTypes.writeString(body, username);
            appendFrame(frames, body);
        } catch (RuntimeException e) {
            frames.release();
            throw e;
        } finally {
            body.release();
        }
        debug("{} ready; logging {} in to the proxy as {}", connection, username, LegacyProtocolVersion.MODERN_NAME);
        state = State.PROXY_LOGIN;
        host.forwardToProxy(frames);
    }

    private void newTranslators() {
        releaseTranslators();
        clientbound = new ClientboundTranslator1_6_4(protocol, settings.chunkCompressionLevel());
        steps = new StepChain(StepChain.stepsFor(protocol, settings.chunkCompressionLevel(), settings.glassBlockFlight()),
                alloc, this::stepFailed);
    }

    private void releaseTranslators() {
        if (clientbound != null) {
            clientbound.release();
            clientbound = null;
        }
        if (steps != null) {
            steps.release();
            steps = null;
        }
    }

    private void playPacket(ByteBuf packet, ByteBuf forward) {
        if (probe != null && probe.isSent()) {
            final Beta1_2Probe.Answer answer = probe.read(packet);
            if (answer != Beta1_2Probe.Answer.NONE) {
                probeAnswered(answer);
                return;
            }
        }
        toProxy(steps.serverbound(packet), forward);
    }

    private void toProxy(LegacyPacketBuffer packets, ByteBuf forward) {
        for (int i = 0; i < packets.size() && state != State.CLOSED; i++) {
            serverboundPacket(packets.packet(i), forward);
        }
        if (state == State.CLOSED) {
            return;
        }
        final LegacyPacketBuffer answers = steps.answers();
        if (answers.size() > 0) {
            send(alloc.heapBuffer(answers.buf().readableBytes()).writeBytes(answers.buf()));
        }
    }

    public boolean canFallSilent() {
        return protocol <= LegacyProtocolVersion.A1_0_17;
    }

    public void idle() {
        if (state != State.PLAY || heard) {
            heard = false;
            return;
        }
        final ByteBuf forward = alloc.buffer();
        try {
            toProxy(steps.idle(), forward);
        } catch (RuntimeException e) {
            forward.clear();
            protocolError("for the silent client", e);
        }
        if (forward.isReadable() && state != State.CLOSED) {
            host.forwardToProxy(forward);
        } else {
            forward.release();
        }
    }

    private void probeAnswered(Beta1_2Probe.Answer answer) {
        switch (answer) {
            case B1_2 -> {
                joined(LegacyProtocolVersion.name(protocol));
                sendHeld(false);
            }
            case B1_1_02 -> {
                joined(LegacyProtocolVersion.B1_1_02_NAME);
                protocol = LegacyProtocolVersion.B1_1; // the same packets
                newTranslators();
                sendHeld(true);
            }
            default -> {
            }
        }
    }

    private void sendHeld(boolean newTranslators) {
        probe = null;
        final ByteBuf frames = held;
        held = null;
        final ByteBuf out = alloc.heapBuffer(frames.readableBytes());
        try {
            final LegacyPacketBuffer packets = new LegacyPacketBuffer(out);
            final ByteBuf joinGame = frames.readSlice(readLengthPrefix(frames));
            if (newTranslators) {
                proxyFrame(joinGame, packets);
                packets.clear();
            }
            readFrames(frames, packets);
        } catch (RuntimeException e) {
            out.release();
            throw e;
        } finally {
            frames.release();
        }
        send(out);
    }

    private void serverboundPacket(ByteBuf packet, ByteBuf forward) {
        if (scratch == null) {
            scratch = alloc.heapBuffer(256);
        }
        scratch.clear();
        final int id = packet.getUnsignedByte(packet.readerIndex());
        final ServerboundTranslator1_6_4.Result result;
        try {
            result = ServerboundTranslator1_6_4.translate(packet, scratch);
        } catch (RuntimeException e) {
            debug("{}: dropped malformed serverbound packet 0x{}: {}", connection, Integer.toHexString(id), e.toString());
            return;
        }
        switch (result) {
            case TRANSLATED -> appendFrame(forward, scratch);
            case DISCONNECT -> {
                debug("{} quit", connection);
                closeQuietly();
            }
            case DROPPED -> {
            }
        }
    }

    private static void appendFrame(ByteBuf frames, ByteBuf body) {
        ModernTypes.writeVarInt(frames, body.readableBytes());
        frames.writeBytes(body, body.readerIndex(), body.readableBytes());
    }

    // ---------------------------------------------------------------------------------------------

    /**
     * Translates bytes the proxy wrote to this connection. Releases {@code in}.
     */
    public ByteBuf onProxyBytes(ByteBuf in) {
        final ByteBuf out = alloc.heapBuffer();
        try {
            if (state != State.CLOSED) {
                splitFrames(in, new LegacyPacketBuffer(out));
            }
        } catch (RuntimeException e) {
            logger.warn("Could not read what the proxy sent to {} ({})", username, connection, e);
            out.clear();
            writeKick(out, PROTOCOL_ERROR_MESSAGE);
            state = State.CLOSED;
            host.close();
        } finally {
            in.release();
        }
        if (encrypt != null && out.isReadable()) {
            LegacyCrypto.processInPlace(encrypt, out);
        }
        return out;
    }

    private void splitFrames(ByteBuf in, LegacyPacketBuffer out) {
        if (pendingOutbound != null) {
            final int length = completeLengthPrefix(pendingOutbound);
            if (length >= 0 && in.readableBytes() >= length) {
                pendingOutbound.release();
                pendingOutbound = null;
                proxyFrame(in.readSlice(length), out);
            } else {
                pendingOutbound.writeBytes(in);
                readFrames(pendingOutbound, out);
                if (!pendingOutbound.isReadable()) {
                    pendingOutbound.release();
                    pendingOutbound = null;
                } else {
                    pendingOutbound.discardReadBytes();
                }
                return;
            }
        }
        readFrames(in, out);
        if (in.isReadable() && state != State.CLOSED) {
            pendingOutbound = alloc.heapBuffer(Math.max(16, in.readableBytes()));
            pendingOutbound.writeBytes(in);
        }
    }

    /** Reads every complete frame from {@code buf}, leaving a partial one unread. */
    private void readFrames(ByteBuf buf, LegacyPacketBuffer out) {
        while (buf.isReadable() && state != State.CLOSED) {
            final int start = buf.readerIndex();
            final int length = readLengthPrefix(buf);
            if (length < 0 || buf.readableBytes() < length) {
                buf.readerIndex(start);
                return;
            }
            proxyFrame(buf.readSlice(length), out);
        }
        if (state == State.CLOSED) {
            buf.skipBytes(buf.readableBytes());
        }
    }

    /** Reads a frame length, or returns -1 (having read an unspecified amount) if it is incomplete. */
    private static int readLengthPrefix(ByteBuf buf) {
        int value = 0;
        for (int i = 0; i < 3; i++) {
            if (!buf.isReadable()) {
                return -1;
            }
            final byte b = buf.readByte();
            value |= (b & 0x7F) << (i * 7);
            if ((b & 0x80) == 0) {
                if (value > MAX_FRAME_LENGTH) {
                    throw new LegacyProtocolException("Frame of " + value + " bytes");
                }
                return value;
            }
        }
        throw new LegacyProtocolException("Frame length prefix longer than 3 bytes");
    }

    /** The frame length if {@code buf} holds exactly one complete length prefix and nothing else, else -1. */
    private static int completeLengthPrefix(ByteBuf buf) {
        final int start = buf.readerIndex();
        try {
            final int length = readLengthPrefix(buf);
            return length >= 0 && !buf.isReadable() ? length : -1;
        } finally {
            buf.readerIndex(start);
        }
    }

    private void proxyFrame(ByteBuf frame, LegacyPacketBuffer out) {
        final int id = ModernTypes.readVarInt(frame);
        switch (state) {
            case PROXY_LOGIN -> proxyLoginFrame(id, frame, out);
            case PLAY -> playFrame(id, frame, out);
            default -> debug("{}: ignored proxy packet 0x{} in state {}", connection, Integer.toHexString(id), state);
        }
    }

    private void playFrame(int id, ByteBuf frame, LegacyPacketBuffer out) {
        if (probe != null && probe.isSent()) {
            if (id != 0x40) {
                hold(id, frame);
                return;
            }
            probe = null; // disconnect: the proxy closes the connection after it, and both versions can read a kick
        } else if (probe != null && id == 0x01) { // join game
            hold(id, frame.slice());
        }
        final LegacyPacketBuffer legacy = steps.clientboundInput(out);
        final int start = legacy.buf().writerIndex();
        try {
            clientbound.translate(id, frame, legacy);
        } catch (RuntimeException e) {
            legacy.truncate(start);
            if (!warnedPacketIds.get(id)) {
                warnedPacketIds.set(id);
                logger.warn("Dropped clientbound packet 0x{} for {} ({}); further failures of this packet "
                        + "are logged at debug level", Integer.toHexString(id), username, connection, e);
            } else {
                debug("{}: dropped clientbound packet 0x{}: {}", connection, Integer.toHexString(id), e.toString());
            }
        }
        steps.clientbound(out);
        if (probe != null && id == 0x01) {
            probe.send(out);
        }
        if (id == 0x40) { // disconnect; the proxy closes the connection after it
            state = State.CLOSED;
        }
    }

    private void hold(int id, ByteBuf frame) {
        if (held == null) {
            held = alloc.heapBuffer();
        }
        ModernTypes.writeVarInt(held, ModernTypes.varIntSize(id) + frame.readableBytes());
        ModernTypes.writeVarInt(held, id);
        held.writeBytes(frame);
    }

    private void proxyLoginFrame(int id, ByteBuf frame, LegacyPacketBuffer out) {
        switch (id) {
            case 0x00 -> { // disconnect
                final String reason = LegacyText.jsonToLegacy(ModernTypes.readString(frame, Short.MAX_VALUE));
                debug("{}: proxy refused the login: {}", connection, reason);
                writeKick(out.buf(), reason);
                state = State.CLOSED;
            }
            case 0x02 -> { // login success: the client is already in the 1.6.4 equivalent of play
                state = State.PLAY;
                if (probe == null) { // else once its version is known
                    joined(LegacyProtocolVersion.name(protocol));
                }
            }
            default -> {
                if (id == 0x01 && isEncryptionRequest(frame)) {
                    logger.warn("Velocity asked legacy client {} ({}) to log in with Mojang; legacy clients can only "
                            + "join in offline mode (online-mode = false, and no plugin forcing it in PreLoginEvent; "
                            + "for Limbo Handler, set mojang.offline-legacy-clients: true on the route)",
                            username, connection);
                    writeKick(out.buf(), String.format(ONLINE_MODE_MESSAGE, LegacyProtocolVersion.name(protocol)));
                    state = State.CLOSED;
                    host.close();
                    return;
                }
                logger.warn("Velocity sent legacy client {} ({}) play packet 0x{} without a login success first; "
                        + "another plugin probably dropped it", username, connection, Integer.toHexString(id));
                state = State.PLAY;
                playFrame(id, frame, out);
            }
        }
    }

    private void joined(String version) {
        logger.info("{} ({}) joined with Minecraft {}", username, connection, version);
    }

    private void stepFailed(boolean clientbound, LegacyStep step, int legacyId, RuntimeException e) {
        final String direction = clientbound ? "clientbound" : "serverbound";
        final String name = step.getClass().getSimpleName();
        final int key = 256 + (clientbound ? 0 : 256) + legacyId;
        if (!warnedPacketIds.get(key)) {
            warnedPacketIds.set(key);
            logger.warn("{} dropped {} packet 0x{} for {} ({}); further failures of this packet are logged at "
                    + "debug level", name, direction, Integer.toHexString(legacyId), username, connection, e);
        } else {
            debug("{}: {} dropped {} packet 0x{}: {}", connection, name, direction, Integer.toHexString(legacyId),
                    e.toString());
        }
    }

    private static boolean isEncryptionRequest(ByteBuf frame) {
        final ByteBuf in = frame.duplicate();
        try {
            ModernTypes.readString(in, 20); // server id
            for (int i = 0; i < 2; i++) { // public key, verify token
                if (in.readableBytes() < 2) {
                    return false;
                }
                final int length = in.readUnsignedShort();
                if (length == 0 || in.readableBytes() < length) {
                    return false;
                }
                in.skipBytes(length);
            }
            return !in.isReadable();
        } catch (RuntimeException e) {
            return false;
        }
    }

    // ---------------------------------------------------------------------------------------------

    private void send(ByteBuf data) {
        if (encrypt != null) {
            LegacyCrypto.processInPlace(encrypt, data);
        }
        host.sendToClient(data);
    }

    private void writeKick(ByteBuf out, String legacyText) {
        String text = legacyText;
        if (utf || protocol <= LegacyProtocolVersion.R1_2_3) {
            text = LegacyText.colorsOnly(text, 'f');
        }
        if (utf || protocol <= LegacyProtocolVersion.B1_7) {
            text = Protocolb1_8_0_1Tob1_7_0_3.kickReason(text);
        }
        if (utf) {
            out.writeByte(0xFF);
            LegacyTypes.writeUtf(out, text);
        } else {
            ClientboundTranslator1_6_4.writeDisconnect(out, text);
        }
    }

    public void kick(String legacyText) {
        if (state == State.CLOSED) {
            return;
        }
        final ByteBuf out = alloc.heapBuffer();
        writeKick(out, legacyText);
        state = State.CLOSED;
        send(out);
        host.close();
    }

    private void closeQuietly() {
        state = State.CLOSED;
        host.close();
    }

    private void protocolError(String direction, RuntimeException e) {
        if (state == State.CLOSED) {
            return;
        }
        if (state == State.HANDSHAKE || state == State.OLD_LOGIN) {
            debug("{}: unreadable legacy handshake: {}", connection, e.toString());
        } else {
            logger.warn("Protocol error {} {} ({}) in state {}", direction, username, connection, state, e);
        }
        kick(PROTOCOL_ERROR_MESSAGE);
    }

    private String unsupportedVersionMessage(String version) {
        return LegacyText.colorize(settings.unsupportedVersionMessage().replace("%version%", version));
    }

    private void debug(String format, Object... args) {
        if (settings.debug()) {
            logger.info("[debug] " + format, args);
        } else {
            logger.debug(format, args);
        }
    }

    public void release() {
        state = State.CLOSED;
        if (inbound != null) {
            inbound.release();
            inbound = null;
        }
        if (pendingOutbound != null) {
            pendingOutbound.release();
            pendingOutbound = null;
        }
        if (scratch != null) {
            scratch.release();
            scratch = null;
        }
        if (held != null) {
            held.release();
            held = null;
        }
        releaseTranslators();
    }
}
