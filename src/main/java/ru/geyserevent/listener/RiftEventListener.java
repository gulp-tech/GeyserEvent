package ru.geyserevent.listener;

import ru.geyserevent.shim.*;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.entity.EntityLiving;

import ru.geyserevent.pnx.Pnx;
import org.powernukkitx.Server;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Sound;
import org.powernukkitx.block.Block;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.Player;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.event.block.BlockExplodeEvent;
import org.powernukkitx.event.block.BlockFromToEvent;
import org.powernukkitx.event.block.BlockPlaceEvent;
import org.powernukkitx.event.entity.EntityBlockChangeEvent;
import org.powernukkitx.event.entity.EntityDamageByEntityEvent;
import org.powernukkitx.event.entity.EntityDamageEvent;
import org.powernukkitx.event.entity.EntityDeathEvent;
import org.powernukkitx.event.entity.EntityExplodeEvent;
import org.powernukkitx.event.entity.EntityLevelChangeEvent;
import org.powernukkitx.event.entity.EntityPortalEnterEvent;
import org.powernukkitx.event.entity.EntityTransformEvent;
import org.powernukkitx.event.entity.EntityVehicleEnterEvent;
import org.powernukkitx.event.entity.ExplosionPrimeEvent;
import org.powernukkitx.event.entity.ItemSpawnEvent;
import org.powernukkitx.event.entity.CreatureSpawnEvent;
import org.powernukkitx.event.entity.EntityTeleportEvent;
import org.powernukkitx.event.entity.ProjectileHitEvent;
import org.powernukkitx.event.player.PlayerChangeArmorStandEvent;
import org.powernukkitx.event.player.PlayerDeathEvent;
import org.powernukkitx.event.player.PlayerInteractEvent.Action;
import org.powernukkitx.event.inventory.InventoryMoveItemEvent;
import org.powernukkitx.event.inventory.InventoryOpenEvent;
import org.powernukkitx.event.inventory.InventoryPickupItemEvent;
import org.powernukkitx.event.player.PlayerDropItemEvent;
import org.powernukkitx.event.level.ChunkLoadEvent;
import org.powernukkitx.inventory.ChestInventory;
import org.powernukkitx.inventory.DoubleChestInventory;
import org.powernukkitx.inventory.HumanEnderChestInventory;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.inventory.InventoryHolder;
import org.powernukkitx.inventory.ShulkerBoxInventory;
import org.powernukkitx.inventory.TradeInventory;
import org.powernukkitx.entity.item.EntityTnt;
import org.powernukkitx.entity.projectile.EntityProjectile;
import org.powernukkitx.level.format.IChunk;
import org.powernukkitx.event.player.PlayerCommandPreprocessEvent;
import org.powernukkitx.event.player.PlayerFishEvent;
import org.powernukkitx.event.player.PlayerInteractEntityEvent;
import org.powernukkitx.event.player.PlayerInteractEvent;
import org.powernukkitx.event.player.PlayerJoinEvent;
import org.powernukkitx.event.player.PlayerKickEvent;
import org.powernukkitx.event.player.PlayerMoveEvent;
import org.powernukkitx.event.player.PlayerQuitEvent;
import org.powernukkitx.event.player.PlayerTeleportEvent;
import org.powernukkitx.event.player.PlayerToggleSneakEvent;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.event.EventType;
import ru.geyserevent.event.InfernalRiftManager;
import ru.geyserevent.excavation.BrushTier;
import ru.geyserevent.mine.AncientMineManager;
import ru.geyserevent.util.ColorUtil;
import ru.geyserevent.wind.GravityHoardManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Слушатель событий ивентов «Адский Разлом», «Пляжные Раскопки» и «Котёл Алхимика».
 */
public class RiftEventListener implements Listener {

    private final GeyserEventPlugin plugin;
    private final Map<UUID, Long> portalMessageCooldown = new HashMap<>();
    private final Map<UUID, Long> brushStrokeCooldown = new HashMap<>();
    private final Map<UUID, Long> villagerClickCooldown = new HashMap<>();

    /**
     * Кулдаун проверки зоны ивента из PlayerMoveEvent (событие приходит ~20 раз в секунду,
     * поэтому проверку инвентаря делаем не чаще 4 раз в секунду).
     */
    private final Map<UUID, Long> zoneCheckCooldown = new HashMap<>();
    private final Map<String, Integer> blockExcavationStep = new HashMap<>();
    /** HyperTNT explosive radius 15 — запас, чтобы TNT снаружи не снёс схему. */
    private static final int CUSTOM_BLAST_REACH = 16;

    public RiftEventListener(GeyserEventPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getBrushLootManager().removeAllEventBrushes(player);
        if (plugin.getNewYearEventManager() != null) {
            plugin.getNewYearEventManager().sanitizePlayer(player);
        }
        Pnx.removeEffect(player, "GLOWING".toLowerCase());
        if (plugin.getAncientMineManager() != null) {
            plugin.getAncientMineManager().rescueIfBuried(player);
            Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> {
                if (player.isOnline()) {
                    plugin.getAncientMineManager().rescueIfBuried(player);
                }
            }, 10);
            Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> {
                if (player.isOnline()) {
                    plugin.getAncientMineManager().rescueIfBuried(player);
                }
            }, 40);
        }
        if (plugin.getRiftManager().isActive()) {
            Bukkit.getScheduler().scheduleDelayedTask(plugin, () ->
                    plugin.getRiftManager().updateEventBossBar(), (int) 10L
            );
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        IChunk chunk = event.getChunk();
        if (chunk == null || event.getLevel() == null) {
            return;
        }
        var loaded = event.getLevel().getChunkEntities(chunk.getX(), chunk.getZ());
        if (loaded == null || loaded.isEmpty()) {
            return;
        }
        java.util.List<Entity> entities = new java.util.ArrayList<>(loaded.values());
        if (plugin.getAncientMineManager() != null) {
            plugin.getAncientMineManager().onChunkEntitiesLoaded(event.getLevel(), chunk.getX(), chunk.getZ(), entities);
        }
        if (plugin.getRiftManager() != null) {
            plugin.getRiftManager().purgeStaleEventEntities(entities);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        if (from.getFloorX() == to.getFloorX()
                && from.getFloorY() == to.getFloorY()
                && from.getFloorZ() == to.getFloorZ()) {
            return;
        }
        if (plugin.getMinerBackpackManager() != null) {
            plugin.getMinerBackpackManager().onPlayerMovedOrTeleported(event.getPlayer());
        }
        // Оптимизация: PlayerMoveEvent срабатывает ~20 раз в секунду на игрока, поэтому
        // проверку зоны (обход инвентаря) делаем не чаще 4 раз в секунду.
        Player player = event.getPlayer();
        long now = System.currentTimeMillis();
        Long lastZoneCheck = zoneCheckCooldown.get(player.getUniqueId());
        if (lastZoneCheck == null || now - lastZoneCheck >= 250L) {
            zoneCheckCooldown.put(player.getUniqueId(), now);
            plugin.getRiftManager().enforceBrushZoneForPlayer(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerToggleSneak(PlayerToggleSneakEvent event) {
        if (plugin.getMinerBackpackManager() != null) {
            plugin.getMinerBackpackManager().onPlayerMovedOrTeleported(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChangedWorld(EntityLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (plugin.getMinerBackpackManager() != null) {
            plugin.getMinerBackpackManager().onPlayerMovedOrTeleported(player);
        }
        if (plugin.getAncientMineManager() != null) {
            plugin.getAncientMineManager().verifyBlacksmithFromEvent();
        }
        plugin.getRiftManager().handlePlayerChangedWorld(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> {
            if (plugin.getMinerBackpackManager() != null) {
                plugin.getMinerBackpackManager().onPlayerMovedOrTeleported(player);
            }
            if (plugin.getAncientMineManager() != null) {
                plugin.getAncientMineManager().verifyBlacksmithFromEvent();
            }
            plugin.getRiftManager().enforceBrushZoneForPlayer(player);
        }, (int) 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        plugin.getBrushLootManager().removeAllEventBrushes(player);
        if (plugin.getMinerBackpackManager() != null) {
            plugin.getMinerBackpackManager().removeAllMineOresAndGeodes(player);
            plugin.getMinerBackpackManager().removeVisualBackpack(player);
        }
        Pnx.removeEffect(player, "GLOWING".toLowerCase());
        brushStrokeCooldown.remove(player.getUniqueId());
        villagerClickCooldown.remove(player.getUniqueId());
        zoneCheckCooldown.remove(player.getUniqueId());
        portalMessageCooldown.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerKick(PlayerKickEvent event) {
        Player player = event.getPlayer();
        plugin.getBrushLootManager().removeAllEventBrushes(player);
        if (plugin.getMinerBackpackManager() != null) {
            plugin.getMinerBackpackManager().removeAllMineOresAndGeodes(player);
            plugin.getMinerBackpackManager().removeVisualBackpack(player);
        }
        Pnx.removeEffect(player, "GLOWING".toLowerCase());
        brushStrokeCooldown.remove(player.getUniqueId());
        villagerClickCooldown.remove(player.getUniqueId());
        zoneCheckCooldown.remove(player.getUniqueId());
        portalMessageCooldown.remove(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (plugin.getMinerBackpackManager() != null) {
            plugin.getMinerBackpackManager().removeVisualBackpack(player);
        }
        // Кисточки и реагенты временных ивентов удаляются при смерти,
        // НО руды и жеоды из «Шахты Древних» ВЫПАДАЮТ НА ПОЛ!
        java.util.List<Item> drops = new java.util.ArrayList<>();
        boolean hadCompass = false;
        if (event.getDrops() != null) {
            for (Item item : event.getDrops()) {
                if (item != null && plugin.getRiftManager().getEventCompassTracker().isEventCompass(item)) {
                    hadCompass = true;
                    continue;
                }
                if (item != null && !plugin.getBrushLootManager().isTemporaryEventItem(item)) {
                    drops.add(item);
                }
            }
        }
        if (plugin.getMinerBackpackManager() != null) {
            plugin.getMinerBackpackManager().dropAllMineItemsOnDeath(player, drops);
        }
        event.setDrops(drops.toArray(new Item[0]));
        if (hadCompass) {
            plugin.getRiftManager().getEventCompassTracker().consumeFromPlayer(player);
        }
    }

    /**
     * Подбор предметов с пола:
     * 1) Руды и жеоды из «Шахты Древних» проверяются по вместимости Шахтёрского Рюкзака (15..160 ед.).
     * 2) Кисточки и реагенты временных ивентов можно поднимать максимум до 3 штук.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPickupItem(InventoryPickupItemEvent event) {
        EntityItem entityItem = event.getItem();
        if (entityItem == null) {
            return;
        }
        Item stack = entityItem.getItem();
        if (plugin.getRiftManager().getEventCompassTracker().isEventCompass(stack)) {
            event.setCancelled(true);
            Pnx.remove(entityItem);
            return;
        }
        var backpackMgr = plugin.getMinerBackpackManager();
        Player player = null;
        InventoryHolder holder = event.getInventory() == null ? null : event.getInventory().getHolder();
        if (holder instanceof Player p) {
            player = p;
        }

        if (backpackMgr != null && backpackMgr.isMineOreOrGeode(stack)) {
            if (player == null) {
                event.setCancelled(true);
                return;
            }
            if (!backpackMgr.canPickupMineItem(player, stack)) {
                event.setCancelled(true);
                return;
            }
            backpackMgr.notifyMineItemPickedUp(player, stack.getCount());
            return;
        }

        if (plugin.getNewYearEventManager() != null && plugin.getNewYearEventManager().isGift(stack)) {
            if (plugin.getNewYearEventManager().isSpentGift(stack) || player == null) {
                event.setCancelled(true);
                Pnx.remove(entityItem);
                return;
            }
            plugin.getNewYearEventManager().stampGiftId(stack);
        }

        if (plugin.getBrushLootManager().isTemporaryEventItem(stack)) {
            if (player == null) {
                event.setCancelled(true);
                return;
            }
            int currentBrushes = plugin.getBrushLootManager().countPlayerBrushes(player);
            if (currentBrushes >= 3) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onGiftHopper(InventoryMoveItemEvent event) {
        if (plugin.getRiftManager().getEventCompassTracker().isEventCompass(event.getItem())) {
            event.setCancelled(true);
            if (event.getSource() instanceof Player player) {
                plugin.getRiftManager().getEventCompassTracker().consumeFromPlayer(player);
            }
            return;
        }
        if (plugin.getNewYearEventManager() != null && plugin.getNewYearEventManager().isGift(event.getItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEventCompassDrop(PlayerDropItemEvent event) {
        Item item = event.getItem();
        if (!plugin.getRiftManager().getEventCompassTracker().isEventCompass(item)) {
            return;
        }
        event.setCancelled(true);
        plugin.getRiftManager().getEventCompassTracker().consumeFromPlayer(event.getPlayer());
        event.getPlayer().sendMessage(ColorUtil.color("&e┠ &cЛокатор исчез."));
    }

    public void onInventoryClickRemoved() {
    }

    public void onInventoryDragRemoved() {
        // no-op: PNX menus cancel clicks inside FakeInventory handlers
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onRazlomCommand(PlayerCommandPreprocessEvent event) {
        String message = event.getMessage();
        if (message == null || message.isBlank()) {
            return;
        }
        String raw = message.trim();
        if (raw.startsWith("/")) {
            raw = raw.substring(1).trim();
        }
        String[] parts = raw.split("\\s+");
        if (parts.length == 0) {
            return;
        }
        String cmd = parts[0].toLowerCase(Locale.ROOT);
        int colon = cmd.indexOf(':');
        if (colon >= 0) {
            cmd = cmd.substring(colon + 1);
        }
        if (!cmd.equals("razlom") && !cmd.equals("rift") && !cmd.equals("geyserevent")
                && !cmd.equals("infernalrift") && !cmd.equals("minemenu") && !cmd.equals("cauldronmenu")
                && !cmd.equals("mmenu") && !cmd.equals("cmenu")) {
            return;
        }
        event.setCancelled(true);
        Player player = event.getPlayer();
        String[] args = parts.length == 1 ? new String[0] : java.util.Arrays.copyOfRange(parts, 1, parts.length);
        ru.geyserevent.command.RiftCommand admin = plugin.getRiftCommand();
        if (admin == null) {
            player.sendMessage(ColorUtil.color("&e┠ &cGeyserEvent ещё не готов."));
            return;
        }
        org.powernukkitx.command.Command command = null;
        try {
            Object rawCommand = plugin.getCommand("rift");
            if (rawCommand == null) {
                rawCommand = plugin.getCommand(cmd);
            }
            if (rawCommand instanceof org.powernukkitx.command.Command found) {
                command = found;
            }
        } catch (Throwable ignored) {
        }
        admin.onCommand(player, command, cmd, args);
    }

    /**
     * Запрет команд /ah sell и /ah sellinv, когда кисточка, реагент, жеода или руда в инвентаре.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        Item mainHand = player.getInventory().getItemInMainHand();
        Item offHand = player.getInventory().getItemInOffhand();
        boolean holdingEventItem = plugin.getBrushLootManager().getBrushTier(mainHand) != null
                || plugin.getBrushLootManager().getBrushTier(offHand) != null
                || plugin.getBrushLootManager().hasAnyEventBrush(player)
                || plugin.getBrushLootManager().isFishingRod(mainHand)
                || plugin.getBrushLootManager().isFishingRod(offHand)
                || plugin.getBrushLootManager().countPlayerFishingRods(player) > 0
                || (plugin.getMinerBackpackManager() != null
                && plugin.getMinerBackpackManager().countCarriedMineItems(player) > 0)
                || (plugin.getNewYearEventManager() != null && plugin.getNewYearEventManager().hasAnyGift(player))
                || plugin.getRiftManager().getEventCompassTracker().hasActiveCompass(player);

        if (!holdingEventItem) {
            return;
        }

        String raw = event.getMessage().trim().toLowerCase(Locale.ROOT);
        if (raw.startsWith("/")) {
            raw = raw.substring(1).trim();
        }
        String[] parts = raw.split("\\s+");
        if (parts.length == 0) {
            return;
        }
        String baseCmd = parts[0];
        int colonIdx = baseCmd.indexOf(':');
        if (colonIdx >= 0) {
            baseCmd = baseCmd.substring(colonIdx + 1);
        }

        boolean isAhCommand = baseCmd.equals("ah") || baseCmd.equals("auc") || baseCmd.equals("auction")
                || baseCmd.equals("auctions") || baseCmd.equals("ca") || baseCmd.equals("crazyauctions");
        if (isAhCommand && parts.length >= 2) {
            String sub = parts[1];
            if (sub.startsWith("sell") || sub.equals("s") || sub.equals("bid")) {
                event.setCancelled(true);
                if (plugin.getRiftManager().getEventCompassTracker().hasActiveCompass(player)) {
                    plugin.getRiftManager().getEventCompassTracker().consumeFromPlayer(player);
                    player.sendMessage(ColorUtil.color("&e┠ &cЛокатор нельзя продать — он исчез."));
                } else {
                    player.sendMessage(ColorUtil.color("&e┠ &cНельзя использовать /ah sell с предметом ивента в инвентаре!"));
                }
            }
        } else if (baseCmd.equals("ahsell") || baseCmd.equals("sellinv")) {
            event.setCancelled(true);
            if (plugin.getRiftManager().getEventCompassTracker().hasActiveCompass(player)) {
                plugin.getRiftManager().getEventCompassTracker().consumeFromPlayer(player);
                player.sendMessage(ColorUtil.color("&e┠ &cЛокатор нельзя продать — он исчез."));
            } else {
                player.sendMessage(ColorUtil.color("&e┠ &cНельзя использовать эту команду с предметом ивента в инвентаре!"));
            }
        }
    }

    /**
     * Клик по 2-метровому Жителю-Археологу, Магистру Алхимику или Древнему Кузнецу (ПКМ / ЛКМ).
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArmorStandManipulate(PlayerChangeArmorStandEvent event) {
        if (plugin.getNewYearEventManager() != null && (
                plugin.getNewYearEventManager().isGift(event.getItem())
                || plugin.getNewYearEventManager().isHoldingGift(event.getPlayer()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        Inventory openedInv = event.getInventory();
        if (openedInv instanceof TradeInventory
                && plugin.getAncientMineManager() != null
                && plugin.getAncientMineManager().isPlayerInsideMineZone(player.getLocation())) {
            event.setCancelled(true);
            triggerBlacksmithClickDebounced(player);
            return;
        }
        GravityHoardManager windChest = plugin.getGravityHoardManager();
        if (windChest != null && windChest.isActive()) {
            InventoryHolder holder = openedInv.getHolder();
            Block chestBlock = holderBlock(holder);
            if (chestBlock != null && windChest.isEventChest(chestBlock)
                    && windChest.handleChestClick(player)) {
                event.setCancelled(true);
            }
        }
        if (plugin.getNewYearEventManager() != null) {
            InventoryHolder holder = openedInv.getHolder();
            if (holder != null && holder.getClass().getSimpleName().equals("GiftExchangeHolder")) {
                return;
            }
            if (plugin.getNewYearEventManager().isHoldingGift(player)
                    || plugin.getNewYearEventManager().isGift(Pnx.cursorItem(player))) {
                if (openedInv instanceof ShulkerBoxInventory
                        || openedInv instanceof ChestInventory
                        || openedInv instanceof DoubleChestInventory
                        || openedInv instanceof HumanEnderChestInventory
                        || openedInv.getSize() == 27) {
                    event.setCancelled(true);
                    Bukkit.getScheduler().scheduleTask(plugin, () -> closeEventGiftGui(player));
                    return;
                }
            }
            if (plugin.getNewYearEventManager().isActive()) {
                Block holderBlock = holderBlock(holder);
                if (holderBlock != null && openedInv instanceof ShulkerBoxInventory
                        && plugin.getNewYearEventManager().isEventShulker(holderBlock)) {
                    event.setCancelled(true);
                } else if (holderBlock != null
                        && plugin.getNewYearEventManager().isProtectedBlock(holderBlock.getLocation())) {
                    event.setCancelled(true);
                }
            }
        }
    }

    private Block holderBlock(InventoryHolder holder) {
        if (holder instanceof org.powernukkitx.blockentity.BlockEntity be) {
            return be.getBlock();
        }
        return null;
    }

    private void closeEventGiftGui(Player player) {
        if (player == null || !player.isOnline() || plugin.getNewYearEventManager() == null) {
            return;
        }
        if (!plugin.getNewYearEventManager().isHoldingGift(player)
                && !plugin.getNewYearEventManager().isGift(Pnx.cursorItem(player))) {
            return;
        }
        player.getTopWindow().ifPresent(top -> {
            InventoryHolder holder = top.getHolder();
            if (holder != null && holder.getClass().getSimpleName().equals("GiftExchangeHolder")) {
                return;
            }
            player.forceClientCloseInventory();
        });
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerInteractEntity(PlayerInteractEntityEvent event) {
        if (plugin.getNewYearEventManager() != null && plugin.getNewYearEventManager().isHoldingGift(event.getPlayer())) {
            event.setCancelled(true);
            return;
        }
        Entity clicked = event.getEntity();
        if (plugin.getAncientMineManager() != null && plugin.getAncientMineManager().isBlacksmithNpc(clicked)) {
            event.setCancelled(true);
            triggerBlacksmithClickDebounced(event.getPlayer());
            return;
        }
        if (plugin.getRiftManager().isExcavationVillager(clicked)) {
            event.setCancelled(true);
            triggerVillagerClickDebounced(event.getPlayer());
            return;
        }
        if (plugin.getFishingEventManager() != null && plugin.getFishingEventManager().isFisherman(clicked)) {
            event.setCancelled(true);
            triggerFishingNpcClickDebounced(event.getPlayer());
        }
    }

    private void triggerFishingNpcClickDebounced(Player player) {
        long now = System.currentTimeMillis();
        long last = villagerClickCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 400L) {
            return;
        }
        villagerClickCooldown.put(player.getUniqueId(), now);
        if (plugin.getFishingEventManager() != null) {
            plugin.getFishingEventManager().handleNpcClick(player);
        }
    }

    private void triggerBlacksmithClickDebounced(Player player) {
        long now = System.currentTimeMillis();
        long last = villagerClickCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 250L) {
            return;
        }
        villagerClickCooldown.put(player.getUniqueId(), now);
        Bukkit.getScheduler().scheduleTask(plugin, () -> {
            if (player.isOnline() && plugin.getAncientMineManager() != null) {
                plugin.getAncientMineManager().handleBlacksmithInteract(player);
            }
        });
    }

    private void triggerVillagerClickDebounced(Player player) {
        long now = System.currentTimeMillis();
        long last = villagerClickCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 250L) {
            return;
        }
        villagerClickCooldown.put(player.getUniqueId(), now);
        plugin.getRiftManager().handleVillagerInteraction(player);
    }

    /**
     * Обработка кликов по блокам в ивентах «Шахта Древних», «Пляжные Раскопки» и «Котёл Алхимика».
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteractBlock(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (plugin.getNewYearEventManager() != null && plugin.getNewYearEventManager().isHoldingGift(event.getPlayer())
                && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK
                || action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK)) {
            event.setCancelled(true);
            event.setCancelled(true);
            event.setCancelled(true);
            Player holder = event.getPlayer();
            Bukkit.getScheduler().scheduleTask(plugin, () -> closeEventGiftGui(holder));
            return;
        }
        if ((action == Action.RIGHT_CLICK_BLOCK || action == Action.LEFT_CLICK_BLOCK)
                && event.getBlock() != null
                && plugin.getNewYearEventManager() != null
                && plugin.getNewYearEventManager().handleStructureClick(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
            return;
        }
        if (action != Action.RIGHT_CLICK_BLOCK && action != Action.LEFT_CLICK_BLOCK) {
            return;
        }
        Block block = event.getBlock();
        if (block == null) {
            return;
        }

        if (plugin.getFishingEventManager() != null
                && plugin.getFishingEventManager().handleBoothInteract(event.getPlayer(), block)) {
            event.setCancelled(true);
            return;
        }

        InfernalRiftManager nearbyNpc = plugin.getRiftManager();
        if (nearbyNpc != null && nearbyNpc.isActive()
                && (nearbyNpc.getActiveEventType() == EventType.BEACH_EXCAVATION
                || nearbyNpc.getActiveEventType() == EventType.ALCHEMIST_CAULDRON)) {
            org.powernukkitx.entity.EntityLiving npc = nearbyNpc.getExcavationVillagerEntity();
            if (npc != null && npc.getLocation().distanceSquared(block.getLocation()) <= 12.25) {
                event.setCancelled(true);
                triggerVillagerClickDebounced(event.getPlayer());
                return;
            }
        }

        // Постоянный ивент «Шахта Древних» (0 ~ 0): клик по наковальне/кузнице в центре раскалывает жеоду
        if (plugin.getAncientMineManager() != null && plugin.getAncientMineManager().isInsideMineTerritory(block.getLocation())) {
            String m = block.getId();
            if (Pnx.idEq(m, "minecraft:anvil") || Pnx.idEq(m, "minecraft:chipped_anvil") || Pnx.idEq(m, "minecraft:damaged_anvil")
                    || Pnx.idEq(m, "minecraft:smithing_table") || Pnx.idEq(m, "minecraft:blast_furnace")) {
                event.setCancelled(true);
                triggerBlacksmithClickDebounced(event.getPlayer());
                return;
            }
        }

        // Призывные ивенты: ПКМ по алтарю призывает босса (отсчёт summon.wait-seconds)
        if (action == Action.RIGHT_CLICK_BLOCK && plugin.getSummonAltarManager() != null
                && plugin.getSummonAltarManager().findAltar(block.getLocation()) != null) {
            event.setCancelled(true);
            String msg = plugin.getSummonAltarManager().tryStartRitual(event.getPlayer(), block);
            if (msg != null) {
                event.getPlayer().sendMessage(msg);
            }
            return;
        }

        if (action == Action.RIGHT_CLICK_BLOCK) {
            GravityHoardManager windChest = plugin.getGravityHoardManager();
            if (windChest != null && windChest.isActive() && windChest.isEventChest(block)) {
                if (windChest.handleChestClick(event.getPlayer())) {
                    event.setCancelled(true);
                    event.setCancelled(true);
                    event.setCancelled(true);
                }
                return;
            }
        }

        InfernalRiftManager manager = plugin.getRiftManager();
        if (!manager.isActive()) {
            return;
        }

        if (manager.getActiveEventType() == EventType.BEACH_EXCAVATION) {
            if (plugin.getBeachSchematicManager().isExcavatableBeachSand(block)) {
                if (tryExcavateSandStroke(event.getPlayer(), block)) {
                    event.setCancelled(true);
                }
            }
        } else if (manager.getActiveEventType() == EventType.ALCHEMIST_CAULDRON) {
            // 1. Клик по одному из 4 центральных Котлов вокруг Алхимика — варим реагент!
            if (plugin.getAlchemistSchematicManager().isCentralCauldronBlock(block)) {
                event.setCancelled(true);
                triggerVillagerClickDebounced(event.getPlayer());
                return;
            }
            // 2. Клик по выросшему на пьедестале Реагенту — собираем его!
            Block nodeBlock = plugin.getAlchemistSchematicManager().resolveReagentNodeBlock(block);
            if (nodeBlock != null) {
                event.setCancelled(true);
                tryHarvestAlchemistReagent(event.getPlayer(), nodeBlock);
            }
        }
    }

    /**
     * Сбор выросшего нестабильного Реагента с пьедестала в ивенте «Котёл Алхимика».
     */
    @SuppressWarnings("deprecation")
    private void tryHarvestAlchemistReagent(Player player, Block nodeBlock) {
        if (!plugin.getBedrockService().canParticipate(player)) {
            player.sendMessage(plugin.getPluginConfig().getMsgOnlyBedrock());
            return;
        }

        long now = System.currentTimeMillis();
        long last = brushStrokeCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 300L) {
            return;
        }
        brushStrokeCooldown.put(player.getUniqueId(), now);

        if (plugin.getBrushLootManager().countPlayerBrushes(player) >= 3) {
            Pnx.play(player.getLocation(), Sound.MOB_VILLAGER_NO);
            String msg = ColorUtil.color("&e┠ &cВ инвентаре максимум 3 реагента! Сдайте их Алхимику у котла.");
            player.sendMessage(msg);
            try {
                Pnx.actionBar(player, msg);
            } catch (Throwable ignored) {
            }
            return;
        }

        if (player.getInventory().firstEmpty(Item.AIR) == -1) {
            Pnx.play(player.getLocation(), Sound.MOB_VILLAGER_NO);
            player.sendMessage(ColorUtil.color("&e┠ &cОсвободите место в инвентаре для сбора реагента!"));
            return;
        }

        BrushTier tier = plugin.getAlchemistSchematicManager().harvestReagentAt(nodeBlock);
        if (tier == null) {
            return;
        }

        Item reagent = plugin.getBrushLootManager().createReagentItem(tier);
        player.getInventory().addItem(reagent);

        Location effectLoc = nodeBlock.getLocation().add(0.5, 0.5, 0.5);
        Pnx.play(effectLoc, Sound.BREAK_AMETHYST_CLUSTER, 1.3f, 1.2f);
        Pnx.play(effectLoc, Sound.RANDOM_POP, 1.0f, 1.3f);
        // Оптимизация FPS: частицы сбора видит только сам игрок
        Pnx.particle(effectLoc, "spark");
        Pnx.particle(effectLoc.clone().add(0, 0.4, 0), "enchant");

        String ab = ColorUtil.color(
                "&aСобран: " + plugin.getBrushLootManager().getReagentDisplayName(tier)
                        + " &8(&fСдайте Алхимику у котла!&8)"
        );
        try {
            Pnx.actionBar(player, ab);
        } catch (Throwable ignored) {
        }

        EntityLiving alch = plugin.getRiftManager().getExcavationVillagerEntity();
        if (alch != null) {
            plugin.getRiftManager().updateAlchemistNameAndBar(alch);
        }
    }

    @SuppressWarnings("deprecation")
    private boolean tryExcavateSandStroke(Player player, Block block) {
        Item handItem = player.getInventory().getItemInMainHand();
        BrushTier tier = plugin.getBrushLootManager().getBrushTier(handItem);
        if (tier == null) {
            handItem = player.getInventory().getItemInOffhand();
            tier = plugin.getBrushLootManager().getBrushTier(handItem);
        }
        if (tier == null) {
            return false;
        }

        if (!plugin.getBedrockService().canParticipate(player)) {
            player.sendMessage(plugin.getPluginConfig().getMsgOnlyBedrock());
            return true;
        }

        long now = System.currentTimeMillis();
        long lastStroke = brushStrokeCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - lastStroke < 600L) {
            return true;
        }
        brushStrokeCooldown.put(player.getUniqueId(), now);

        String blockKey = block.getLevel().getName() + ":" + block.getX() + ":" + block.getY() + ":" + block.getZ();
        int step = blockExcavationStep.getOrDefault(blockKey, 0) + 1;
        Location effectLoc = block.getLocation().add(0.5, 1.05, 0.5);

        if (step < 3) {
            blockExcavationStep.put(blockKey, step);
            Pnx.play(effectLoc, Sound.HIT_SAND, 1.2f, 0.9f + (step * 0.15f));
            // Оптимизация FPS: частицы раскопки видит только сам игрок (на пляже может быть много копающих)
            Pnx.particle(effectLoc, "smoke");

            String progressBars = (step == 1) ? "&6■&7□□" : "&6■■&7□";
            String ab = ColorUtil.color("&eРаскопка песка: " + progressBars + " &8(&f" + step + "/3&8)");
            try {
                Pnx.actionBar(player, ab);
            } catch (Throwable ignored) {
            }
        } else {
            blockExcavationStep.remove(blockKey);

            // Выдаём лут из таблицы данной кисточки БЕЗ сообщения в чат «Вы раскопали...»
            Item reward = plugin.getBrushLootManager().rollLootForBrush(tier);
            Item[] leftovers = player.getInventory().addItem(reward);
            if (leftovers != null) {
                for (Item drop : leftovers) {
                    if (drop != null && !Pnx.isAir(drop)) {
                        block.getLevel().dropItem(effectLoc, drop);
                    }
                }
            }

            plugin.getBrushLootManager().consumeBrushUse(player, handItem);
            plugin.getBeachSchematicManager().markBlockExcavatedAndScheduleRespawn(block);

            Pnx.play(effectLoc, Sound.DIG_SAND, 1.2f, 1.1f);
            Pnx.play(effectLoc, Sound.RANDOM_ORB, 1.0f, 1.3f);
            // Оптимизация FPS: частицы награды видит только сам игрок
            Pnx.particle(effectLoc);
            try {
                Pnx.actionBar(player, ColorUtil.color("&aРаскопка завершена!"));
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    /** Мобы остальных ивентов (Разлом, Раскопки, Котёл). */
    private boolean isEventMob(Entity entity) {
        return plugin.getRiftManager().isBoss(entity)
                || plugin.getRiftManager().isExcavationVillager(entity)
                || plugin.getAbilityController().isMinion(entity)
                || (plugin.getSkibidiToiletManager() != null && plugin.getSkibidiToiletManager().isToilet(entity))
                || (plugin.getRonaldoEventManager() != null && plugin.getRonaldoEventManager().isRonaldo(entity));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEnterEvent event) {
        Entity entity = event.getEntity();
        if (isEventMob(entity)) {
            event.setCancelled(true);
            return;
        }
        if (entity instanceof Player player
                && plugin.getPluginConfig().isDisablePortalTeleport()
                && plugin.getSchematicManager().isRiftPortalOrZone(player.getLocation())) {
            event.setCancelled(true);
            long now = System.currentTimeMillis();
            long last = portalMessageCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - last > 3000L) {
                portalMessageCooldown.put(player.getUniqueId(), now);
                player.sendMessage(plugin.getPluginConfig().getMsgPortalNoTeleport());
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityTransform(EntityTransformEvent event) {
        Entity entity = event.getEntity();
        if (isEventMob(entity)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVehicleEnter(EntityVehicleEnterEvent event) {
        if (isEventMob(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerFish(PlayerFishEvent event) {
        if (plugin.getFishingEventManager() != null && plugin.getFishingEventManager().isActive()) {
            plugin.getFishingEventManager().handleFishCatch(event);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onToiletChangeBlock(EntityBlockChangeEvent event) {
        if (plugin.getSkibidiToiletManager() != null && plugin.getSkibidiToiletManager().isToilet(event.getEntity())) {
            event.setCancelled(true);
        }
        if (plugin.getRonaldoEventManager() != null && plugin.getRonaldoEventManager().isRonaldo(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        InfernalRiftManager manager = plugin.getRiftManager();
        Entity victim = event.getEntity();
        Entity damager = event.getDamager();

        // Если игрок нажал ЛКМ по 2-метровому Жителю, Алхимику или Древнему Кузнецу — обрабатываем взаимодействие!
        if (plugin.getAncientMineManager() != null && plugin.getAncientMineManager().isBlacksmithNpc(victim)) {
            event.setCancelled(true);
            if (damager instanceof Player player) {
                triggerBlacksmithClickDebounced(player);
            }
            return;
        }
        if (manager.isExcavationVillager(victim)) {
            event.setCancelled(true);
            if (damager instanceof Player player) {
                triggerVillagerClickDebounced(player);
            }
            return;
        }

        if (event.isCancelled()) {
            return;
        }

        var skibidiDmg = plugin.getSkibidiToiletManager();
        if (skibidiDmg != null && skibidiDmg.isToilet(victim) && skibidiDmg.isToilet(damager)) {
            event.setCancelled(true);
            return;
        }
        var ronaldoDmg = plugin.getRonaldoEventManager();
        if (ronaldoDmg != null && ronaldoDmg.isRonaldo(victim) && ronaldoDmg.isRonaldo(damager)) {
            event.setCancelled(true);
            return;
        }
        if (ronaldoDmg != null && ronaldoDmg.isActive() && ronaldoDmg.isRonaldo(damager)
                && victim instanceof Player kicked) {
            ronaldoDmg.handleMeleeHit(kicked);
        }
        if (ronaldoDmg != null && ronaldoDmg.isActive() && ronaldoDmg.isRonaldo(victim)) {
            Player attacker = resolveAttackerPlayer(damager);
            if (attacker != null) {
                ronaldoDmg.recordDamage(attacker, Math.max(event.getFinalDamage(), event.getDamage()));
            }
        }
        GravityHoardManager windMgr = plugin.getGravityHoardManager();
        if (windMgr != null && windMgr.isActive() && windMgr.isHoardEntity(victim)) {
            Player attacker = resolveAttackerPlayer(damager);
            if (windMgr.isCore(victim) && victim instanceof EntityLiving living) {
                double finalDmg = Math.max(1.0, Math.max(event.getDamage(), event.getFinalDamage()));
                event.setDamage(0.0f);
                event.setCancelled(true);
                windMgr.handleDamage(living, attacker, finalDmg);
                return;
            }
            return;
        }
        boolean victimIsBoss = manager.isBoss(victim);
        boolean victimIsMinion = plugin.getAbilityController().isMinion(victim);
        boolean damagerIsBoss = manager.isBoss(damager);
        boolean damagerIsMinion = plugin.getAbilityController().isMinion(damager);

        boolean riftActive = manager.isActive()
                && !manager.isDefeated()
                && manager.getActiveEventType() == EventType.INFERNAL_RIFT;

        if (!riftActive) {
            if (victimIsBoss || victimIsMinion) {
                event.setCancelled(true);
                Pnx.remove(victim);
                return;
            }
            if (damagerIsBoss || damagerIsMinion) {
                event.setCancelled(true);
                Pnx.remove(damager);
                return;
            }
        }

        if ((victimIsBoss || victimIsMinion) && (damagerIsBoss || damagerIsMinion)) {
            event.setCancelled(true);
            return;
        }

        if (damagerIsBoss) {
            event.setDamage((float) plugin.getPluginConfig().getBossDamage());
            return;
        }

        if (damagerIsMinion) {
            event.setDamage((float) plugin.getPluginConfig().getMinionDamage());
            return;
        }

        if (victimIsBoss || victimIsMinion) {
            Player attacker = resolveAttackerPlayer(damager);
            if (attacker != null) {
                if (!plugin.getBedrockService().canParticipate(attacker)) {
                    event.setCancelled(true);
                    attacker.sendMessage(plugin.getPluginConfig().getMsgOnlyBedrock());
                    return;
                }

                if (victimIsBoss && damager instanceof EntityProjectile) {
                    double maxRange = plugin.getPluginConfig().getMaxRangedAttackDistance();
                    if (attacker.getLevel().equals(victim.getLevel())
                            && attacker.getLocation().distanceSquared(victim.getLocation()) > maxRange * maxRange) {
                        event.setCancelled(true);
                        attacker.sendMessage(ColorUtil.color("&e┠ &cПодойдите ближе к Боссу для нанесения урона."));
                        return;
                    }
                }
            }

            if (victimIsBoss && victim instanceof EntityLiving boss) {
                double finalDmg = Math.max(1.0, Math.max(event.getDamage(), event.getFinalDamage()));
                event.setDamage(0.0f);
                manager.handleBossDamaged(boss, attacker, finalDmg);
            } else if (victimIsMinion && victim instanceof EntityLiving minion) {
                Bukkit.getScheduler().scheduleTask(plugin, () ->
                        plugin.getAbilityController().updateMinionName(minion)
                );
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBossEnvironmentalDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        if (event instanceof EntityDamageByEntityEvent) {
            return;
        }
        GravityHoardManager windEnv = plugin.getGravityHoardManager();
        if (windEnv != null && windEnv.isActive()) {
            if (windEnv.isHoardEntity(entity)) {
                event.setCancelled(true);
                return;
            }
            if (entity instanceof Player && windEnv.isInCrater(entity.getLocation())) {
                String cause = event.getCause() == null ? "" : event.getCause().name();
                if (cause.contains("FALL")
                        || cause.contains("HOT_FLOOR") || cause.contains("MAGMA")
                        || cause.contains("FIRE")
                        || cause.contains("LAVA")) {
                    event.setCancelled(true);
                    return;
                }
            }
        }
        if (plugin.getRiftManager().isExcavationVillager(entity)
                || (plugin.getAncientMineManager() != null && plugin.getAncientMineManager().isBlacksmithNpc(entity))) {
            event.setCancelled(true);
            return;
        }
        if (!plugin.getRiftManager().isBoss(entity)) {
            return;
        }

        String causeName = event.getCause() == null ? "" : event.getCause().name();
        if (causeName.contains("SUFFOCATION")
                || causeName.contains("FALL")
                || causeName.contains("DROWNING")
                || causeName.contains("CRAMMING")
                || causeName.contains("FIRE")
                || causeName.contains("LAVA")
                || causeName.contains("HOT_FLOOR")
                || causeName.contains("MAGMA")
                || causeName.contains("EXPLOSION")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWindChargeHit(ProjectileHitEvent event) {
        GravityHoardManager wind = plugin.getGravityHoardManager();
        if (wind != null && wind.isActive()) {
            wind.handleChargeHit(event);
        }
        var ronaldo = plugin.getRonaldoEventManager();
        if (ronaldo != null && ronaldo.isActive() && ronaldo.isRonaldoProjectile(event.getEntity())) {
            ronaldo.handleProjectileHit(event.getEntity(), event.getEntity().getLocation());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHoardShulkerTeleport(EntityTeleportEvent event) {
        GravityHoardManager wind = plugin.getGravityHoardManager();
        if (wind != null && wind.isHoardShulker(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof EntityLiving entity)) {
            return;
        }
        GravityHoardManager windDeath = plugin.getGravityHoardManager();
        if (windDeath != null && windDeath.isCore(entity)) {
            event.setDrops(new Item[0]);
            
            if (!windDeath.isDefeated()) {
                windDeath.handleCoreDefeated();
            }
            return;
        }
        if (windDeath != null && windDeath.isHoardShulker(entity)) {
            event.setDrops(new Item[0]);
            
            windDeath.handleShulkerDeath(entity);
            return;
        }
        if (plugin.getSkibidiToiletManager() != null && plugin.getSkibidiToiletManager().isToilet(entity)) {
            event.setDrops(new Item[0]);
            
            plugin.getSkibidiToiletManager().handleToiletDeath(entity);
            return;
        }
        if (plugin.getRonaldoEventManager() != null && plugin.getRonaldoEventManager().isRonaldo(entity)) {
            event.setDrops(new Item[0]);
            
            plugin.getRonaldoEventManager().handleDeath(entity);
            return;
        }
        if (plugin.getRiftManager().isBoss(entity)) {
            event.setDrops(new Item[0]);
            
            if (!plugin.getRiftManager().isDefeated()) {
                plugin.getRiftManager().handleBossDefeated();
            }
        } else if (plugin.getAbilityController().isMinion(entity)) {
            plugin.getMinionLootManager().handleMinionDeath(event);
        }
    }

    /**
     * Оптимизация: ивентовые предметы (руда, жеода, кисточка, реагент) регистрируются
     * в момент появления на полу. Благодаря этому плагину НЕ нужно перебирать все
     * предметы сервера каждый тик, чтобы убрать их за пределами зоны ивента.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEventItemSpawn(ItemSpawnEvent event) {
        EntityItem item = event.getEntity();
        if (item == null || item.isClosed()) {
            return;
        }
        Item stack = item.getItem();
        if (plugin.getRiftManager().getEventCompassTracker().isEventCompass(stack)) {
            Pnx.remove(item);
            return;
        }
        plugin.getRiftManager().trackEventItemIfNeeded(item);
    }

    /** Обрабатывает добычу в шахте до остальных слушателей, чтобы сохранить её механику. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onMineBlockBreakEarly(BlockBreakEvent event) {
        var mineManager = plugin.getAncientMineManager();
        if (mineManager == null || !mineManager.isMineActive()) {
            return;
        }
        Block block = event.getBlock();
        if (!mineManager.isInsideMineTerritory(block.getLocation())) {
            return;
        }
        // handleMineBlockBreak сам выдаёт кастомные предметы НА ПОЛ (руда/жеода)
        // и возвращает true для любой точки территории шахты (защита постройки).
        if (mineManager.handleMineBlockBreak(event.getPlayer(), block)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Block block = event.getBlock();

        // Призывные ивенты: блоки алтаря не ломаются, призыв срывается (блок не выпадает)
        if (plugin.getSummonAltarManager() != null
                && plugin.getSummonAltarManager().isSummonBlock(block)) {
            event.setCancelled(true);
            String msg = plugin.getSummonAltarManager().handleBreak(event.getPlayer(), block);
            if (msg != null) {
                event.getPlayer().sendMessage(msg);
            }
            return;
        }

        // 1. Постоянный ивент «Шахта Древних» (0 ~ 0): добыча руд и Древних жеод в жиле
        if (plugin.getAncientMineManager() != null
                && plugin.getAncientMineManager().handleMineBlockBreak(event.getPlayer(), block)) {
            event.setCancelled(true);
            return;
        }

        if (plugin.getGravityHoardManager() != null
                && plugin.getGravityHoardManager().isProtectedBlock(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
            return;
        }
        if (plugin.getSkibidiToiletManager() != null
                && plugin.getSkibidiToiletManager().isProtectedBlock(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
            return;
        }
        if (plugin.getRonaldoEventManager() != null
                && plugin.getRonaldoEventManager().isProtectedBlock(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
            return;
        }
        if (plugin.getNewYearEventManager() != null
                && plugin.getNewYearEventManager().isProtectedBlock(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
            return;
        }

        if (!plugin.getRiftManager().isActive()) {
            return;
        }
        if (plugin.getRiftManager().getActiveEventType() == EventType.ALCHEMIST_CAULDRON) {
            Block nodeBlock = plugin.getAlchemistSchematicManager().resolveReagentNodeBlock(block);
            if (nodeBlock != null) {
                event.setCancelled(true);
                tryHarvestAlchemistReagent(event.getPlayer(), nodeBlock);
                return;
            }
        }
        if (plugin.getSchematicManager().isProtectedBlock(block.getLocation())
                || plugin.getBeachSchematicManager().isProtectedArenaBlock(block)
                || plugin.getAlchemistSchematicManager().isProtectedArenaBlock(block)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (plugin.getNewYearEventManager() != null && plugin.getNewYearEventManager().isGift(event.getItem())) {
            event.setCancelled(true);
            return;
        }
        Block block = event.getBlock();

        // Призывные ивенты: поставленный предмет-призывалка становится алтарём
        if (plugin.getSummonAltarManager() != null
                && plugin.getSummonAltarManager().isAltarItem(event.getItem())) {
            if (plugin.getSummonAltarManager().createAltar(block.getLocation())) {
                event.getPlayer().sendMessage(ColorUtil.color(
                        "&6&lАлтарь Призыва &fустановлен! ПКМ по центру — призвать босса."));
            }
            return;
        }
        if (plugin.getAncientMineManager() != null && plugin.getAncientMineManager().isInsideMineTerritory(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
            return;
        }
        if (plugin.getGravityHoardManager() != null
                && plugin.getGravityHoardManager().isProtectedBlock(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
            return;
        }
        if (plugin.getSkibidiToiletManager() != null
                && plugin.getSkibidiToiletManager().isProtectedBlock(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
            return;
        }
        if (plugin.getRonaldoEventManager() != null
                && plugin.getRonaldoEventManager().isProtectedBlock(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
            return;
        }
        if (plugin.getNewYearEventManager() != null
                && plugin.getNewYearEventManager().isProtectedBlock(block.getLocation())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
            return;
        }
        if (!plugin.getRiftManager().isActive()) {
            return;
        }
        if (plugin.getSchematicManager().isProtectedBlock(block.getLocation())
                || plugin.getBeachSchematicManager().isProtectedArenaBlock(block)
                || plugin.getAlchemistSchematicManager().isProtectedArenaBlock(block)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.getPluginConfig().getMsgRegionProtected());
        }
    }

    /**
     * HyperTNT: в onExplosionPrime сам cancel + explode()/setType, EntityExplode не вызывается.
     * Их canExplode смотрит только Shieldy, не WG. Слушаем LOWEST ignoreCancelled=false,
     * пока TNT ещё не взорвался, и с запасом радиуса 16 (у них до 15).
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onExplosionPrime(ExplosionPrimeEvent event) {
        Location loc = event.getEntity().getLocation();
        if (!blastCanHitProtection(loc, CUSTOM_BLAST_REACH)) {
            return;
        }
        event.setCancelled(true);
        if (event.getEntity() instanceof EntityTnt primed) {
            Pnx.remove(primed);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onEntityExplode(EntityExplodeEvent event) {
        if (event.getBlockList() != null) {
            event.getBlockList().removeIf(b -> isProtectedEventLocation(b.getLocation()));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onBlockExplode(BlockExplodeEvent event) {
        if (event.getAffectedBlocks() != null) {
            event.getAffectedBlocks().removeIf(b -> isProtectedEventLocation(b.getLocation()));
        }
    }

    private boolean blastCanHitProtection(Location loc, double reach) {
        if (loc == null || loc.getLevel() == null) {
            return false;
        }
        AncientMineManager mine = plugin.getAncientMineManager();
        if (mine != null && mine.getCenterLocation() != null) {
            Location center = mine.getCenterLocation();
            if (center.getLevel() != null && center.getLevel().equals(loc.getLevel())) {
                double dx = loc.getX() - center.getX();
                double dz = loc.getZ() - center.getZ();
                double dy = loc.getY() - center.getY();
                double lim = AncientMineManager.MINE_RADIUS + 2 + reach;
                if (dx * dx + dz * dz <= lim * lim && dy >= -6.0 - reach && dy <= 16.0 + reach) {
                    return true;
                }
            }
        }
        GravityHoardManager wind = plugin.getGravityHoardManager();
        if (wind != null && wind.isActive() && wind.getCenterLocation() != null) {
            Location center = wind.getCenterLocation();
            if (center.getLevel() != null && center.getLevel().equals(loc.getLevel())) {
                int r = GravityHoardManager.ARENA_RADIUS + 2;
                if (Math.abs(loc.getX() - center.getX()) <= r + reach
                        && Math.abs(loc.getZ() - center.getZ()) <= r + reach
                        && Math.abs(loc.getY() - center.getY()) <= 14 + reach) {
                    return true;
                }
            }
        }
        InfernalRiftManager rift = plugin.getRiftManager();
        if (rift != null && rift.isActive() && rift.getRiftCenterLocation() != null) {
            Location center = rift.getRiftCenterLocation();
            if (center.getLevel() != null && center.getLevel().equals(loc.getLevel())) {
                int r = Math.max(18, plugin.getPluginConfig().getProtectionRadius() + 4);
                if (Math.abs(loc.getX() - center.getX()) <= r + reach
                        && Math.abs(loc.getZ() - center.getZ()) <= r + reach
                        && Math.abs(loc.getY() - center.getY()) <= 16 + reach) {
                    return true;
                }
            }
        }

        return isProtectedEventLocation(loc);
    }

    private boolean isProtectedEventLocation(Location loc) {
        if (loc == null) {
            return false;
        }
        if (plugin.getAncientMineManager() != null && plugin.getAncientMineManager().isInsideMineTerritory(loc)) {
            return true;
        }
        if (plugin.getGravityHoardManager() != null && plugin.getGravityHoardManager().isProtectedBlock(loc)) {
            return true;
        }
        if (plugin.getSkibidiToiletManager() != null && plugin.getSkibidiToiletManager().isProtectedBlock(loc)) {
            return true;
        }
        if (plugin.getRonaldoEventManager() != null && plugin.getRonaldoEventManager().isProtectedBlock(loc)) {
            return true;
        }
        if (plugin.getNewYearEventManager() != null && plugin.getNewYearEventManager().isProtectedBlock(loc)) {
            return true;
        }
        if (plugin.getRiftManager() == null || !plugin.getRiftManager().isActive()) {
            return false;
        }
        Block block = loc.getLevelBlock();
        return plugin.getSchematicManager().isProtectedBlock(loc)
                || plugin.getBeachSchematicManager().isProtectedArenaBlock(block)
                || plugin.getAlchemistSchematicManager().isProtectedArenaBlock(block);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPortalPhysics(BlockFromToEvent event) {
        if (!plugin.getRiftManager().isActive()) {
            return;
        }
        Block to = event.getTo();
        if (plugin.getSchematicManager().isProtectedBlock(to.getLocation())
                || plugin.getBeachSchematicManager().isProtectedArenaBlock(to)
                || plugin.getAlchemistSchematicManager().isProtectedArenaBlock(to)) {
            event.setCancelled(true);
        }
    }

    private Player resolveAttackerPlayer(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof EntityProjectile projectile && projectile.shootingEntity instanceof Player player) {
            return player;
        }
        return null;
    }
}
