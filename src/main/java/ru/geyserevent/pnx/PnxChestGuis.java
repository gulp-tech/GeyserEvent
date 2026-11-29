package ru.geyserevent.pnx;

import org.cloudburstmc.protocol.bedrock.data.inventory.ContainerEnumName;
import org.cloudburstmc.protocol.bedrock.data.inventory.FullContainerName;
import org.cloudburstmc.protocol.bedrock.data.inventory.ItemData;
import org.cloudburstmc.protocol.bedrock.packet.InventoryContentPacket;
import org.cloudburstmc.protocol.bedrock.packet.InventorySlotPacket;
import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.block.Block;
import org.powernukkitx.blockentity.BlockEntity;
import org.powernukkitx.blockentity.BlockEntityChest;
import org.powernukkitx.blockentity.BlockEntitySpawnable;
import org.powernukkitx.inventory.BaseInventory;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.inventory.InventoryCloseEvent;
import org.powernukkitx.event.inventory.ItemStackRequestActionEvent;
import org.powernukkitx.event.player.PlayerQuitEvent;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Real world chest GUI. Bedrock ignores ContainerOpen until the chest block and
 * its BlockActor have arrived, so we place, spawn the tile, wait, then addWindow.
 */
public final class PnxChestGuis {

    private static final Map<UUID, Session> SESSIONS = new ConcurrentHashMap<>();
    private static final Map<FakeInventory, Pnx.MenuClick> CLICKS = new ConcurrentHashMap<>();
    private static boolean listenerBound;

    private PnxChestGuis() {
    }

    static void rememberClick(FakeInventory inventory, Pnx.MenuClick onClick) {
        if (inventory != null) {
            CLICKS.put(inventory, onClick);
        }
    }

    public static boolean isSessionInventory(Inventory inventory) {
        if (inventory == null) {
            return false;
        }
        for (Session session : SESSIONS.values()) {
            if (session.view == inventory) {
                return true;
            }
        }
        return false;
    }

    public static void open(Player player, FakeInventory source) {
        if (player == null || source == null || !player.isOnline()) {
            return;
        }
        Plugin plugin = plugin();
        if (plugin != null) {
            bindListener(plugin);
        }
        restore(player);
        Session session;
        try {
            session = placeChest(player, source);
        } catch (Throwable t) {
            try {
                player.sendMessage(ru.geyserevent.util.ColorUtil.color(
                        "&e┠ &cМеню: " + t.getClass().getSimpleName() + " " + String.valueOf(t.getMessage())));
            } catch (Throwable ignored) {
            }
            return;
        }
        if (session == null) {
            try {
                player.sendMessage(ru.geyserevent.util.ColorUtil.color(
                        "&e┠ &cНекуда поставить сундук меню."));
            } catch (Throwable ignored) {
            }
            return;
        }
        Runnable openIt = () -> {
            if (!player.isOnline() || SESSIONS.get(player.getUniqueId()) != session) {
                return;
            }
            try {
                if (openWindow(player, session)) {
                    return;
                }
            } catch (Throwable t) {
                try {
                    player.sendMessage(ru.geyserevent.util.ColorUtil.color(
                            "&e┠ &cМеню open: " + t.getMessage()));
                } catch (Throwable ignored) {
                }
            }
            try {
                player.sendMessage(ru.geyserevent.util.ColorUtil.color(
                        "&e┠ &fСундук меню над тобой — посмотри вверх и кликни."));
            } catch (Throwable ignored) {
            }
        };
        if (plugin != null) {
            Pnx.later(plugin, openIt, 12);
        } else {
            openIt.run();
        }
    }

    private static Session placeChest(Player player, FakeInventory source) {
        Level level = player.getLevel();
        if (level == null) {
            return null;
        }
        boolean wide = source.getSize() > 27;
        int[] spot = findSpot(level, player.getFloorX(), player.getFloorY(), player.getFloorZ(), wide);
        int x = spot[0];
        int y = spot[1];
        int z = spot[2];
        Block firstOld = copyBlock(level.getBlock(x, y, z));
        Block aboveOld = copyBlock(level.getBlock(x, y + 1, z));
        Block secondOld = wide ? copyBlock(level.getBlock(x + 1, y, z)) : null;
        putChest(level, x, y, z);
        if (wide) {
            putChest(level, x + 1, y, z);
        }
        clearAbove(level, x, y, z);
        if (wide) {
            clearAbove(level, x + 1, y, z);
        }
        BlockEntityChest chest = chestAt(level, x, y, z);
        if (chest == null) {
            Block at = level.getBlock(x, y, z);
            rollback(level, x, y, z, firstOld, aboveOld, wide, secondOld);
            throw new IllegalStateException("нет BlockEntity, блок=" + (at == null ? "null" : at.getId()));
        }
        try {
            chest.unpair();
        } catch (Throwable ignored) {
        }
        if (wide) {
            BlockEntityChest pair = chestAt(level, x + 1, y, z);
            if (pair != null) {
                try {
                    chest.pairWith(pair);
                    pair.pairWith(chest);
                } catch (Throwable ignored) {
                }
            }
        }
        try {
            chest.setName(source.getTitle() == null ? "" : source.getTitle());
        } catch (Throwable ignored) {
        }
        spawnTile(player, chest);
        Inventory view = chest.getInventory();
        if (view == null) {
            rollback(level, x, y, z, firstOld, aboveOld, wide, secondOld);
            return null;
        }
        fill(view, source);
        Session session = new Session(source, view, level, x, y, z, wide, firstOld, aboveOld, secondOld);
        SESSIONS.put(player.getUniqueId(), session);
        return session;
    }

    private static void putChest(Level level, int x, int y, int z) {
        Block chestBlock = Block.get("minecraft:chest");
        if (chestBlock == null) {
            throw new IllegalStateException("Block.get(chest) = null");
        }
        boolean ok = level.setBlock(x, y, z, chestBlock, true, true);
        if (!ok) {
            ok = level.setBlock(x, y, z, chestBlock, true, false);
        }
        if (!ok) {
            throw new IllegalStateException("setBlock вернул false @ " + x + " " + y + " " + z);
        }
    }

    private static void clearAbove(Level level, int x, int y, int z) {
        if (!isReplaceable(level.getBlock(x, y + 1, z))) {
            try {
                level.setBlock(x, y + 1, z, Block.get("minecraft:air"), true, true);
            } catch (Throwable ignored) {
            }
        }
    }

    private static void spawnTile(Player player, BlockEntityChest chest) {
        try {
            if (!(chest instanceof BlockEntitySpawnable spawnable)) {
                return;
            }
            if (player != null) {
                spawnable.spawnTo(player);
            } else {
                spawnable.spawnToAll();
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean openWindow(Player player, Session session) {
        allowContainers(player);
        fill(session.view, session.source);
        int src = countItems(session.source);
        int dst = countItems(session.view);
        try {
            if (session.view.getHolder() instanceof BlockEntityChest named) {
                named.setName(src + "/" + dst + " " + (session.source.getTitle() == null ? "" : session.source.getTitle()));
                spawnTile(player, named);
            }
        } catch (Throwable ignored) {
        }
        try {
            player.sendMessage(ru.geyserevent.util.ColorUtil.color(
                    "&e┠ &7меню " + src + " шт, сундук " + dst + " шт"));
        } catch (Throwable ignored) {
        }
        int windowId = -1;
        try {
            windowId = player.addWindow(session.view, null);
        } catch (Throwable ignored) {
            try {
                windowId = player.addWindow(session.view);
            } catch (Throwable ignored2) {
            }
        }
        if (windowId < 0) {
            try {
                windowId = player.getWindowId(session.view);
            } catch (Throwable ignored) {
            }
        }
        if (windowId < 0) {
            return false;
        }
        fill(session.view, session.source);
        pushContents(player, session.view);
        Plugin plugin = plugin();
        if (plugin != null) {
            for (int delay : new int[]{2, 8}) {
                Pnx.later(plugin, () -> {
                    if (!player.isOnline() || SESSIONS.get(player.getUniqueId()) != session) {
                        return;
                    }
                    fill(session.view, session.source);
                    pushContents(player, session.view);
                }, delay);
            }
        }
        return true;
    }

    private static void allowContainers(Player player) {
        try {
            player.getAdventureSettings().set(
                    org.powernukkitx.AdventureSettings.Type.OPEN_CONTAINERS, true);
            player.getAdventureSettings().update();
        } catch (Throwable ignored) {
        }
        try {
            java.lang.reflect.Field field = player.getClass().getDeclaredField("inventoryOpen");
            field.setAccessible(true);
            field.setBoolean(player, false);
        } catch (Throwable ignored) {
        }
        try {
            player.setFakeInventoryOpen(false);
        } catch (Throwable ignored) {
        }
        try {
            player.getTopWindow().ifPresent(top -> {
                try {
                    player.removeWindow(top);
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void pushContents(Player player, Inventory view) {
        try {
            int id = player.getWindowId(view);
            if (id < 0) {
                return;
            }
            java.util.List<ItemData> slots = new java.util.ArrayList<>();
            int size = view.getSize();
            for (int i = 0; i < size; i++) {
                slots.add(networkItem(view.getUnclonedItem(i)));
            }
            // Bedrock 1.26 BDS writes FullContainerName 0 (UNKNOWN), not LEVEL_ENTITY (7).
            sendContent(player, id, slots, ContainerEnumName.UNKNOWN);
            for (int i = 0; i < size; i++) {
                InventorySlotPacket slot = new InventorySlotPacket();
                slot.setContainerID(id);
                slot.setSlot(i);
                slot.setItem(slots.get(i));
                slot.setFullContainerName(new FullContainerName(ContainerEnumName.UNKNOWN, null));
                try {
                    slot.setStorageItem(ItemData.AIR);
                } catch (Throwable ignored) {
                }
                player.sendPacket(slot);
            }
        } catch (Throwable ignored) {
        }
    }

    private static ItemData networkItem(Item item) {
        if (item == null || item.isNull()) {
            return ItemData.AIR;
        }
        try {
            ItemData data = item.toNetwork();
            return data == null ? ItemData.AIR : data;
        } catch (Throwable ignored) {
            return ItemData.AIR;
        }
    }

    private static void sendContent(
            Player player,
            int id,
            java.util.List<ItemData> slots,
            ContainerEnumName name
    ) {
        InventoryContentPacket packet = new InventoryContentPacket();
        packet.setSlots(slots);
        packet.setContainerId(id);
        packet.setFullContainerName(new FullContainerName(name, null));
        try {
            packet.setStorageItem(ItemData.AIR);
        } catch (Throwable ignored) {
        }
        player.sendPacket(packet);
    }

    private static int countItems(Inventory view) {
        if (view == null) {
            return 0;
        }
        int n = 0;
        int size = view.getSize();
        for (int i = 0; i < size; i++) {
            Item item = view.getUnclonedItem(i);
            if (item != null && !item.isNull()) {
                n++;
            }
        }
        return n;
    }

    private static int[] findSpot(Level level, int px, int py, int pz, boolean wide) {
        int[] dys = {2, 3, 1, 4, 5, 0};
        int[] dxs = {0, 1, -1, 0, 0};
        int[] dzs = {0, 0, 0, 1, -1};
        for (int i = 0; i < dxs.length; i++) {
            int x = px + dxs[i];
            int z = pz + dzs[i];
            for (int dy : dys) {
                int y = py + dy;
                try {
                    if (y < level.getMinHeight() + 1 || y >= level.getMaxHeight() - 2) {
                        continue;
                    }
                } catch (Throwable ignored) {
                }
                if (isReplaceable(level.getBlock(x, y, z)) && isReplaceable(level.getBlock(x, y + 1, z))
                        && (!wide || (isReplaceable(level.getBlock(x + 1, y, z))
                        && isReplaceable(level.getBlock(x + 1, y + 1, z))))) {
                    return new int[]{x, y, z};
                }
            }
        }
        int y = py + 2;
        try {
            if (y >= level.getMaxHeight() - 2) {
                y = Math.max(level.getMinHeight() + 1, py - 1);
            }
        } catch (Throwable ignored) {
        }
        return new int[]{px, y, pz};
    }

    private static boolean isReplaceable(Block block) {
        return block == null || Pnx.isAir(block) || block.canBeReplaced();
    }

    private static BlockEntityChest chestAt(Level level, int x, int y, int z) {
        try {
            Block block = level.getBlock(x, y, z);
            if (block instanceof org.powernukkitx.block.BlockChest chestBlock) {
                try {
                    return chestBlock.getOrCreateBlockEntity();
                } catch (Throwable ignored) {
                    try {
                        BlockEntity be = chestBlock.getBlockEntity();
                        if (be instanceof BlockEntityChest chest) {
                            return chest;
                        }
                    } catch (Throwable ignored2) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            BlockEntity be = level.getBlockEntity(new Vector3(x, y, z));
            if (be instanceof BlockEntityChest chest) {
                return chest;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Block copyBlock(Block block) {
        if (block == null) {
            return Block.get("minecraft:air");
        }
        try {
            return block.clone();
        } catch (Throwable ignored) {
            try {
                return Block.get(block.getId());
            } catch (Throwable ignored2) {
                return Block.get("minecraft:air");
            }
        }
    }

    private static void fill(Inventory view, FakeInventory source) {
        int n = Math.min(view.getSize(), source.getSize());
        BlockEntityChest chest = null;
        try {
            if (view.getHolder() instanceof BlockEntityChest holder) {
                chest = holder;
            }
        } catch (Throwable ignored) {
        }
        for (int i = 0; i < n; i++) {
            Item item = source.getUnclonedItem(i);
            if (item == null || item.isNull()) {
                try {
                    item = source.getItem(i);
                } catch (Throwable ignored) {
                }
            }
            try {
                if (item == null || item.isNull()) {
                    if (view instanceof BaseInventory base) {
                        base.setItemInternal(i, Item.AIR);
                    } else {
                        view.clear(i);
                    }
                    if (chest != null) {
                        chest.setItem(i, Item.AIR);
                    }
                } else {
                    Item copy = item.clone();
                    if (view instanceof BaseInventory base) {
                        base.setItemInternal(i, copy);
                    } else {
                        view.setItem(i, copy);
                    }
                    if (chest != null) {
                        chest.setItem(i, copy);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        if (chest != null) {
            try {
                chest.saveNBT();
                chest.setDirty();
            } catch (Throwable ignored) {
            }
            spawnTile(null, chest);
        }
    }

    private static void rollback(Level level, int x, int y, int z, Block firstOld, Block aboveOld,
                                 boolean wide, Block secondOld) {
        try {
            if (firstOld != null) {
                level.setBlock(x, y, z, firstOld, true, true);
            }
        } catch (Throwable ignored) {
        }
        try {
            if (aboveOld != null) {
                level.setBlock(x, y + 1, z, aboveOld, true, true);
            }
        } catch (Throwable ignored) {
        }
        if (wide) {
            try {
                if (secondOld != null) {
                    level.setBlock(x + 1, y, z, secondOld, true, true);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    static void restore(Player player) {
        if (player == null) {
            return;
        }
        Session session = SESSIONS.remove(player.getUniqueId());
        if (session == null) {
            return;
        }
        try {
            if (player.isOnline() && player.getTopWindow().isPresent() && player.getTopWindow().get() == session.view) {
                player.removeWindow(session.view);
            }
        } catch (Throwable ignored) {
        }
        rollback(session.level, session.x, session.y, session.z, session.firstOld, session.aboveOld,
                session.wide, session.secondOld);
    }

    private static Plugin plugin() {
        try {
            return Server.getInstance().getPluginManager().getPlugin("GeyserEvent");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static synchronized void bindListener(Plugin plugin) {
        if (listenerBound || plugin == null) {
            return;
        }
        try {
            Server.getInstance().getPluginManager().registerEvents(new Events(), plugin);
            listenerBound = true;
        } catch (Throwable ignored) {
        }
    }

    private static int slotOf(ItemStackRequestActionEvent event) {
        try {
            Object action = event.getAction();
            for (String getter : new String[]{"getSource", "getDestination"}) {
                try {
                    Method method = action.getClass().getMethod(getter);
                    Object info = method.invoke(action);
                    if (info == null) {
                        continue;
                    }
                    Method slot = info.getClass().getMethod("getSlot");
                    Object value = slot.invoke(info);
                    if (value instanceof Number number) {
                        int n = number.intValue();
                        if (n >= 0 && n < 54) {
                            return n;
                        }
                    }
                } catch (NoSuchMethodException ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private record Session(
            FakeInventory source,
            Inventory view,
            Level level,
            int x,
            int y,
            int z,
            boolean wide,
            Block firstOld,
            Block aboveOld,
            Block secondOld
    ) {
    }

    public static final class Events implements Listener {

        @EventHandler(priority = EventPriority.LOWEST)
        public void onStack(ItemStackRequestActionEvent event) {
            Player player = event.getPlayer();
            if (player == null) {
                return;
            }
            Session session = SESSIONS.get(player.getUniqueId());
            if (session == null) {
                return;
            }
            event.setCancelled(true);
            int slot = slotOf(event);
            Pnx.MenuClick click = CLICKS.get(session.source);
            if (click != null && slot >= 0) {
                try {
                    click.click(player, slot, Item.AIR);
                } catch (Throwable ignored) {
                }
            }
            Session after = SESSIONS.get(player.getUniqueId());
            if (after == session) {
                fill(session.view, session.source);
            }
        }

        @EventHandler(priority = EventPriority.MONITOR)
        public void onClose(InventoryCloseEvent event) {
            Player player = event.getPlayer();
            if (player == null) {
                return;
            }
            Session session = SESSIONS.get(player.getUniqueId());
            if (session != null && event.getInventory() == session.view) {
                restore(player);
            }
        }

        @EventHandler
        public void onQuit(PlayerQuitEvent event) {
            restore(event.getPlayer());
        }
    }
}
