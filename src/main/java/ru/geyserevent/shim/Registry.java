package ru.geyserevent.shim;

import org.powernukkitx.item.enchantment.Enchantment;

/** Tiny stand-in for Bukkit Registry.ENCHANTMENT / ATTRIBUTE. */
public final class Registry {

    public static final EnchantmentLookup ENCHANTMENT = new EnchantmentLookup();
    public static final AttributeLookup ATTRIBUTE = new AttributeLookup();

    private Registry() {
    }

    public static final class EnchantmentLookup {
        public Enchantment get(NamespacedKey key) {
            if (key == null) {
                return null;
            }
            try {
                return Enchantment.getEnchantment(key.getKey());
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    public static final class AttributeLookup {
        public Object get(NamespacedKey key) {
            return null;
        }
    }
}
