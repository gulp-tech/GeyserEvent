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
        FakeInventory inventory = new GuiFakeInventory(type, title == null ? "" : title, slots);
        inventory.setDefaultItemHandler((fake, slot, oldItem, newItem, event) -> {
            event.setCancelled(true);
            if (onClick != null) {
                boolean fromPlayer = newItem != null && !Items.isAir(newItem);
                int clickSlot = fromPlayer ? -1 : slot;
                Item incoming = fromPlayer ? newItem : Item.AIR;
                onClick.click(event.getPlayer(), clickSlot, incoming);
            }
        });
        PnxChestGuis.rememberClick(inventory, onClick);
        return inventory;
    }

    public static Item button(String id, String name, List<String> lore) {
        List<String> colored = new ArrayList<>();
        if (lore != null) {
            for (String line : lore) {
                colored.add(ru.geyserevent.util.ColorUtil.color(line));
            }
        }
        Item stack = Items.item(id, 1);
        if (Items.isAir(stack)) {
            stack = Items.item("minecraft:chest", 1);
        }
        if (Items.isAir(stack)) {
            stack = Items.item("minecraft:stone", 1);
        }
        return Items.named(stack, ru.geyserevent.util.ColorUtil.color(name), colored);
    }

    public static void open(Player player, FakeInventory inventory) {
        if (player == null || inventory == null || !player.isOnline()) {
            return;
        }
        int windowId = -1;
        try {
            windowId = player.addWindow(inventory, null);
        } catch (Throwable ignored) {
            try {
                windowId = player.addWindow(inventory);
            } catch (Throwable ignored2) {
            }
        }
        if (windowId < 0) {
            try {
                player.sendMessage(ru.geyserevent.util.ColorUtil.color("&e┠ &cНе удалось открыть сундук меню."));
            } catch (Throwable ignored) {
            }
            return;
        }
        org.powernukkitx.plugin.Plugin plugin = null;
        try {
            plugin = Server.getInstance().getPluginManager().getPlugin("GeyserEvent");
        } catch (Throwable ignored) {
        }
        Runnable push = () -> {
            if (!player.isOnline()) {
                return;
            }
            try {
                inventory.sendContents(player);
            } catch (Throwable ignored) {
            }
            try {
                int size = inventory.getSize();
                for (int i = 0; i < size; i++) {
                    inventory.sendSlot(i, player);
                }
            } catch (Throwable ignored) {
            }
        };
        if (plugin != null) {
            try {
                Server.getInstance().getScheduler().scheduleDelayedTask(plugin, push, 8);
                return;
            } catch (Throwable ignored) {
            }
        }
        push.run();
    }

    private static void openAttempt(Player player, FakeInventory inventory, int attempt) {
        if (player == null || !player.isOnline() || inventory == null) {
            return;
        }
        int windowId = -1;
        try {
            windowId = player.addWindow(inventory);
        } catch (Throwable ignored) {
        }
        if (windowId >= 0) {
            // PNX FakeInventory waits ~5 ticks for ACK, then sendContents without
            // FullContainerName — Bedrock 1.21+ draws the titled chest empty.
            schedule(() -> pushContents(player, inventory), 8);
            return;
        }
        if (attempt >= 4) {
            return;
        }
        clearBlockingWindow(player, inventory);
        schedule(() -> openAttempt(player, inventory, attempt + 1), 2);
    }

    private static void schedule(Runnable task, int ticks) {
        try {
            Server.getInstance().getScheduler().scheduleDelayedTask(task, Math.max(1, ticks));
        } catch (Throwable ignored) {
            try {
                task.run();
            } catch (Throwable ignored2) {
            }
        }
    }

    private static void clearBlockingWindow(Player player, FakeInventory keep) {
        try {
            player.getTopWindow().ifPresent(top -> {
                if (top != keep) {
                    try {
                        player.removeWindow(top);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
        try {
            player.setFakeInventoryOpen(false);
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field field = player.getClass().getDeclaredField("inventoryOpen");
            field.setAccessible(true);
            field.setBoolean(player, false);
        } catch (Throwable ignored) {
        }
    }

    private static void pushContents(Player player, FakeInventory inventory) {
        if (player == null || !player.isOnline() || inventory == null) {
            return;
        }
        try {
            inventory.sendContents(player);
        } catch (Throwable ignored) {
        }
        try {
            int size = inventory.getSize();
            for (int i = 0; i < size; i++) {
                inventory.sendSlot(i, player);
            }
        } catch (Throwable ignored) {
        }
        sendContentPacket(player, inventory);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void sendContentPacket(Player player, FakeInventory inventory) {
        try {
            int windowId = player.getWindowId(inventory);
            if (windowId < 0) {
                return;
            }
            Class<?> pkClass = Class.forName("org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket");
            Object packet = pkClass.getConstructor().newInstance();
            Method getSlots = pkClass.getMethod("getSlots");
            List slots = (List) getSlots.invoke(packet);
            int size = inventory.getSize();
            for (int i = 0; i < size; i++) {
                Item item = inventory.getUnclonedItem(i);
                Object net = item.getClass().getMethod("toNetwork").invoke(item);
                slots.add(net);
            }
            boolean containerSet = false;
            for (String methodName : new String[]{"setContainerId", "setContainerID"}) {
                if (containerSet) {
                    break;
                }
                for (Class<?> arg : new Class<?>[]{int.class, byte.class}) {
                    try {
                        if (arg == byte.class) {
                            pkClass.getMethod(methodName, arg).invoke(packet, (byte) windowId);
                        } else {
                            pkClass.getMethod(methodName, arg).invoke(packet, windowId);
                        }
                        containerSet = true;
                        break;
                    } catch (NoSuchMethodException ignored) {
                    }
                }
            }
            try {
                Class<?> enumName = Class.forName("org.cloudburstmc.protocol.bedrock.data.inventory.ContainerEnumName");
                Class<?> fullName = Class.forName("org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName");
                Object type;
                try {
                    type = inventory.getContainerEnumName(0);
                } catch (Throwable ignored) {
                    type = Enum.valueOf((Class<Enum>) enumName, "LEVEL_ENTITY_CONTAINER");
                }
                Object name;
                try {
                    name = fullName.getConstructor(enumName, Integer.class).newInstance(type, Integer.valueOf(windowId));
                } catch (NoSuchMethodException e) {
                    name = fullName.getConstructor(enumName, Integer.class).newInstance(type, null);
                }
                pkClass.getMethod("setFullContainerName", fullName).invoke(packet, name);
            } catch (Throwable ignored) {
            }
            Class<?> bedrockPacket = Class.forName("org.cloudburstmc.protocol.bedrock.packet.BedrockPacket");
            try {
                player.getClass().getMethod("sendPacket", bedrockPacket).invoke(player, packet);
            } catch (NoSuchMethodException e) {
                player.getClass().getMethod("dataPacket", packet.getClass()).invoke(player, packet);
            }
        } catch (Throwable ignored) {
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
