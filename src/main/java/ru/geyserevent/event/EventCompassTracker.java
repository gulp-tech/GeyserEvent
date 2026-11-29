package ru.geyserevent.event;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.inventory.HumanInventory;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.item.Item;
import org.powernukkitx.item.ItemLodestoneCompass;
import org.powernukkitx.level.Location;
import org.powernukkitx.nbt.tag.CompoundTag;
import org.powernukkitx.network.positiontracking.PositionTracking;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.pnx.Items;
import ru.geyserevent.pnx.Pnx;
import ru.geyserevent.util.ColorUtil;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Physical event locator: a tagged lodestone compass, one per player per event.
 * Vanilla {@code minecraft:compass} is never touched.
 */
public final class EventCompassTracker {

    public static final String TAG = "geyserevent:event_compass";
    public static final String OWNER_TAG = "geyserevent:event_compass_owner";

    private final GeyserEventPlugin plugin;
    private int generation;
    private boolean sessionActive;
    private final Set<UUID> issued = new HashSet<>();
    private final Set<UUID> consumed = new HashSet<>();

    public EventCompassTracker(GeyserEventPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isEventCompass(Item item) {
        if (Pnx.isAir(item) || isVanillaCompass(item)) {
            return false;
        }
        return Pnx.itemTag(item, TAG) != null;
    }

    public boolean isVanillaCompass(Item item) {
        if (item == null) {
            return false;
        }
        String id = item.getId();
        return id != null && "minecraft:compass".equals(id) && Pnx.itemTag(item, TAG) == null;
    }

    public boolean isActiveCompass(Item item, UUID playerId) {
        if (!isEventCompass(item) || playerId == null || !sessionActive) {
            return false;
        }
        String gen = Pnx.itemTag(item, TAG);
        String owner = Pnx.itemTag(item, OWNER_TAG);
        return String.valueOf(generation).equals(gen) && playerId.toString().equals(owner);
    }

    public boolean hasActiveCompass(Player player) {
        return player != null && findActiveSlot(player) >= 0;
    }

    public boolean wasIssued(UUID uuid) {
        return uuid != null && issued.contains(uuid);
    }

    public boolean wasConsumed(UUID uuid) {
        return uuid != null && consumed.contains(uuid);
    }

    public boolean isSessionActive() {
        return sessionActive;
    }

    public void beginSession(Location target) {
        generation++;
        sessionActive = true;
        issued.clear();
        consumed.clear();
        for (Player player : Pnx.players()) {
            stripAllEventCompasses(player);
        }
    }

    public void endSession() {
        sessionActive = false;
        issued.clear();
        consumed.clear();
        for (Player player : Pnx.players()) {
            stripAllEventCompasses(player);
        }
    }

    public boolean giveOnce(Player player, Location target, boolean announce) {
        if (player == null || !sessionActive || target == null) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        if (consumed.contains(uuid)) {
            return false;
        }
        if (hasActiveCompass(player)) {
            issued.add(uuid);
            return false;
        }
        if (issued.contains(uuid)) {
            return false;
        }
        Item compass = createCompass(player, target);
        if (Pnx.isAir(compass)) {
            return false;
        }
        HumanInventory inv = player.getInventory();
        Item[] leftover = inv.addItem(compass);
        if (leftover != null) {
            for (Item extra : leftover) {
                if (!Pnx.isAir(extra)) {
                    return false;
                }
            }
        }
        issued.add(uuid);
        if (announce) {
            player.sendMessage(ColorUtil.color("&e┠ &fВам выдан &#34D711локатор ивента&f. Не выбрасывайте — пропадёт."));
        }
        return true;
    }

    public void consumeFromPlayer(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        issued.add(uuid);
        consumed.add(uuid);
        stripAllEventCompasses(player);
    }

    public void purgeStale(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        HumanInventory inv = player.getInventory();
        boolean hadActive = false;
        for (int i = 0; i < inv.getSize(); i++) {
            Item item = inv.getItem(i);
            if (!isEventCompass(item)) {
                continue;
            }
            if (consumed.contains(uuid) || !isActiveCompass(item, uuid)) {
                inv.setItem(i, Item.AIR);
            } else {
                hadActive = true;
            }
        }
        Item off = inv.getItemInOffhand();
        if (isEventCompass(off)) {
            if (consumed.contains(uuid) || !isActiveCompass(off, uuid)) {
                inv.setItemInOffhand(Item.AIR);
            } else {
                hadActive = true;
            }
        }
        stripCursor(player, uuid);
        if (hadActive) {
            issued.add(uuid);
        } else if (issued.contains(uuid) && sessionActive) {
            consumed.add(uuid);
        }
    }

    public void retarget(Player player, Location target) {
        if (player == null || target == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        HumanInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            Item item = inv.getItem(i);
            if (isActiveCompass(item, uuid)) {
                bindTarget(item, target);
                inv.setItem(i, item);
            }
        }
        Item off = inv.getItemInOffhand();
        if (isActiveCompass(off, uuid)) {
            bindTarget(off, target);
            inv.setItemInOffhand(off);
        }
    }

    public boolean isHoldingActiveCompass(Player player) {
        if (player == null) {
            return false;
        }
        HumanInventory inv = player.getInventory();
        return isActiveCompass(inv.getItemInMainHand(), player.getUniqueId())
                || isActiveCompass(inv.getItemInOffhand(), player.getUniqueId());
    }

    private int findActiveSlot(Player player) {
        HumanInventory inv = player.getInventory();
        UUID uuid = player.getUniqueId();
        for (int i = 0; i < inv.getSize(); i++) {
            if (isActiveCompass(inv.getItem(i), uuid)) {
                return i;
            }
        }
        if (isActiveCompass(inv.getItemInOffhand(), uuid)) {
            return -2;
        }
        return -1;
    }

    private void stripAllEventCompasses(Player player) {
        HumanInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (isEventCompass(inv.getItem(i))) {
                inv.setItem(i, Item.AIR);
            }
        }
        if (isEventCompass(inv.getItemInOffhand())) {
            inv.setItemInOffhand(Item.AIR);
        }
        stripCursor(player, player.getUniqueId());
    }

    private void stripCursor(Player player, UUID uuid) {
        try {
            Inventory cursor = player.getCursorInventory();
            if (cursor == null) {
                return;
            }
            for (int i = 0; i < cursor.getSize(); i++) {
                Item item = cursor.getItem(i);
                if (isEventCompass(item) && (consumed.contains(uuid) || !isActiveCompass(item, uuid) || !sessionActive)) {
                    cursor.setItem(i, Item.AIR);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private Item createCompass(Player player, Location target) {
        Item item = Pnx.item("minecraft:lodestone_compass", 1);
        if (Pnx.isAir(item)) {
            item = Pnx.item("minecraft:compass", 1);
        }
        if (Pnx.isAir(item)) {
            return Item.AIR;
        }
        Items.named(item, ColorUtil.color("&e&lЛокатор ивента"), List.of(
                ColorUtil.color("&7Ведёт к текущему ивенту."),
                ColorUtil.color("&cПропадёт, если выбросить или продать.")
        ));
        Pnx.tagItem(item, TAG, String.valueOf(generation));
        Pnx.tagItem(item, OWNER_TAG, player.getUniqueId().toString());
        bindTarget(item, target);
        return item;
    }

    private void bindTarget(Item item, Location target) {
        if (item == null || target == null || target.getLevel() == null) {
            return;
        }
        try {
            if (item instanceof ItemLodestoneCompass lodestone) {
                lodestone.setTrackingPosition(new PositionTracking(
                        target.getLevel(), target.getX(), target.getY(), target.getZ()));
                return;
            }
        } catch (Throwable ignored) {
        }
        try {
            var service = Server.getInstance().getPositionTrackingService();
            if (service == null) {
                return;
            }
            int handle = service.addOrReusePosition(new PositionTracking(
                    target.getLevel(), target.getX(), target.getY(), target.getZ()));
            CompoundTag nbt = item.getOrCreateNbt();
            nbt.putInt("trackingHandle", handle);
        } catch (Throwable ignored) {
        }
    }
}
