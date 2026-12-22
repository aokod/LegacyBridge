package org.aokod.legacybridge.velocity;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.Plugin;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import java.io.IOException;
import java.nio.file.Path;
import org.aokod.legacybridge.protocol.LegacySession;
import org.aokod.legacybridge.protocol.crypto.ServerKeys;
import org.slf4j.Logger;

@Plugin(
        id = "legacybridge",
        name = "LegacyBridge",
        version = BuildConstants.VERSION,
        description = "Allows client versions 1.6.4 and older to join a Velocity proxy",
        authors = {"aokod"})
public final class LegacyBridge {

    private final ProxyServer server;
    private final Logger logger;
    private final Path dataDirectory;

    @Inject
    public LegacyBridge(ProxyServer server, Logger logger, @DataDirectory Path dataDirectory) {
        this.server = server;
        this.logger = logger;
        this.dataDirectory = dataDirectory;
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        final PluginConfig config;
        try {
            config = PluginConfig.load(dataDirectory, logger);
        } catch (IOException e) {
            logger.error("Could not read {}; legacy clients will be refused by Velocity", PluginConfig.FILE_NAME, e);
            return;
        }
        final ServerKeys keys = ServerKeys.generate();
        final LegacySession.Settings settings = config.sessionSettings();
        try {
            ChannelInjector.inject(server, original -> new LegacyChannelInitializer(original,
                    () -> new LegacyConnectionHandler(keys, settings, logger)));
        } catch (ReflectiveOperationException | RuntimeException e) {
            logger.error("Could not hook into Velocity's connection setup; this Velocity version may not be supported. "
                    + "Legacy clients will be refused by Velocity", e);
            return;
        }
        if (config.legacyPingProtocol() >= 0) {
            server.getEventManager().register(this, new LegacyPingListener(config.legacyPingProtocol(), logger));
        }
        logger.info("Hooked into Velocity's listener; Minecraft Beta 1.8 - 1.6.4 clients will be "
                + "translated to 1.7.10");
    }
}
