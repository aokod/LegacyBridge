package org.aokod.legacybridge.velocity;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Properties;
import org.aokod.legacybridge.protocol.LegacySession;
import org.aokod.legacybridge.protocol.flight.Takeoff;
import org.slf4j.Logger;

public record PluginConfig(String unsupportedVersionMessage, String defaultHost, int legacyPingProtocol,
                           int chunkCompressionLevel, Takeoff glassBlockFlight, boolean debug) {

    static final String FILE_NAME = "config.properties";
    static final String BACKUP_NAME = FILE_NAME + ".old";
    private static final String VERSION_KEY = "version";
    static final String LOCALHOST = "localhost";
    /** The longest address a 1.7 handshake can carry. */
    private static final int MAX_HOST_LENGTH = 255;

    public static PluginConfig defaults() {
        return fromProperties(defaultProperties(), null);
    }

    public static PluginConfig load(Path dataDirectory, Logger logger) throws IOException {
        final Path file = dataDirectory.resolve(FILE_NAME);
        if (Files.notExists(file)) {
            Files.createDirectories(dataDirectory);
            try (InputStream in = defaultsStream()) {
                Files.copy(in, file);
            }
        }
        final Properties defaults = defaultProperties();
        final Properties properties = new Properties();
        properties.putAll(defaults);
        properties.remove(VERSION_KEY);
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        final int current = version(defaults);
        final int found = version(properties);
        if (found < current) {
            update(file, properties, logger);
        } else if (found > current) {
            warn(logger, FILE_NAME + " is from a newer version of the plugin; some settings may be ignored");
        }
        return fromProperties(properties, logger);
    }

    private static int version(Properties p) {
        try {
            return Integer.parseInt(p.getProperty(VERSION_KEY, "0").trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void update(Path file, Properties values, Logger logger) {
        try {
            final StringBuilder updated = new StringBuilder();
            try (InputStream in = defaultsStream()) {
                for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList()) {
                    final int equals = line.indexOf('=');
                    final String key = equals < 0 || line.startsWith("#") ? VERSION_KEY : line.substring(0, equals);
                    updated.append(key.equals(VERSION_KEY) ? line : key + "=" + escape(values.getProperty(key)))
                            .append('\n');
                }
            }
            Files.copy(file, file.resolveSibling(BACKUP_NAME), StandardCopyOption.REPLACE_EXISTING);
            Files.writeString(file, updated, StandardCharsets.UTF_8);
            logger.info("Updated {} for this version; old file moved to {}", FILE_NAME, BACKUP_NAME);
        } catch (IOException e) {
            logger.warn("Could not update {}; using existing settings", FILE_NAME, e);
        }
    }

    private static String escape(String value) {
        final String escaped = value.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r")
                .replace("\t", "\\t").replace("\f", "\\f");
        return escaped.startsWith(" ") ? "\\" + escaped : escaped;
    }

    public LegacySession.Settings sessionSettings() {
        return new LegacySession.Settings(unsupportedVersionMessage, defaultHost, chunkCompressionLevel, glassBlockFlight,
                debug);
    }

    private static Properties defaultProperties() {
        final Properties properties = new Properties();
        try (InputStream in = defaultsStream();
             Reader reader = new java.io.InputStreamReader(in, StandardCharsets.UTF_8)) {
            properties.load(reader);
        } catch (IOException e) {
            throw new IllegalStateException("The bundled " + FILE_NAME + " is unreadable", e);
        }
        return properties;
    }

    private static InputStream defaultsStream() throws IOException {
        final InputStream in = PluginConfig.class.getResourceAsStream("/" + FILE_NAME);
        if (in == null) {
            throw new IOException("The plugin jar is missing " + FILE_NAME);
        }
        return in;
    }

    static PluginConfig fromProperties(Properties p, Logger logger) {
        return new PluginConfig(
                p.getProperty("unsupported-version-message", ""),
                hostProperty(p, "default-host", logger),
                intProperty(p, "legacy-ping-protocol", 78, -1, 255, logger),
                intProperty(p, "chunk-compression-level", 4, 0, 9, logger),
                takeoffProperty(p, "glass-block-flight", logger),
                booleanProperty(p, "debug"));
    }

    /** A hostname without port, or {@link #LOCALHOST} if there is none. */
    private static String hostProperty(Properties p, String key, Logger logger) {
        final String value = p.getProperty(key, "").trim();
        if (value.isEmpty()) {
            return LOCALHOST;
        }
        if (value.length() <= MAX_HOST_LENGTH
                && value.chars().allMatch(c -> Character.isLetterOrDigit(c) || c == '.' || c == '-' || c == '_')) {
            return value;
        }
        warn(logger, key + " in " + FILE_NAME + " must be a hostname such as play.example.org, without a port; using "
                + LOCALHOST);
        return LOCALHOST;
    }

    private static Takeoff takeoffProperty(Properties p, String key, Logger logger) {
        final String value = p.getProperty(key, "false").trim();
        switch (value.toLowerCase(Locale.ROOT)) {
            case "false" -> {
                return Takeoff.NONE;
            }
            case "jump" -> {
                return Takeoff.JUMP;
            }
            case "sneak" -> {
                return Takeoff.SNEAK;
            }
            default -> {
                warn(logger, key + " in " + FILE_NAME + " must be false, jump or sneak; using false");
                return Takeoff.NONE;
            }
        }
    }

    private static boolean booleanProperty(Properties p, String key) {
        return Boolean.parseBoolean(p.getProperty(key, "false").trim());
    }

    private static int intProperty(Properties p, String key, int fallback, int min, int max, Logger logger) {
        final String value = p.getProperty(key);
        if (value == null) {
            return fallback;
        }
        try {
            final int parsed = Integer.parseInt(value.trim());
            if (parsed >= min && parsed <= max) {
                return parsed;
            }
        } catch (NumberFormatException ignored) {
            // reported below
        }
        warn(logger, key + " in " + FILE_NAME + " must be a whole number from " + min + " to " + max
                + "; using " + fallback);
        return fallback;
    }

    private static void warn(Logger logger, String message) {
        if (logger != null) {
            logger.warn(message);
        }
    }
}
