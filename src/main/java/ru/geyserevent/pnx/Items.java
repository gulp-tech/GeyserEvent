package ru.geyserevent.pnx;

import org.powernukkitx.block.Block;
import org.powernukkitx.item.Item;
import org.powernukkitx.item.enchantment.Enchantment;
import org.powernukkitx.nbt.tag.CompoundTag;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Item helpers that do not reference FakeInventory. Kept out of {@link Pnx}
 * so ECJ errors in menus cannot poison config/loot loading.
 */
public final class Items {

    private Items() {
    }

    public static boolean isAir(Item item) {
        return item == null || item.isNull() || item.getCount() <= 0 || Ids.isAir(item.getId());
    }

    public static boolean isAir(Block block) {
        return block == null || block.isAir() || Ids.isAir(block.getId());
    }

    public static Item item(String id) {
        return item(id, 1);
    }

    public static Item item(String id, int count) {
        if (Ids.isAir(id) || count <= 0) {
            return Item.AIR;
        }
        try {
            Item created = Item.get(Ids.id(id));
            if (created == null || created.isNull() || Ids.isAir(created.getId())) {
                return Item.AIR;
            }
            created.setCount(Math.max(1, count));
            return created;
        } catch (Throwable ignored) {
            return Item.AIR;
        }
    }

    public static Item fromConfig(Object raw) {
        if (raw instanceof Item stack && !isAir(stack)) {
            return stack.clone();
        }
        if (raw instanceof String name) {
            return item(name, 1);
        }
        if (!(raw instanceof Map<?, ?> map)) {
            return Item.AIR;
        }
        Object nested = map.get("item");
        if (nested != null && nested != raw) {
            Item fromNested = fromConfig(nested);
            if (!isAir(fromNested)) {
                Object amt = first(map, "amount", "count");
                if (amt instanceof Number n) {
                    fromNested.setCount(Math.max(1, n.intValue()));
                }
                return fromNested;
            }
        }
        Object type = first(map, "material", "type", "id");
        if (type == null) {
            return Item.AIR;
        }
        int amount = 1;
        Object amt = first(map, "amount", "count");
        if (amt instanceof Number n) {
            amount = Math.max(1, n.intValue());
        }
        Item created = item(String.valueOf(type), amount);
        if (isAir(created)) {
            return Item.AIR;
        }
        Object name = first(map, "name", "display-name", "display_name");
        if (name != null) {
            created.setCustomName(String.valueOf(name));
        }
        return created;
    }

    private static Object first(Map<?, ?> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key) && map.get(key) != null) {
                return map.get(key);
            }
        }
        return null;
    }

    public static Item item(Item template, int count) {
        if (isAir(template)) {
            return Item.AIR;
        }
        Item clone = template.clone();
        clone.setCount(Math.max(1, count));
        return clone;
    }

    public static Item named(Item item, String name, List<String> lore) {
        if (isAir(item)) {
            return item;
        }
        if (name != null && !name.isEmpty()) {
            item.setCustomName(name);
        }
        if (lore != null && !lore.isEmpty()) {
            item.setLore(lore.toArray(String[]::new));
        }
        return item;
    }

    public static Item appendLore(Item item, List<String> extra) {
        if (isAir(item) || extra == null || extra.isEmpty()) {
            return item;
        }
        List<String> lore = new ArrayList<>();
        String[] current = item.getLore();
        if (current != null) {
            lore.addAll(List.of(current));
        }
        lore.addAll(extra);
        item.setLore(lore.toArray(String[]::new));
        return item;
    }

    public static void enchant(Item item, Map<String, Integer> enchants) {
        if (isAir(item) || enchants == null || enchants.isEmpty()) {
            return;
        }
        for (Map.Entry<String, Integer> entry : enchants.entrySet()) {
            Enchantment enchantment;
            try {
                String key = Ids.id(entry.getKey());
                if (key.startsWith("minecraft:")) {
                    key = key.substring("minecraft:".length());
                }
                enchantment = Enchantment.getEnchantment(key);
            } catch (Throwable ignored) {
                continue;
            }
            if (enchantment == null) {
                continue;
            }
            int level = Math.max(1, entry.getValue() == null ? 1 : entry.getValue());
            try {
                item.addEnchantment(enchantment.setLevel(level, false));
            } catch (Throwable ignored) {
            }
        }
    }

    public static void tagItem(Item item, String key, String value) {
        if (isAir(item)) {
            return;
        }
        CompoundTag nbt = item.getOrCreateNbt();
        nbt.putString(key, value);
    }

    public static String itemTag(Item item, String key) {
        if (isAir(item) || item.getNbt() == null) {
            return null;
        }
        return item.getNbt().contains(key) ? item.getNbt().getString(key) : null;
    }
}
