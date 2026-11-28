package ru.geyserevent.shim;

import org.powernukkitx.item.Item;
import org.powernukkitx.item.enchantment.Enchantment;
import ru.geyserevent.pnx.Pnx;

import java.util.List;

/** Mutates a PNX item in place, matching Bukkit ItemMeta usage. */
public final class ItemMeta {

    private final Item item;

    private ItemMeta(Item item) {
        this.item = item;
    }

    public static ItemMeta of(Item item) {
        return item == null ? null : new ItemMeta(item);
    }

    public static boolean has(Item item) {
        return item != null && !Pnx.isAir(item) && item.getNbt() != null;
    }

    public void setDisplayName(String name) {
        if (item != null && name != null) {
            item.setCustomName(name);
        }
    }

    public boolean hasDisplayName() {
        String n = getDisplayName();
        return n != null && !n.isBlank();
    }

    public String getDisplayName() {
        return item == null ? null : item.getCustomName();
    }

    public void setLore(List<String> lore) {
        if (item == null) {
            return;
        }
        if (lore == null || lore.isEmpty()) {
            item.setLore();
        } else {
            item.setLore(lore.toArray(String[]::new));
        }
    }

    public List<String> getLore() {
        if (item == null || item.getLore() == null) {
            return List.of();
        }
        return List.of(item.getLore());
    }

    public void addEnchant(Enchantment enchantment, int level, boolean ignoreLevelRestriction) {
        if (item == null || enchantment == null) {
            return;
        }
        try {
            item.addEnchantment(enchantment.setLevel(Math.max(1, level), !ignoreLevelRestriction));
        } catch (Throwable ignored) {
        }
    }

    public void addItemFlags(ItemFlag... flags) {
        // Bedrock clients do not support Java hide-flags.
    }

    public void setUnbreakable(boolean unbreakable) {
        if (item == null) {
            return;
        }
        try {
            item.getOrCreateNbt().putBoolean("Unbreakable", unbreakable);
        } catch (Throwable ignored) {
        }
    }

    public void setCustomModelData(int data) {
        if (item == null) {
            return;
        }
        try {
            item.getOrCreateNbt().putInt("CustomModelData", data);
        } catch (Throwable ignored) {
        }
    }

    public PersistentDataContainer getPersistentDataContainer() {
        return PersistentDataContainer.ofItem(item);
    }

    public void apply() {
        // Item is mutated in place.
    }

    public Item getItem() {
        return item;
    }
}
