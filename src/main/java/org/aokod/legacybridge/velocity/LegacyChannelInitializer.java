package org.aokod.legacybridge.velocity;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.function.Supplier;

public final class LegacyChannelInitializer extends ChannelInitializer<Channel> {

    private static final String HAPROXY_DECODER = "io.netty.handler.codec.haproxy.HAProxyMessageDecoder";
    private static final Method INIT_CHANNEL;

    static {
        try {
            INIT_CHANNEL = ChannelInitializer.class.getDeclaredMethod("initChannel", Channel.class);
            INIT_CHANNEL.setAccessible(true);
        } catch (NoSuchMethodException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final ChannelInitializer<Channel> original;
    private final Supplier<? extends ChannelHandler> handlerFactory;

    public LegacyChannelInitializer(ChannelInitializer<Channel> original, Supplier<? extends ChannelHandler> handlerFactory) {
        this.original = original;
        this.handlerFactory = handlerFactory;
    }

    public ChannelInitializer<Channel> original() {
        return original;
    }

    @Override
    protected void initChannel(Channel channel) throws Exception {
        try {
            INIT_CHANNEL.invoke(original, channel);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw e;
        }
        install(channel.pipeline(), handlerFactory.get());
    }

    static void install(ChannelPipeline pipeline, ChannelHandler handler) {
        final String haproxy = findByClassName(pipeline, HAPROXY_DECODER);
        if (haproxy != null) {
            pipeline.addAfter(haproxy, LegacyConnectionHandler.NAME, handler);
        } else {
            pipeline.addFirst(LegacyConnectionHandler.NAME, handler);
        }
    }

    private static String findByClassName(ChannelPipeline pipeline, String className) {
        for (Map.Entry<String, ChannelHandler> entry : pipeline) {
            if (entry.getValue().getClass().getName().equals(className)) {
                return entry.getKey();
            }
        }
        return null;
    }
}
