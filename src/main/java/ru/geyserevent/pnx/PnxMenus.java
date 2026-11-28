package ru.geyserevent.pnx;

import org.powernukkitx.Player;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.fake.FakeInventoryType;
import org.powernukkitx.item.Item;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * FakeInventory GUI. Isolated from {@link Pnx} so a stub mismatch cannot
 * make ECJ abort every helper used during plugin enable.
 */
public final class PnxMenus {

    private PnxMenus() {
    }

    public static FakeInventory menu(String title, int size, BiConsumer<Player, Integer> onClick) {
        return menu(title, size, (player, slot, incoming) -> {
            if (onClick != null) {
                onClick.accept(player, slot);
            }
        });
    }

    public static FakeInventory menu(String title, int size, Pnx.MenuClick onClick) {
        int slots = size > 27 ? 54 : 27;
        FakeInventory inventory = new FakeInventory(FakeInventoryType.ENTITY, title == null ? "" : title, slots);
        inventory.setDefaultItemHandler((fake, slot, oldItem, newItem, event) -> {
            event.setCancelled(true);
            if (onClick != null) {
                Item incoming = newItem != null && !Items.isAir(newItem) ? newItem : Item.AIR;
                onClick.click(event.getPlayer(), slot, incoming);
            }
        });
        return inventory;
    }

    public static Item button(String id, String name, List<String> lore) {
        List<String> colored = new ArrayList<>();
        if (lore != null) {
            for (String line : lore) {
                colored.add(ru.geyserevent.util.ColorUtil.color(line));
            }
        }
        return Items.named(Items.item(id, 1), ru.geyserevent.util.ColorUtil.color(name), colored);
    }

    public static void open(Player player, FakeInventory inventory) {
        if (player != null && inventory != null) {
            player.addWindow(inventory);
        }
    }
}
