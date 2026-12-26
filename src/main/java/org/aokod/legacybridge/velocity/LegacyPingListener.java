package org.aokod.legacybridge.velocity;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyPingEvent;
import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.proxy.InboundConnection;
import com.velocitypowered.api.proxy.server.ServerPing;
import io.netty.channel.Channel;
import java.lang.reflect.Method;
import java.util.function.ToIntFunction;
import org.aokod.legacybridge.protocol.LegacyProtocolVersion;
import org.slf4j.Logger;

public final class LegacyPingListener {

    private final int protocol;
    private final ToIntFunction<InboundConnection> clientProtocol;

    /** @param protocol the protocol to report, or -1 to leave Velocity's answer alone */
    public LegacyPingListener(int protocol, Logger logger) {
        this(protocol, new ChannelPingProtocol(logger));
    }

    LegacyPingListener(int protocol, ToIntFunction<InboundConnection> clientProtocol) {
        this.protocol = protocol;
        this.clientProtocol = clientProtocol;
    }

    @Subscribe(priority = -100)
    public void onProxyPing(ProxyPingEvent event) {
        if (protocol < 0 || event.getConnection().getProtocolVersion() != ProtocolVersion.LEGACY) {
            return;
        }
        final int client = clientProtocol.applyAsInt(event.getConnection());
        final int reported = client >= LegacyProtocolVersion.R1_5_2 && LegacyProtocolVersion.isSupported(client) ? client : protocol;
        final ServerPing ping = event.getPing();
        event.setPing(ping.asBuilder()
                .version(new ServerPing.Version(reported, ping.getVersion().getName()))
                .build());
    }

    private static final class ChannelPingProtocol implements ToIntFunction<InboundConnection> {

        private static final String INBOUND_CONNECTION = "com.velocitypowered.proxy.connection.util.VelocityInboundConnection";

        private final Logger logger;
        private volatile Method getConnection;
        private volatile boolean failed;

        ChannelPingProtocol(Logger logger) {
            this.logger = logger;
        }

        @Override
        public int applyAsInt(InboundConnection connection) {
            if (failed) {
                return -1;
            }
            try {
                Method method = getConnection;
                if (method == null) {
                    method = Class.forName(INBOUND_CONNECTION, false, connection.getClass().getClassLoader())
                            .getMethod("getConnection");
                    getConnection = method;
                }
                final Object minecraftConnection = method.invoke(connection);
                final Object channel = minecraftConnection.getClass().getMethod("getChannel").invoke(minecraftConnection);
                final Integer value = ((Channel) channel).attr(LegacyConnectionHandler.PING_PROTOCOL).get();
                return value == null ? -1 : value;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                failed = true; // the same on every ping: report the configured protocol from now on
                logger.warn("Cannot read the client's protocol from legacy pings on this Velocity build; "
                        + "every legacy ping will report the configured protocol", e);
                return -1;
            }
        }
    }
}
