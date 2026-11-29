package ru.geyserevent.util;

import ru.geyserevent.shim.*;

import org.powernukkitx.Player;
import org.powernukkitx.level.Position;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.utils.TextFormat;

import java.lang.reflect.Method;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Text formatting and horizontal direction helpers shared by event messages and GPS. */
public final class ColorUtil {
    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");

    private ColorUtil() { }

    public static String color(String text) {
        if (text == null || text.isEmpty()) return "";
        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuilder output = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(output, Matcher.quoteReplacement("§" + nearestLegacy(matcher.group(1))));
        }
        matcher.appendTail(output);
        return TextFormat.colorize('&', output.toString());
    }

    /** Bedrock/PNX item names do not support Java §x hex — map to nearest vanilla colour. */
    private static char nearestLegacy(String hex) {
        int rgb;
        try {
            rgb = Integer.parseInt(hex, 16);
        } catch (Exception ex) {
            return 'f';
        }
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int[][] palette = {
                {0x00, 0x00, 0x00, '0'}, {0x00, 0x00, 0xAA, '1'}, {0x00, 0xAA, 0x00, '2'}, {0x00, 0xAA, 0xAA, '3'},
                {0xAA, 0x00, 0x00, '4'}, {0xAA, 0x00, 0xAA, '5'}, {0xFF, 0xAA, 0x00, '6'}, {0xAA, 0xAA, 0xAA, '7'},
                {0x55, 0x55, 0x55, '8'}, {0x55, 0x55, 0xFF, '9'}, {0x55, 0xFF, 0x55, 'a'}, {0x55, 0xFF, 0xFF, 'b'},
                {0xFF, 0x55, 0x55, 'c'}, {0xFF, 0x55, 0xFF, 'd'}, {0xFF, 0xFF, 0x55, 'e'}, {0xFF, 0xFF, 0xFF, 'f'}
        };
        int best = Integer.MAX_VALUE;
        char code = 'f';
        for (int[] c : palette) {
            int dr = r - c[0];
            int dg = g - c[1];
            int db = b - c[2];
            int dist = dr * dr + dg * dg + db * db;
            if (dist < best) {
                best = dist;
                code = (char) c[3];
            }
        }
        return code;
    }

    /** Works natively with PNX Position/Vector3; reflection only accepts legacy location-shaped arguments during migration. */
    public static String getDirectionArrow(Object player, Object target) {
        if (player == null || target == null) return "•";
        if (player instanceof Player p && target instanceof Vector3 targetVector) {
            if (targetVector instanceof Position position && position.getLevel() != p.getLevel()) return "•";
            Vector3 delta = targetVector.subtract(p.getPosition()).setY(0);
            Vector3 facing = p.getDirectionVector().setY(0);
            return arrow(delta.getX(), delta.getZ(), facing.getX(), facing.getZ());
        }
        try {
            Object playerLocation = invoke(player, "getLocation");
            Object playerWorld = invoke(playerLocation, "getWorld");
            Object targetWorld = invoke(target, "getWorld");
            if (!playerWorld.equals(targetWorld)) return "•";
            Object from = invoke(playerLocation, "toVector");
            Object to = invoke(target, "toVector");
            Object facing = invoke(playerLocation, "getDirection");
            return arrow(number(to, "getX") - number(from, "getX"),
                    number(to, "getZ") - number(from, "getZ"),
                    number(facing, "getX"), number(facing, "getZ"));
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return "•";
        }
    }

    private static Object invoke(Object target, String method) throws ReflectiveOperationException {
        Method getter = target.getClass().getMethod(method);
        return getter.invoke(target);
    }

    private static double number(Object target, String method) throws ReflectiveOperationException {
        return ((Number) invoke(target, method)).doubleValue();
    }

    private static String arrow(double dx, double dz, double fx, double fz) {
        if (dx * dx + dz * dz < 0.01) return "✔";
        if (fx * fx + fz * fz < 0.01) return "⬆";
        double angle = Math.toDegrees(Math.atan2(fx * dz - fz * dx, fx * dx + fz * dz));
        if (angle < 0) angle += 360.0;
        if (angle >= 337.5 || angle < 22.5) return "⬆";
        if (angle < 67.5) return "↗";
        if (angle < 112.5) return "➡";
        if (angle < 157.5) return "↘";
        if (angle < 202.5) return "⬇";
        if (angle < 247.5) return "↙";
        if (angle < 292.5) return "⬅";
        return "↖";
    }

    public static String formatTime(long totalSeconds) {
        if (totalSeconds < 0) totalSeconds = 0;
        return String.format("%02d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    public static String formatDuration(long totalSeconds) { return formatTime(totalSeconds); }

    public static String formatDurationVerbose(long totalSeconds) {
        if (totalSeconds <= 0) return "несколько секунд";
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        StringBuilder result = new StringBuilder();
        if (hours > 0) result.append(hours).append(" ч. ");
        if (minutes > 0 || hours > 0) result.append(minutes).append(" мин. ");
        result.append(seconds).append(" сек.");
        return result.toString().trim();
    }
}
