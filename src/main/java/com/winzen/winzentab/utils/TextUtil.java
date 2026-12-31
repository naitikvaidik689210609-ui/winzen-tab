package com.winzen.winzentab.utils;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

/** MiniMessage, legacy color and Unicode font handling. */
public final class TextUtil {
    public static final List<String> FONTS = List.of("sc", "bold", "sans", "mono", "wide", "script");
    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final Pattern HEX = Pattern.compile("[&§]#([0-9a-fA-F]{6})");
    private static final Pattern BUNGEE_HEX = Pattern.compile("[&§]x((?:[&§][0-9a-fA-F]){6})");
    private static final Pattern LEGACY = Pattern.compile("[&§]([0-9a-fk-orA-FK-OR])");
    private static final String SMALL_CAPS = "ᴀʙᴄᴅᴇꜰɢʜɪᴊᴋʟᴍɴᴏᴘǫʀꜱᴛᴜᴠᴡxʏᴢ";
    private static final Map<Character, String> CODES = Map.ofEntries(
            Map.entry('0', "black"), Map.entry('1', "dark_blue"), Map.entry('2', "dark_green"),
            Map.entry('3', "dark_aqua"), Map.entry('4', "dark_red"), Map.entry('5', "dark_purple"),
            Map.entry('6', "gold"), Map.entry('7', "gray"), Map.entry('8', "dark_gray"),
            Map.entry('9', "blue"), Map.entry('a', "green"), Map.entry('b', "aqua"),
            Map.entry('c', "red"), Map.entry('d', "light_purple"), Map.entry('e', "yellow"),
            Map.entry('f', "white"), Map.entry('k', "obfuscated"), Map.entry('l', "bold"),
            Map.entry('m', "strikethrough"), Map.entry('n', "underlined"), Map.entry('o', "italic"),
            Map.entry('r', "reset"));

    private TextUtil() {
    }

    public static Component parse(String text) {
        return MINI.deserialize(legacyToMini(text));
    }

    public static String escape(String text) {
        return MINI.escapeTags(text);
    }

    public static String strip(String text) {
        return MINI.stripTags(legacyToMini(text));
    }

    public static String legacyToMini(String text) {
        String out = BUNGEE_HEX.matcher(text).replaceAll(r -> "<#" + r.group(1).replaceAll("[&§]", "") + ">");
        out = HEX.matcher(out).replaceAll("<#$1>");
        Matcher m = LEGACY.matcher(out);
        StringBuilder result = new StringBuilder();
        while (m.find()) {
            char code = Character.toLowerCase(m.group(1).charAt(0));
            m.appendReplacement(result, "<" + CODES.get(code) + ">");
        }
        m.appendTail(result);
        return result.toString().replace("§", "");
    }

    /** Applies {font}...{/font} markers, leaving MiniMessage tags untouched. */
    public static String applyFonts(String text) {
        StringBuilder out = new StringBuilder();
        String font = null;
        boolean inTag = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (!inTag && c == '{') {
                int end = text.indexOf('}', i);
                if (end > i) {
                    String name = text.substring(i + 1, end);
                    if (FONTS.contains(name)) {
                        font = name;
                        i = end;
                        continue;
                    }
                    if (name.startsWith("/") && FONTS.contains(name.substring(1))) {
                        font = null;
                        i = end;
                        continue;
                    }
                }
            }
            if (c == '<' && (i == 0 || text.charAt(i - 1) != '\\') && text.indexOf('>', i) > i) inTag = true;
            if (inTag || font == null) out.append(c);
            else out.appendCodePoint(convert(c, font));
            if (c == '>') inTag = false;
        }
        return out.toString();
    }

    private static int convert(char c, String font) {
        boolean upper = c >= 'A' && c <= 'Z';
        boolean lower = c >= 'a' && c <= 'z';
        boolean digit = c >= '0' && c <= '9';
        switch (font) {
            case "sc":
                return lower ? SMALL_CAPS.charAt(c - 'a') : c;
            case "bold":
                return upper ? 0x1D400 + c - 'A' : lower ? 0x1D41A + c - 'a' : digit ? 0x1D7CE + c - '0' : c;
            case "sans":
                return upper ? 0x1D5D4 + c - 'A' : lower ? 0x1D5EE + c - 'a' : digit ? 0x1D7EC + c - '0' : c;
            case "mono":
                return upper ? 0x1D670 + c - 'A' : lower ? 0x1D68A + c - 'a' : digit ? 0x1D7F6 + c - '0' : c;
            case "wide":
                return c >= '!' && c <= '~' ? c + 0xFEE0 : c;
            case "script":
                return upper ? 0x1D4D0 + c - 'A' : lower ? 0x1D4EA + c - 'a' : c;
            default:
                return c;
        }
    }
}
