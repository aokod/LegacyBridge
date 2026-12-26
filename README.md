# LegacyBridge
A Velocity plugin that allows *even older* client versions to connect to newer versions of Minecraft servers.

[![Code Size](https://img.shields.io/github/languages/code-size/aokod/LegacyBridge?style=plastic)]()
[![Issues](https://img.shields.io/github/issues/aokod/LegacyBridge?style=plastic)]()
[![License](https://img.shields.io/github/license/aokod/LegacyBridge?style=plastic)]()
[![Version](https://img.shields.io/github/v/release/aokod/LegacyBridge?include_prereleases&style=plastic)]()

<img width="700" alt="server_demonstration" src="https://github.com/user-attachments/assets/0171bb3c-050b-4b48-9d9e-b76525518a18" /><br>
Pictured: a vanilla Minecraft 1.0 client playing on a Paper 26.3 server.

This is not to be confused with the project [ViaLegacy](https://github.com/ViaVersion/ViaLegacy), which is not a plugin and instead a library of protocol translators designed to add support for more *server* versions.  This plugin uses ViaLegacy as reference for some protocol translations.

## The problem
[ViaProxy](https://github.com/ViaVersion/ViaProxy) already uses ViaLegacy translations to extend support down to pre-Netty client versions, such as 1.6.4 and older.  However, the proxy must face outward connections directly in order for this support to have any effect, because Velocity itself cannot translate from the older protocol.  ViaProxy is an untenable standalone replacement for Velocity, and "sandwiching" two proxies is not ideal, especially for outward servers that are already answering to custom protocols.

Instead of a separate proxy, we can use a plugin to wrap Velocity's server channel initializer.  This allows for us to answer to protocols that Velocity would otherwise not know what to do with.

## Supported client versions
LegacyBridge supports connecting to the server from any of the following client versions:

- [X] Release (1.6.4 - 1.0)
- [X] Beta (b1.8.1 - b1.0)
- [X] Alpha (a1.2.6 - a1.0.15)
- [ ] Classic (c0.30 including CPE - c0.0.15)

For version specific notes, see [Comments](#comments).

## Server requirements
LegacyBridge supports connecting to any server version that accepts client versions 1.7.6–1.7.10 from any of the above listed client versions.  The plugin has been successfully tested on Paper 26.4 with Velocity 4.4.1 and the three plugins: [ViaVersion](https://github.com/ViaVersion/ViaVersion), [ViaBackwards](https://github.com/ViaVersion/ViaBackwards) and [ViaRewind](https://github.com/ViaVersion/ViaRewind).

Velocity may not use "modern" forwarding, which rejects clients below version 1.13.  For vanilla online mode clients (using Mojang authentication), Velocity must also be in offline mode or have a kind of player handler that places the legacy player in offline mode upon join, as Mojang no longer supports the authentication endpoints used in these client versions.

## How it works
In Minecraft 1.7.2, Mojang overhauled the game's multiplayer networking with the Netty library.  As such, the "pre-Netty protocol" used in versions 1.6.4 and earlier is completely incompatible with the protocol used in "modern" versions of the game.  The ViaVersion plugin hooks directly into the Netty pipeline and cannot translate the older protocol because of how server softwares, such as Paper and Velocity, already handle the task of TCP stream splitting.

This plugin "injects" into the Velocity proxy bind address (e.g. `0.0.0.0:25565`) in a similar fashion to [EaglercraftXServer](https://github.com/lax1dude/eaglerxserver) and answers the pre-Netty protocol on Velocity's own port.

By doing this, the plugin may actively distinguish between protocols and present legacy players to Velocity as client version 1.7.10 (protocol 5).  From there, forwards protocol translation is handled by Via* plugins.

## Comments
1. Client versions 1.1 and older can't be routed by hostname, so whichever address they type, they all go to the same server.  The plugin reports their address as `localhost` by default, but you can change this value per `default-host` in the config.
2. Client-side flying was not added to Minecraft until b1.8, so client versions b1.7.3 and older can't fly on their own.  The plugin may allow for them to stand on glass blocks in the air when the server allows them to fly.  This is disabled by default, but can be enabled per `glass-block-flight` in the config.
