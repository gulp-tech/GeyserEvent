package ru.geyserevent.pnx;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.fake.FakeInventoryType;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Location;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * FakeInventory GUI. Isolated from {@link Pnx} so a stub mismatch cannot
 * make ECJ abort every helper used during plugin enable.
 *
 * <p>Bedrock cannot open a Java chest packet. PNX {@code CHEST} type places a
 * real-looking chest block ~2 blocks above the player (the Geyser default).
 * {@link FakeInventoryType#ENTITY} is the GeyserMC entity-container path:
 * an invisible {@code pnx:fake_inventory} holder, no world chest.</p>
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
        FakeInventoryType type = slots > 27 ? FakeInventoryType.DOUBLE_CHEST : FakeInventoryType.CHEST;
        FakeInventory inventory = new FakeInventory(type, title == null ? "" : title, slots);
        inventory.setDefaultItemHandler((fake, slot, oldItem, newItem, event) -> {
            event.setCancelled(true);
            if (onClick != null) {
                boolean fromPlayer = newItem != null && !Items.isAir(newItem);
                int clickSlot = fromPlayer ? -1 : slot;
                Item incoming = fromPlayer ? newItem : Item.AIR;
                onClick.click(event.getPlayer(), clickSlot, incoming);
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
        if (player == null || inventory == null || !player.isOnline()) {
            return;
        }
        // ChestMenu (IWareQ FakeInventories): just addWindow, no force-close.
        // forceClientCloseInventory() leaves inventoryOpen=true and addWindow returns -1.
        try {
            player.getTopWindow().ifPresent(top -> {
                if (top != inventory) {
                    player.removeWindow(top);
                }
            });
        } catch (Throwable ignored) {
        }
        Runnable show = () -> {
            if (!player.isOnline()) {
                return;
            }
            try {
                player.addWindow(inventory);
            } catch (Throwable ignored) {
            }
        };
        try {
            Server.getInstance().getScheduler().scheduleDelayedTask(show, 1);
        } catch (Throwable ignored) {
            show.run();
        }
    }

    /**
     * GeyserMC hides the dummy container entity (INVISIBLE + scale 0 + under the player)
     * so Bedrock still binds ContainerOpen to the actor id, without a chest in the world.
     */
    public static void hideFakeContainer(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        Level level = player.getLevel();
        if (level == null) {
            return;
        }
        Iterable<Entity> entities;
        try {
            List<Entity> nearby = level.getEntities(player, 16.0, false);
            entities = nearby != null ? nearby : List.of();
        } catch (Throwable ignored) {
            try {
                Entity[] all = level.getEntities();
                entities = all == null ? List.of() : List.of(all);
            } catch (Throwable ignored2) {
                return;
            }
        }
        Location bury = player.getLocation().clone();
        bury.setY(bury.getY() - 4.0);
        for (Entity entity : entities) {
            if (!isFakeContainer(entity)) {
                continue;
            }
            try {
                entity.setNameTag("");
                entity.setNameTagVisible(false);
                entity.setImmobile(true);
                entity.setScale(0.0f);
            } catch (Throwable ignored) {
            }
            setInvisibleFlag(entity);
            try {
                entity.teleport(bury);
            } catch (Throwable ignored) {
                try {
                    entity.setY(bury.getY());
                } catch (Throwable ignored2) {
                }
            }
        }
    }

    private static boolean isFakeContainer(Entity entity) {
        if (entity == null || entity.isClosed()) {
            return false;
        }
        String className = entity.getClass().getName();
        if (className.contains("EntityFakeInventory") || className.contains("FakeInventory")) {
            return true;
        }
        try {
            String id = entity.getIdentifier();
            return id != null && (id.contains("fake_inventory") || "pnx:fake_inventory".equals(id));
        } catch (Throwable ignored) {
            return false;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setInvisibleFlag(Entity entity) {
        try {
            Class<?> flags = Class.forName("org.cloudburstmc.protocol.bedrock.data.actor.ActorFlags");
            Object invisible = Enum.valueOf((Class<Enum>) flags, "INVISIBLE");
            Method method = entity.getClass().getMethod("setDataFlag", flags, boolean.class);
            method.invoke(entity, invisible, true);
        } catch (Throwable ignored) {
        }
    }
}
