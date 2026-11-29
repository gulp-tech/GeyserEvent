package ru.geyserevent.util;

import ru.geyserevent.shim.*;

import org.powernukkitx.item.Item;
import org.powernukkitx.utils.ConfigSection;
import ru.geyserevent.config.PluginConfig;
import ru.geyserevent.pnx.Ids;
import ru.geyserevent.pnx.Items;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Сборка лута из конфига: имя, лор, чары. */
public final class LootStacks {

    private LootStacks() {
    }

    public static Item fromAlien(PluginConfig.AlienLootItem item, int amount) {
        if (item.customItem() != null && !Items.isAir(item.customItem())) {
            return Items.item(item.customItem(), Math.max(1, amount));
        }
        return build(item.material(), amount, item.displayName(), item.lore(), item.enchants());
    }

    public static Item build(String material, int amount, String name, List<String> lore, Map<String, Integer> enchants) {
        if (Ids.isAir(material)) {
            return Item.AIR;
        }
        Item stack = Items.item(material, Math.max(1, amount));
        apply(stack, name, lore, enchants);
        return stack;
    }

    public static void apply(Item stack, String name, List<String> lore, Map<String, Integer> enchants) {
        if (Items.isAir(stack)) {
            return;
        }
        Items.named(stack, name, lore);
        Items.enchant(stack, enchants);
    }

    public static void applyEnchants(Item stack, Map<String, Integer> enchants) {
        Items.enchant(stack, enchants);
    }

    public static Map<String, Integer> readEnchants(Object raw) {
        Map<String, Integer> out = new LinkedHashMap<>();
        if (raw instanceof ConfigSection section) {
            raw = section.getAllMap();
        }
        if (!(raw instanceof Map<?, ?> map)) {
            return out;
        }
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            int level;
            try {
                level = Integer.parseInt(String.valueOf(entry.getValue()));
            } catch (NumberFormatException ex) {
                continue;
            }
            out.put(String.valueOf(entry.getKey()), level);
        }
        return out;
    }
}
