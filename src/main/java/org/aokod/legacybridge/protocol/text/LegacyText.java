package org.aokod.legacybridge.protocol.text;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class LegacyText {

    public static final char SECTION = '\u00A7';

    private static final int CHAT_WIDTH = 320;
    private static final String CHAR_WIDTHS = "4256666355562626"
        + "6666666666225656"
        + "7666666664666666"
        + "6666666666646466"
        + "3666665662653666"
        + "666646666665257";
    private static final int WIDEST_CHAR = 9;

    private static final String COLOR_CODES = "0123456789abcdef";
    private static final String[] COLOR_NAMES = {
        "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
        "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"
    };
    private static final int[] COLOR_RGB = {
        0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
        0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

    private static final Map<String, String> TRANSLATIONS = Map.ofEntries(
        Map.entry("chat.type.text", "<%s> %s"),
        Map.entry("chat.type.text.narrate", "%s says %s"),
        Map.entry("chat.type.emote", "* %s %s"),
        Map.entry("chat.type.announcement", "[%s] %s"),
        Map.entry("chat.type.admin", "[%s: %s]"),
        Map.entry("chat.type.team.text", "%s <%s> %s"),
        Map.entry("chat.type.team.sent", "-> %s <%s> %s"),
        Map.entry("chat.type.achievement", "%s has just earned the achievement %s"),
        Map.entry("chat.type.advancement.task", "%s has made the advancement %s"),
        Map.entry("chat.type.advancement.challenge", "%s has completed the challenge %s"),
        Map.entry("chat.type.advancement.goal", "%s has reached the goal %s"),
        Map.entry("commands.message.display.incoming", "%s whispers to you: %s"),
        Map.entry("commands.message.display.outgoing", "You whisper to %s: %s"),
        Map.entry("multiplayer.player.joined", "%s joined the game"),
        Map.entry("multiplayer.player.joined.renamed", "%s (formerly known as %s) joined the game"),
        Map.entry("multiplayer.player.left", "%s left the game"),
        Map.entry("multiplayer.disconnect.kicked", "Kicked by an operator"),
        Map.entry("multiplayer.disconnect.server_shutdown", "Server closed"),
        Map.entry("multiplayer.disconnect.slow_login", "Took too long to log in"),
        Map.entry("multiplayer.disconnect.outdated_client", "Incompatible client! Please use %s"),
        Map.entry("multiplayer.disconnect.outdated_server", "Incompatible client! Please use %s"),
        Map.entry("multiplayer.disconnect.duplicate_login", "You logged in from another location"),
        Map.entry("multiplayer.disconnect.banned", "You are banned from this server."),
        Map.entry("multiplayer.disconnect.banned.reason", "You are banned from this server. Reason: %s"),
        Map.entry("multiplayer.disconnect.not_whitelisted", "You are not white-listed on this server!"),
        Map.entry("multiplayer.disconnect.server_full", "The server is full!"),
        Map.entry("multiplayer.disconnect.idling", "You have been idle for too long!"),
        Map.entry("multiplayer.disconnect.illegal_characters", "Illegal characters in chat"),
        Map.entry("multiplayer.disconnect.invalid_player_movement", "Invalid move player packet received"),
        Map.entry("multiplayer.disconnect.flying", "Flying is not enabled on this server"),
        Map.entry("multiplayer.disconnect.transfers_disabled", "Server does not accept transfers"),
        Map.entry("disconnect.timeout", "Timed out"),
        Map.entry("disconnect.closed", "Connection closed"),
        Map.entry("disconnect.spam", "Kicked for spamming"),
        Map.entry("disconnect.genericReason", "%s"),
        Map.entry("disconnect.disconnected", "Disconnected by Server"),
        Map.entry("death.attack.inFire", "%1$s went up in flames"),
        Map.entry("death.attack.inFire.player", "%1$s walked into fire whilst fighting %2$s"),
        Map.entry("death.attack.onFire", "%1$s burned to death"),
        Map.entry("death.attack.onFire.player", "%1$s was burnt to a crisp whilst fighting %2$s"),
        Map.entry("death.attack.lava", "%1$s tried to swim in lava"),
        Map.entry("death.attack.lava.player", "%1$s tried to swim in lava to escape %2$s"),
        Map.entry("death.attack.inWall", "%1$s suffocated in a wall"),
        Map.entry("death.attack.drown", "%1$s drowned"),
        Map.entry("death.attack.drown.player", "%1$s drowned whilst trying to escape %2$s"),
        Map.entry("death.attack.starve", "%1$s starved to death"),
        Map.entry("death.attack.cactus", "%1$s was pricked to death"),
        Map.entry("death.attack.cactus.player", "%1$s walked into a cactus whilst trying to escape %2$s"),
        Map.entry("death.attack.generic", "%1$s died"),
        Map.entry("death.attack.explosion", "%1$s blew up"),
        Map.entry("death.attack.explosion.player", "%1$s was blown up by %2$s"),
        Map.entry("death.attack.magic", "%1$s was killed by magic"),
        Map.entry("death.attack.indirectMagic", "%1$s was killed by %2$s using magic"),
        Map.entry("death.attack.indirectMagic.item", "%1$s was killed by %2$s using %3$s"),
        Map.entry("death.attack.wither", "%1$s withered away"),
        Map.entry("death.attack.anvil", "%1$s was squashed by a falling anvil"),
        Map.entry("death.attack.fallingBlock", "%1$s was squashed by a falling block"),
        Map.entry("death.attack.mob", "%1$s was slain by %2$s"),
        Map.entry("death.attack.mob.item", "%1$s was slain by %2$s using %3$s"),
        Map.entry("death.attack.player", "%1$s was slain by %2$s"),
        Map.entry("death.attack.player.item", "%1$s was slain by %2$s using %3$s"),
        Map.entry("death.attack.arrow", "%1$s was shot by %2$s"),
        Map.entry("death.attack.arrow.item", "%1$s was shot by %2$s using %3$s"),
        Map.entry("death.attack.fireball", "%1$s was fireballed by %2$s"),
        Map.entry("death.attack.fireball.item", "%1$s was fireballed by %2$s using %3$s"),
        Map.entry("death.attack.thrown", "%1$s was pummeled by %2$s"),
        Map.entry("death.attack.thrown.item", "%1$s was pummeled by %2$s using %3$s"),
        Map.entry("death.attack.thorns", "%1$s was killed trying to hurt %2$s"),
        Map.entry("death.attack.fall", "%1$s hit the ground too hard"),
        Map.entry("death.attack.fall.player", "%1$s hit the ground too hard whilst trying to escape %2$s"),
        Map.entry("death.attack.outOfWorld", "%1$s fell out of the world"),
        Map.entry("death.attack.outOfWorld.player", "%1$s didn't want to live in the same world as %2$s"),
        Map.entry("death.attack.lightningBolt", "%1$s was struck by lightning"),
        Map.entry("death.attack.hotFloor", "%1$s discovered the floor was lava"),
        Map.entry("death.attack.flyIntoWall", "%1$s experienced kinetic energy"),
        Map.entry("death.attack.freeze", "%1$s froze to death"),
        Map.entry("death.attack.trident", "%1$s was impaled by %2$s"),
        Map.entry("death.attack.even_more_magic", "%1$s was killed by even more magic"),
        Map.entry("death.fell.accident.generic", "%1$s fell from a high place"),
        Map.entry("death.fell.accident.ladder", "%1$s fell off a ladder"),
        Map.entry("death.fell.accident.vines", "%1$s fell off some vines"),
        Map.entry("death.fell.accident.water", "%1$s fell out of the water"),
        Map.entry("death.fell.killer", "%1$s was doomed to fall"),
        Map.entry("death.fell.assist", "%1$s was doomed to fall by %2$s"),
        Map.entry("death.fell.finish", "%1$s fell too far and was finished by %2$s")
    );

    private LegacyText() {
    }

    public static String colorize(String text) {
        final StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            if (c == '&' && i + 1 < text.length() && "0123456789abcdefklmnorABCDEFKLMNOR".indexOf(text.charAt(i + 1)) >= 0) {
                sb.append(SECTION).append(Character.toLowerCase(text.charAt(++i)));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static String toLegacyChatJson(String legacyText) {
        final JsonObject object = new JsonObject();
        object.addProperty("text", legacyText);
        return object.toString();
    }

    public static String chatJsonToLegacyChatJson(String json) {
        return toLegacyChatJson(jsonToLegacy(json));
    }

    public static String jsonToLegacy(String json) {
        final JsonElement element;
        try {
            element = JsonParser.parseString(json);
        } catch (JsonParseException | IllegalStateException e) {
            return json;
        }
        if (element == null || element.isJsonNull()) {
            return "";
        }
        final Renderer renderer = new Renderer();
        renderer.render(element, Style.PLAIN);
        return renderer.toString();
    }

    public static List<String> splitLines(String text, int max) {
        return splitLines(text, max, Integer.MAX_VALUE);
    }

    public static List<String> splitChat(String text, int max) {
        return splitLines(text, max, CHAT_WIDTH);
    }

    private static List<String> splitLines(String text, int max, int maxWidth) {
        if (max < 32) {
            throw new IllegalArgumentException("Line length " + max + " leaves no room for carried formatting");
        }
        final List<String> lines = new ArrayList<>();
        String rest = text;
        int cut;
        while ((cut = fitting(rest, max, maxWidth)) < rest.length()) {
            int next = cut;
            if (rest.charAt(cut) == '\n') {
                next++;
            } else {
                final int space = rest.lastIndexOf(' ', cut);
                if (space > cut / 2) {
                    cut = space;
                    next = space + 1;
                }
            }
            final String line = rest.substring(0, cut);
            lines.add(withoutTrailingCodes(line));
            rest = activeFormat(line) + rest.substring(next);
        }
        rest = withoutTrailingCodes(rest);
        if (lines.isEmpty() || !rest.isEmpty()) {
            lines.add(rest);
        }
        return lines;
    }

    private static int fitting(String text, int max, int maxWidth) {
        int length = 0;
        int width = 0;
        while (length < text.length() && text.charAt(length) != '\n') {
            final char c = text.charAt(length);
            final boolean pair = length + 1 < text.length() && (c == SECTION || Character.isHighSurrogate(c));
            width += c == SECTION && pair ? 0 : width(c);
            if (length + (pair ? 2 : 1) > max || width > maxWidth) {
                break;
            }
            length += pair ? 2 : 1;
        }
        return length;
    }

    private static int width(char c) {
        return c >= ' ' && c < 0x7F ? CHAR_WIDTHS.charAt(c - ' ') - '0' : WIDEST_CHAR;
    }

    public static String withoutTrailingCodes(String text) {
        int end = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == SECTION) {
                i++;
            } else {
                end = i + 1;
            }
        }
        return text.substring(0, end);
    }

    static String activeFormat(String text) {
        char color = 0;
        final StringBuilder formats = new StringBuilder();
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) != SECTION) {
                continue;
            }
            final char code = Character.toLowerCase(text.charAt(++i));
            if ("0123456789abcdef".indexOf(code) >= 0) {
                color = code;
                formats.setLength(0);
            } else if (code == 'r') {
                color = 0;
                formats.setLength(0);
            } else if ("klmno".indexOf(code) >= 0 && formats.indexOf(String.valueOf(code)) < 0) {
                formats.append(SECTION).append(code);
            }
        }
        return (color != 0 ? SECTION + String.valueOf(color) : "") + formats;
    }

    public static String colorsOnly(String text, char resetColor) {
        if (text.indexOf(SECTION) < 0) {
            return text;
        }
        final StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            if (c != SECTION || i + 1 == text.length()) {
                out.append(c);
                continue;
            }
            final char code = text.charAt(++i);
            if (code == 'r' || code == 'R') {
                out.append(SECTION).append(resetColor);
            } else if ("lmnoLMNO".indexOf(code) < 0) {
                out.append(SECTION).append(code);
            }
        }
        return withoutTrailingCodes(out.toString());
    }

    public static String stripCodes(String text) {
        final StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            final char c = text.charAt(i);
            if (c == SECTION && i + 1 < text.length()) {
                i++;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private record Style(char color, boolean bold, boolean italic, boolean underlined,
                         boolean strikethrough, boolean obfuscated) {

        static final Style PLAIN = new Style((char) 0, false, false, false, false, false);

        Style apply(JsonObject object) {
            char newColor = color;
            if (object.get("color") instanceof JsonPrimitive primitive) {
                final String name = primitive.getAsString();
                if (name.equals("reset")) {
                    newColor = 0;
                } else {
                    final char code = colorCode(name);
                    if (code != 0) {
                        newColor = code;
                    }
                }
            }
            return new Style(newColor,
                flag(object, "bold", bold),
                flag(object, "italic", italic),
                flag(object, "underlined", underlined),
                flag(object, "strikethrough", strikethrough),
                flag(object, "obfuscated", obfuscated));
        }

        private static boolean flag(JsonObject object, String key, boolean inherited) {
            final JsonElement value = object.get(key);
            if (value instanceof JsonPrimitive primitive) {
                if (primitive.isBoolean()) {
                    return primitive.getAsBoolean();
                }
                return Boolean.parseBoolean(primitive.getAsString());
            }
            return inherited;
        }

        boolean hasFormats() {
            return bold || italic || underlined || strikethrough || obfuscated;
        }

        /** Whether every format active in {@code other} is also active here. */
        boolean coversFormatsOf(Style other) {
            return (bold || !other.bold) && (italic || !other.italic) && (underlined || !other.underlined)
                && (strikethrough || !other.strikethrough) && (obfuscated || !other.obfuscated);
        }

        void appendFormats(StringBuilder sb, Style except) {
            if (obfuscated && (except == null || !except.obfuscated)) {
                sb.append(SECTION).append('k');
            }
            if (bold && (except == null || !except.bold)) {
                sb.append(SECTION).append('l');
            }
            if (strikethrough && (except == null || !except.strikethrough)) {
                sb.append(SECTION).append('m');
            }
            if (underlined && (except == null || !except.underlined)) {
                sb.append(SECTION).append('n');
            }
            if (italic && (except == null || !except.italic)) {
                sb.append(SECTION).append('o');
            }
        }
    }

    private static char colorCode(String name) {
        for (int i = 0; i < COLOR_NAMES.length; i++) {
            if (COLOR_NAMES[i].equals(name)) {
                return COLOR_CODES.charAt(i);
            }
        }
        if (name.length() == 7 && name.charAt(0) == '#') {
            try {
                return nearestColor(Integer.parseInt(name.substring(1), 16));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    private static char nearestColor(int rgb) {
        final int r = rgb >> 16 & 0xFF;
        final int g = rgb >> 8 & 0xFF;
        final int b = rgb & 0xFF;
        int best = 15;
        long bestDistance = Long.MAX_VALUE;
        for (int i = 0; i < COLOR_RGB.length; i++) {
            final int dr = r - (COLOR_RGB[i] >> 16 & 0xFF);
            final int dg = g - (COLOR_RGB[i] >> 8 & 0xFF);
            final int db = b - (COLOR_RGB[i] & 0xFF);
            final long distance = (long) dr * dr + (long) dg * dg + (long) db * db;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return COLOR_CODES.charAt(best);
    }

    private static final class Renderer {
        private final StringBuilder sb = new StringBuilder();
        private Style emitted = Style.PLAIN;
        private int depth;

        void render(JsonElement element, Style parent) {
            if (++depth > 64) {
                depth--;
                return;
            }
            try {
                if (element.isJsonPrimitive()) {
                    text(element.getAsString(), parent);
                } else if (element.isJsonArray()) {
                    final JsonArray array = element.getAsJsonArray();
                    Style style = parent;
                    boolean first = true;
                    for (JsonElement child : array) {
                        if (first && child.isJsonObject()) {
                            style = parent.apply(child.getAsJsonObject());
                        }
                        render(child, first ? parent : style);
                        first = false;
                    }
                } else if (element.isJsonObject()) {
                    renderObject(element.getAsJsonObject(), parent);
                }
            } finally {
                depth--;
            }
        }

        private void renderObject(JsonObject object, Style parent) {
            final Style style = parent.apply(object);
            if (object.has("text")) {
                text(stringOf(object.get("text")), style);
            } else if (object.has("translate")) {
                translate(object, style);
            } else if (object.get("score") instanceof JsonObject score && score.has("value")) {
                text(stringOf(score.get("value")), style);
            } else if (object.has("selector")) {
                text(stringOf(object.get("selector")), style);
            } else if (object.has("keybind")) {
                text(humanize(stringOf(object.get("keybind"))), style);
            }
            if (object.get("extra") instanceof JsonArray extra) {
                for (JsonElement child : extra) {
                    render(child, style);
                }
            }
        }

        private void translate(JsonObject object, Style style) {
            final String key = stringOf(object.get("translate"));
            final List<JsonElement> args = new ArrayList<>();
            if (object.get("with") instanceof JsonArray with) {
                with.forEach(args::add);
            }
            String pattern = TRANSLATIONS.get(key);
            if (pattern == null && object.get("fallback") instanceof JsonPrimitive fallback) {
                pattern = fallback.getAsString();
            }
            if (pattern == null) {
                pattern = PLACEHOLDER.matcher(key).find() ? key : fallbackPattern(key, args.size());
            }
            int next = 0;
            final StringBuilder literal = new StringBuilder();
            for (int i = 0; i < pattern.length(); i++) {
                final char c = pattern.charAt(i);
                if (c != '%' || i + 1 >= pattern.length()) {
                    literal.append(c);
                    continue;
                }
                final char n = pattern.charAt(i + 1);
                if (n == '%') {
                    literal.append('%');
                    i++;
                    continue;
                }
                int index = -1;
                int end = i + 1;
                if (n == 's' || n == 'd') {
                    index = next++;
                    end = i + 2;
                } else if (Character.isDigit(n)) {
                    int j = i + 1;
                    while (j < pattern.length() && Character.isDigit(pattern.charAt(j))) {
                        j++;
                    }
                    if (j + 1 < pattern.length() && pattern.charAt(j) == '$'
                        && (pattern.charAt(j + 1) == 's' || pattern.charAt(j + 1) == 'd')) {
                        index = Integer.parseInt(pattern.substring(i + 1, j)) - 1;
                        end = j + 2;
                    }
                }
                if (index < 0) {
                    literal.append(c);
                    continue;
                }
                text(literal.toString(), style);
                literal.setLength(0);
                if (index < args.size()) {
                    render(args.get(index), style);
                }
                i = end - 1;
            }
            text(literal.toString(), style);
        }

        private static final Pattern PLACEHOLDER = Pattern.compile("%(?:\\d+\\$)?[sd]");

        private static String fallbackPattern(String key, int argCount) {
            if (key.startsWith("entity.") || key.startsWith("item.") || key.startsWith("block.")
                || key.startsWith("tile.") || key.startsWith("key.")) {
                return humanize(key).replace("%", "%%");
            }
            final StringBuilder sb = new StringBuilder(key.replace("%", "%%"));
            for (int i = 0; i < argCount; i++) {
                sb.append(i == 0 ? " " : ", ").append("%s");
            }
            return sb.toString();
        }

        private void text(String text, Style style) {
            if (text.isEmpty()) {
                return;
            }
            if (!style.equals(emitted)) {
                if (emitted != null && emitted.color() == style.color() && style.coversFormatsOf(emitted)) {
                    style.appendFormats(sb, emitted);
                } else {
                    if (style.color() != 0) {
                        sb.append(SECTION).append(style.color());
                    } else {
                        sb.append(SECTION).append('r');
                    }
                    style.appendFormats(sb, null);
                }
                emitted = style;
            }
            sb.append(text);
            if (text.indexOf(SECTION) >= 0) {
                emitted = null;
            }
        }

        private static String stringOf(JsonElement element) {
            if (element == null || element.isJsonNull()) {
                return "";
            }
            if (element.isJsonPrimitive()) {
                return element.getAsString();
            }
            return element.toString();
        }

        @Override
        public String toString() {
            return sb.toString();
        }
    }

    static String humanize(String key) {
        final String[] parts = key.split("\\.");
        String best = key;
        for (int i = parts.length - 1; i >= 0; i--) {
            final String part = parts[i];
            if (!part.isEmpty() && !part.equals("name") && !part.equals("minecraft")) {
                best = part;
                break;
            }
        }
        final StringBuilder sb = new StringBuilder();
        boolean upper = true;
        for (int i = 0; i < best.length(); i++) {
            char c = best.charAt(i);
            if (c == '_') {
                sb.append(' ');
                upper = true;
                continue;
            }
            if (i > 0 && Character.isUpperCase(c) && Character.isLowerCase(best.charAt(i - 1))) {
                sb.append(' ');
            }
            sb.append(upper ? Character.toUpperCase(c) : c);
            upper = false;
        }
        return sb.toString();
    }
}
