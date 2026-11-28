package ru.geyserevent.util;

import ru.geyserevent.shim.*;

import org.powernukkitx.item.Item;
import ru.geyserevent.pnx.Ids;
import ru.geyserevent.pnx.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Ванильный лут 1.21.x: броня, оружие, инструменты, зелья, еда.
 * Предметы, которых нет на сборке, пропускаются.
 */
public final class VanillaEventLoot {

    public static final int MAX_SLOTS = 90;
    public static final int PAGE_SIZE = 36;

    public record Entry(Item item, double chance) {
    }

    private VanillaEventLoot() {
    }

    public static String signature(Item stack) {
        if (Items.isAir(stack)) {
            return "";
        }
        return Ids.bukkitName(stack.getId());
    }

    public static List<Entry> threeTier(String tier) {
        return switch (tier == null ? "common" : tier.toLowerCase()) {
            case "epic" -> epic();
            case "legendary" -> legendary();
            default -> common();
        };
    }

    public static List<Entry> fourTier(String tier) {
        return switch (tier == null ? "common" : tier.toLowerCase()) {
            case "rare" -> rare();
            case "epic" -> epic();
            case "legendary" -> legendary();
            default -> common();
        };
    }

    public static boolean isStarterJunk(String material) {
        if (material == null) {
            return false;
        }
        String name = Ids.bukkitName(material);
        return name.startsWith("LEATHER_")
                || name.startsWith("CHAINMAIL_")
                || name.equals("GOLDEN_HELMET")
                || name.equals("GOLDEN_CHESTPLATE")
                || name.equals("GOLDEN_LEGGINGS")
                || name.equals("GOLDEN_BOOTS")
                || name.equals("STONE_SWORD")
                || name.equals("WOODEN_SWORD")
                || name.equals("WOODEN_AXE")
                || name.equals("WOODEN_PICKAXE")
                || name.equals("GOLDEN_SWORD")
                || name.equals("TURTLE_HELMET")
                || name.equals("COOKIE")
                || name.equals("SWEET_BERRIES")
                || name.equals("GLOW_BERRIES")
                || name.equals("PUMPKIN_PIE")
                || name.equals("MUSHROOM_STEW")
                || name.equals("RABBIT_STEW")
                || name.equals("SUSPICIOUS_STEW")
                || name.equals("COBBLESTONE")
                || name.equals("STONE");
    }

    public static boolean isPluginSeedKey(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        return key.startsWith("v") || key.startsWith("g_");
    }

    public static List<Entry> common() {
        List<Entry> list = new ArrayList<>();
        item(list, "GOLDEN_APPLE", 4, 38);
        item(list, "ENDER_PEARL", 12, 34);
        item(list, "EXPERIENCE_BOTTLE", 24, 40);
        item(list, "DIAMOND", 4, 32);
        item(list, "IRON_INGOT", 16, 36);
        item(list, "GOLD_INGOT", 8, 30);
        item(list, "ARROW", 32, 26);
        item(list, "TOTEM_OF_UNDYING", 1, 8);
        item(list, "COOKED_BEEF", 16, 24);
        item(list, "GOLDEN_CARROT", 8, 20);
        item(list, "HONEY_BOTTLE", 4, 16);
        gear(list, "IRON_HELMET", 18, "protection", 3, "unbreaking", 3);
        gear(list, "IRON_CHESTPLATE", 16, "protection", 3, "unbreaking", 3);
        gear(list, "IRON_LEGGINGS", 16, "protection", 3, "unbreaking", 3);
        gear(list, "IRON_BOOTS", 18, "protection", 3, "unbreaking", 3, "feather_falling", 3);
        gear(list, "DIAMOND_HELMET", 14, "protection", 3, "unbreaking", 3);
        gear(list, "DIAMOND_CHESTPLATE", 10, "protection", 3, "unbreaking", 3);
        gear(list, "DIAMOND_LEGGINGS", 10, "protection", 3, "unbreaking", 3);
        gear(list, "DIAMOND_BOOTS", 14, "protection", 3, "unbreaking", 3, "feather_falling", 3);
        gear(list, "IRON_SWORD", 16, "sharpness", 3, "unbreaking", 3);
        gear(list, "DIAMOND_SWORD", 12, "sharpness", 3, "unbreaking", 3);
        gear(list, "IRON_AXE", 12, "sharpness", 3, "unbreaking", 3);
        gear(list, "BOW", 14, "power", 3, "unbreaking", 3);
        gear(list, "CROSSBOW", 8, "piercing", 2, "unbreaking", 3);
        gear(list, "SHIELD", 12, "unbreaking", 3);
        gear(list, "IRON_PICKAXE", 12, "efficiency", 4, "unbreaking", 3);
        gear(list, "DIAMOND_PICKAXE", 8, "efficiency", 4, "unbreaking", 3);
        add(list, potion("SPLASH_POTION", "healing", 2), 22);
        add(list, potion("POTION", "swiftness", 1), 16);
        add(list, potion("POTION", "strength", 1), 12);
        add(list, potion("POTION", "fire_resistance", 1), 12);
        return list;
    }

    public static List<Entry> rare() {
        List<Entry> list = new ArrayList<>();
        item(list, "GOLDEN_APPLE", 4, 36);
        item(list, "GOLDEN_CARROT", 16, 22);
        item(list, "ENDER_PEARL", 12, 30);
        item(list, "DIAMOND", 6, 32);
        item(list, "EXPERIENCE_BOTTLE", 24, 34);
        item(list, "TNT", 8, 16);
        item(list, "TOTEM_OF_UNDYING", 1, 12);
        gear(list, "DIAMOND_HELMET", 16, "protection", 4, "unbreaking", 3);
        gear(list, "DIAMOND_CHESTPLATE", 12, "protection", 3, "unbreaking", 3);
        gear(list, "DIAMOND_LEGGINGS", 14, "protection", 4, "unbreaking", 3);
        gear(list, "DIAMOND_BOOTS", 16, "protection", 4, "unbreaking", 3, "feather_falling", 4);
        gear(list, "DIAMOND_SWORD", 16, "sharpness", 4, "unbreaking", 3);
        gear(list, "BOW", 12, "power", 3, "punch", 1, "unbreaking", 3);
        gear(list, "DIAMOND_PICKAXE", 12, "efficiency", 4, "unbreaking", 3);
        add(list, potion("SPLASH_POTION", "healing", 2), 20);
        add(list, potion("POTION", "strength", 1), 14);
        add(list, potion("POTION", "fire_resistance", 1), 12);
        return list;
    }

    public static List<Entry> epic() {
        List<Entry> list = new ArrayList<>();
        item(list, "GOLDEN_APPLE", 6, 34);
        item(list, "ENCHANTED_GOLDEN_APPLE", 1, 6);
        item(list, "TOTEM_OF_UNDYING", 1, 20);
        item(list, "ENDER_PEARL", 16, 26);
        item(list, "DIAMOND", 8, 30);
        item(list, "EXPERIENCE_BOTTLE", 32, 30);
        item(list, "TNT", 16, 14);
        item(list, "END_CRYSTAL", 2, 12);
        item(list, "OBSIDIAN", 16, 16);
        gear(list, "DIAMOND_HELMET", 16, "protection", 4, "unbreaking", 3);
        gear(list, "DIAMOND_CHESTPLATE", 14, "protection", 4, "unbreaking", 3);
        gear(list, "DIAMOND_LEGGINGS", 14, "protection", 4, "unbreaking", 3);
        gear(list, "DIAMOND_BOOTS", 16, "protection", 4, "unbreaking", 3, "feather_falling", 4);
        gear(list, "NETHERITE_BOOTS", 8, "protection", 3, "unbreaking", 3, "feather_falling", 4);
        gear(list, "DIAMOND_SWORD", 16, "sharpness", 4, "unbreaking", 3, "fire_aspect", 2);
        gear(list, "NETHERITE_SWORD", 6, "sharpness", 4, "unbreaking", 3);
        gear(list, "BOW", 12, "power", 4, "unbreaking", 3, "flame", 1);
        gear(list, "TRIDENT", 8, "loyalty", 3, "unbreaking", 3);
        gear(list, "DIAMOND_PICKAXE", 12, "efficiency", 5, "unbreaking", 3, "fortune", 3);
        add(list, potion("SPLASH_POTION", "strength", 1), 14);
        add(list, potion("POTION", "swiftness", 1), 14);
        add(list, potion("POTION", "fire_resistance", 1), 14);
        add(list, potion("POTION", "regeneration", 1), 10);
        return list;
    }

    public static List<Entry> legendary() {
        List<Entry> list = new ArrayList<>();
        item(list, "ENCHANTED_GOLDEN_APPLE", 1, 14);
        item(list, "TOTEM_OF_UNDYING", 1, 26);
        item(list, "NETHERITE_INGOT", 1, 14);
        item(list, "DIAMOND_BLOCK", 2, 20);
        item(list, "ELYTRA", 1, 8);
        item(list, "GOLDEN_APPLE", 8, 26);
        gear(list, "DIAMOND_HELMET", 16, "protection", 4, "unbreaking", 3, "mending", 1);
        gear(list, "DIAMOND_CHESTPLATE", 16, "protection", 4, "unbreaking", 3, "mending", 1);
        gear(list, "DIAMOND_LEGGINGS", 16, "protection", 4, "unbreaking", 3, "mending", 1);
        gear(list, "DIAMOND_BOOTS", 16, "protection", 4, "unbreaking", 3, "feather_falling", 4, "mending", 1);
        gear(list, "NETHERITE_HELMET", 10, "protection", 4, "unbreaking", 3);
        gear(list, "NETHERITE_CHESTPLATE", 8, "protection", 4, "unbreaking", 3);
        gear(list, "NETHERITE_LEGGINGS", 8, "protection", 4, "unbreaking", 3);
        gear(list, "NETHERITE_BOOTS", 10, "protection", 4, "unbreaking", 3, "feather_falling", 4);
        gear(list, "NETHERITE_SWORD", 10, "sharpness", 5, "unbreaking", 3, "fire_aspect", 2);
        gear(list, "NETHERITE_AXE", 8, "sharpness", 5, "unbreaking", 3);
        gear(list, "BOW", 12, "power", 5, "unbreaking", 3);
        gear(list, "TRIDENT", 8, "loyalty", 3, "unbreaking", 3);
        gear(list, "NETHERITE_PICKAXE", 8, "efficiency", 5, "unbreaking", 3, "fortune", 3);
        add(list, potion("SPLASH_POTION", "strength", 2), 16);
        add(list, potion("POTION", "regeneration", 1), 10);
        add(list, potion("POTION", "fire_resistance", 1), 12);
        return list;
    }

    private static void item(List<Entry> list, String material, int amount, double chance) {
        add(list, stack(material, amount), chance);
    }

    private static void gear(List<Entry> list, String material, double chance, Object... enchPairs) {
        Item stack = stack(material, 1);
        if (Items.isAir(stack)) {
            return;
        }
        Map<String, Integer> enchants = new LinkedHashMap<>();
        for (int i = 0; i + 1 < enchPairs.length; i += 2) {
            if (enchPairs[i] instanceof String key && enchPairs[i + 1] instanceof Integer level) {
                enchants.put(key, level);
            }
        }
        LootStacks.apply(stack, null, List.of(), enchants);
        add(list, stack, chance);
    }

    private static void add(List<Entry> list, Item item, double chance) {
        if (Items.isAir(item)) {
            return;
        }
        list.add(new Entry(item, chance));
    }

    private static Item stack(String material, int amount) {
        Item item = Items.item(material, Math.max(1, amount));
        return Items.isAir(item) ? null : item;
    }

    private static Item potion(String bottle, String type, int amount) {
        Item stack = stack(bottle, amount);
        if (stack == null) {
            return null;
        }
        stack.setCustomName("§b" + type.replace('_', ' '));
        return stack;
    }
}
