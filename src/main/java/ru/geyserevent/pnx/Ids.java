package ru.geyserevent.pnx;

import java.util.Locale;

/** String item/block ids. No PowerNukkitX types — safe during config load. */
public final class Ids {

    public static final String AIR = "minecraft:air";

    private Ids() {
    }

    public static String id(String raw) {
        if (raw == null || raw.isBlank()) {
            return AIR;
        }
        String value = raw.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        int colon = value.indexOf(':');
        if (colon >= 0) {
            value = value.substring(colon + 1);
        }
        return "minecraft:" + value;
    }

    public static String bukkitName(String id) {
        if (id == null || id.isBlank()) {
            return "AIR";
        }
        String value = id.trim();
        int colon = value.indexOf(':');
        if (colon >= 0) {
            value = value.substring(colon + 1);
        }
        int bracket = value.indexOf('[');
        if (bracket >= 0) {
            value = value.substring(0, bracket);
        }
        return value.toUpperCase(Locale.ROOT);
    }

    public static boolean isAir(String id) {
        if (id == null || id.isBlank()) {
            return true;
        }
        String name = bukkitName(id);
        return name.equals("AIR") || name.equals("CAVE_AIR") || name.equals("VOID_AIR") || name.equals("LIGHT");
    }
}
