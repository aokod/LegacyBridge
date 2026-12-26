package org.aokod.legacybridge.velocity;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import io.netty.util.Attribute;
import io.netty.util.AttributeKey;
import io.netty.util.concurrent.Future;
import java.net.SocketAddress;
import java.util.concurrent.TimeUnit;
import org.aokod.legacybridge.protocol.LegacyProtocolVersion;
import org.aokod.legacybridge.protocol.LegacySession;
import org.aokod.legacybridge.protocol.crypto.ServerKeys;
import org.slf4j.Logger;

public final class LegacyConnectionHandler extends ChannelDuplexHandler implements LegacySession.Host {

    public static final String NAME = "legacybridge-detect";
    public static final AttributeKey<Integer> LEGACY_PROTOCOL = AttributeKey.valueOf("legacybridge:protocol");
    private static final AttributeKey<Integer> FORMER_LEGACY_PROTOCOL = AttributeKey.valueOf("vialegacy:protocol");
    static final AttributeKey<Integer> PING_PROTOCOL = AttributeKey.valueOf("legacybridge:ping-protocol");
    static final String VELOCITY_LEGACY_PING_DECODER = "legacy-ping-decoder";

    private final ServerKeys keys;
    private final LegacySession.Settings settings;
    private final Logger logger;
    private ChannelHandlerContext ctx;
    private LegacySession session;
    private Future<?> idle;

    public LegacyConnectionHandler(ServerKeys keys, LegacySession.Settings settings, Logger logger) {
        this.keys = keys;
        this.settings = settings;
        this.logger = logger;
    }

    @Override
    public void handlerAdded(ChannelHandlerContext ctx) {
        this.ctx = ctx;
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) {
        if (!(msg instanceof ByteBuf buf)) {
            ctx.fireChannelRead(msg); // e.g. an HAProxyMessage
            return;
        }
        if (session != null) {
            session.onClientBytes(buf);
            return;
        }
        if (!buf.isReadable()) {
            buf.release();
            return;
        }
        if (!isLogin(buf.getUnsignedByte(buf.readerIndex()))) {
            final int pingProtocol = pingProtocol(buf);
            if (pingProtocol >= 0) {
                ctx.channel().attr(PING_PROTOCOL).set(pingProtocol);
            }
            ctx.pipeline().remove(this);
            ctx.fireChannelRead(buf);
            return;
        }
        if (ctx.pipeline().get(VELOCITY_LEGACY_PING_DECODER) != null) {
            ctx.pipeline().remove(VELOCITY_LEGACY_PING_DECODER);
        }
        session = new LegacySession(this, ctx.alloc(), keys, settings, logger, describe(ctx.channel().remoteAddress()));
        session.onClientBytes(buf);
    }

    private static boolean isLogin(int first) {
        return first == 0x02 || first == 0x01;
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) {
        if (session == null || !(msg instanceof ByteBuf buf)) {
            ctx.write(msg, promise);
            return;
        }
        final ByteBuf out;
        try {
            out = session.onProxyBytes(buf);
        } catch (Throwable t) {
            promise.tryFailure(t);
            return;
        }
        if (out.isReadable()) {
            ctx.write(out, promise);
        } else {
            out.release();
            ctx.write(Unpooled.EMPTY_BUFFER, promise);
        }
    }

    @Override
    public void handlerRemoved(ChannelHandlerContext ctx) {
        release();
    }

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        release();
        super.channelInactive(ctx);
    }

    private void release() {
        if (idle != null) {
            idle.cancel(false);
            idle = null;
        }
        if (session != null) {
            session.release();
        }
    }

    // LegacySession.Host

    @Override
    public void sendToClient(ByteBuf data) {
        ctx.writeAndFlush(data);
    }

    @Override
    public void forwardToProxy(ByteBuf frames) {
        final Attribute<Integer> legacy = ctx.channel().attr(LEGACY_PROTOCOL);
        if (legacy.get() == null) { // the first frames are the handshake and login start
            legacy.set(session.protocol());
            ctx.channel().attr(FORMER_LEGACY_PROTOCOL).set(session.protocol());
            if (session.canFallSilent()) {
                idle = ctx.executor().scheduleAtFixedRate(session::idle, 1, 1, TimeUnit.SECONDS);
            }
        }
        ctx.fireChannelRead(frames);
    }

    @Override
    public void close() {
        ctx.executor().execute(() -> ctx.writeAndFlush(Unpooled.EMPTY_BUFFER).addListener(ChannelFutureListener.CLOSE));
    }

    private static final int PING_PROTOCOL_OFFSET = 3 + 2 + 2 * 11 + 2;

    static int pingProtocol(ByteBuf buf) {
        final int start = buf.readerIndex();
        if (buf.readableBytes() == 2 && buf.getUnsignedByte(start) == 0xFE && buf.getUnsignedByte(start + 1) == 0x01) {
            return LegacyProtocolVersion.R1_5_2;
        }
        if (buf.readableBytes() <= PING_PROTOCOL_OFFSET
                || buf.getUnsignedByte(start) != 0xFE
                || buf.getUnsignedByte(start + 1) != 0x01
                || buf.getUnsignedByte(start + 2) != 0xFA
                || buf.getShort(start + 3) != 11) {
            return -1;
        }
        for (int i = 0; i < 11; i++) {
            if (buf.getChar(start + 5 + 2 * i) != "MC|PingHost".charAt(i)) {
                return -1;
            }
        }
        return buf.getUnsignedByte(start + PING_PROTOCOL_OFFSET);
    }

    LegacySession session() {
        return session;
    }

    private static String describe(SocketAddress address) {
        return address == null ? "unknown address" : address.toString();
    }
}
