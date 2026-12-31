package com.winzen.winzentab.managers;

import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

/** One named animation. render() is pure: the same step always gives the same text. */
public record Animation(String type, int interval, double speed, int width, String text,
                        List<String> frames, List<String> colors) {
    public static final List<String> TYPES =
            List.of("frames", "gradient", "rainbow", "scroll", "typewriter", "shine");

    /**
     * @param tick    server ticks since the plugin started animating
     * @param resolve replaces placeholders and fonts
     * @param plain   resolve, then remove all tags (for character-by-character effects)
     */
    public String render(long tick, UnaryOperator<String> resolve, UnaryOperator<String> plain) {
        long step = tick / Math.max(1, interval);
        return switch (type) {
            case "frames" -> frames.isEmpty() ? "" : resolve.apply(frames.get((int) (step % frames.size())));
            case "gradient" -> {
                double phase = (step * speed) % 2.0 - 1.0;
                String stops = colors.size() < 2 ? "#00f5ff:#b14eff:#00f5ff" : String.join(":", colors);
                yield "<gradient:" + stops + ":" + String.format(Locale.ROOT, "%.3f", phase) + ">"
                        + resolve.apply(text) + "</gradient>";
            }
            case "rainbow" -> "<rainbow:" + (step % 100) + ">" + resolve.apply(text) + "</rainbow>";
            case "scroll" -> scroll(plain.apply(text), step);
            case "typewriter" -> typewriter(plain.apply(text), step);
            case "shine" -> shine(plain.apply(text), step);
            default -> resolve.apply(text);
        };
    }

    private String scroll(String value, long step) {
        int[] points = (value + "   ").codePoints().toArray();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < Math.max(1, width); i++) {
            out.appendCodePoint(points[(int) ((step + i) % points.length)]);
        }
        return out.toString().replace("<", "\\<");
    }

    private String typewriter(String value, long step) {
        int length = value.codePointCount(0, value.length());
        int shown = (int) Math.min(length, step % (length + 10));
        return value.substring(0, value.offsetByCodePoints(0, shown)).replace("<", "\\<");
    }

    private String shine(String value, long step) {
        String base = colors.isEmpty() ? "gray" : colors.get(0);
        String light = colors.size() < 2 ? "white" : colors.get(1);
        int[] points = value.codePoints().toArray();
        int head = (int) (step % (points.length + 8));
        int from = Math.max(0, Math.min(points.length, head - 3));
        int to = Math.min(points.length, head);
        return part(base, points, 0, from) + part(light, points, from, to) + part(base, points, to, points.length);
    }

    private static String part(String color, int[] points, int from, int to) {
        if (to <= from) return "";
        return "<color:" + color + ">" + new String(points, from, to - from).replace("<", "\\<") + "</color>";
    }
}
