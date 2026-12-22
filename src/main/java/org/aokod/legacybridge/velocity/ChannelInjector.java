package org.aokod.legacybridge.velocity;

import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.UnaryOperator;

final class ChannelInjector {

    private ChannelInjector() {
    }

    /** @return the initializer that was replaced */
    @SuppressWarnings("unchecked")
    static ChannelInitializer<Channel> inject(Object proxyServer,
                                              UnaryOperator<ChannelInitializer<Channel>> wrapper)
            throws ReflectiveOperationException {
        final Field cmField = findField(proxyServer.getClass(), "cm");
        cmField.setAccessible(true);
        final Object connectionManager = cmField.get(proxyServer);
        final Object holder = connectionManager.getClass().getMethod("getServerChannelInitializer")
                .invoke(connectionManager);
        final Method get = holder.getClass().getMethod("get");
        final Method set = holder.getClass().getMethod("set", ChannelInitializer.class);
        final ChannelInitializer<Channel> original = (ChannelInitializer<Channel>) get.invoke(holder);
        set.invoke(holder, wrapper.apply(original));
        return original;
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            try {
                return c.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // keep looking in the superclass
            }
        }
        throw new NoSuchFieldException(type.getName() + "." + name);
    }
}
