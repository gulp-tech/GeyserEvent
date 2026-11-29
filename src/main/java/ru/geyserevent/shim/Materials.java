package ru.geyserevent.shim;

import org.powernukkitx.item.Item;
import ru.geyserevent.pnx.Pnx;

/** Replacement for Bukkit Material.matchMaterial. */
public final class Materials {

    private Materials() {
    }

    public static String match(String name) {
        if (name == null || name.isBlank()) {
            return null;
        }
        String id = Pnx.id(name);
        try {
            Item item = Item.get(id);
            if (item != null && !item.isNull()) {
                return item.getId();
            }
        } catch (Throwable ignored) {
        }
        return id;
    }
}
