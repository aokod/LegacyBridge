# LegacyBridge
A Velocity plugin that allows even older clients to connect to newer versions of Minecraft servers.  Requires [ViaVersion](https://github.com/ViaVersion/ViaVersion), [ViaBackwards](https://github.com/ViaVersion/ViaBackwards) and [ViaRewind](https://github.com/ViaVersion/ViaRewind) to be installed.

This is not to be confused with the other project [ViaLegacy](https://github.com/ViaVersion/ViaLegacy), which is not a plugin and instead a library of protocol translators designed to add support for more *server* versions.

This plugin uses ViaLegacy as reference for some protocol translations.  Credit goes to their team for extensive research of legacy protocol versions making this possible.

## The problem
[ViaProxy](https://github.com/ViaVersion/ViaProxy) already uses ViaLegacy translations to extend support down to pre-Netty client versions, such as 1.6.4 and older.  However, the proxy must face outward connections directly in order for this support to have any effect, because Velocity itself cannot translate from the older protocol.  ViaProxy is an untenable standalone replacement for Velocity, and "sandwiching" two proxies is not ideal, especially for outward servers that are already answering to custom protocols.

Instead of a separate proxy, we can use a plugin to wrap Velocity's server channel initializer.  This allows for us to answer to protocols that Velocity would otherwise not know what to do with.

## Supported client versions
- [X] Release (1.6.4 - 1.0)
- [ ] Beta (b1.8.1 - b1.0)
- [ ] Alpha (a1.2.6 - a1.0.15)
- [ ] Classic (c0.30 including CPE - c0.0.15)

And hopefully many more!  We can even support old snapshots, in theory.

## How it works
In Minecraft 1.7.2, Mojang overhauled the game's multiplayer networking with the Netty library.  As such, the "pre-Netty protocol" used in versions 1.6.4 and earlier is completely incompatible with the protocol used in "modern" versions of the game.  The ViaVersion plugin hooks directly into the Netty pipeline and cannot translate the older protocol because of how server softwares, such as Paper and Velocity, already handle the task of TCP stream splitting.

This plugin "injects" into the Velocity proxy bind address (e.g. `0.0.0.0:25565`) in a similar fashion to [EaglercraftXServer](https://github.com/lax1dude/eaglerxserver), and answers the pre-Netty protocol on Velocity's own port.

By doing this, the plugin may actively distinguish between protocols and present legacy players to Velocity as client version 1.7.10 (protocol 5).  From there, forwards protocol translation is handled by Via* plugins.

## Comments
1. Client versions 1.1 and older can't be routed by hostname, so whichever address they type, they all go to the same server.  The plugin reports their address as `localhost` by default, but you can change this value per `default-host` in config.
