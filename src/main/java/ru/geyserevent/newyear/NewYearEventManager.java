package ru.geyserevent.newyear;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.Server;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Sound;
import org.powernukkitx.block.Block;
import org.powernukkitx.math.BlockFace;
import org.powernukkitx.entity.item.EntityArmorStand;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.Player;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.PlayerInventory;
import org.powernukkitx.math.Vector3;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.config.PluginConfig;
import ru.geyserevent.schematic.RiftSchematicManager;
import ru.geyserevent.util.ColorUtil;
import ru.geyserevent.util.LootStacks;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Новогодний ивент: карета Санты, 9 оленей, подарки-шалкеры по редкости.
 * Ванильный шалкер без PDC не меняется.
 */
public final class NewYearEventManager {

    public static final String REGION_ID = "geyserevent_newyear";
    public static final String SCHEMATIC_FILE = "mystsantasleigh.schem";
    public static final int ARENA_RADIUS = 24;
    public static final String SPAWN_SOUND = "newyear_sleigh";

    private final GeyserEventPlugin plugin;
    private final RiftSchematicManager schematicManager;
    private final NamespacedKey giftKey;
    private final NamespacedKey rarityKey;
    private final NamespacedKey giftIdKey;
    private final NamespacedKey santaKey;
    private final NamespacedKey shulkerKey;
    private final List<UUID> hologramIds = new ArrayList<>();
    private final Set<String> spentGiftIds = ConcurrentHashMap.newKeySet();
    private final Set<UUID> exchangeBusy = ConcurrentHashMap.newKeySet();

    private boolean active;
    private boolean unlocked;
    private Location center;
    private Location shulkerLocation;
    private long startEpochSeconds;
    private long unlockAtEpoch;
    private long eventEndEpochSeconds;
    private BossBar bossBar;
    private NukkitRunnable tickTask;
    private UUID santaUuid;
    private int scatterTick;

    public NewYearEventManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        this.schematicManager = new RiftSchematicManager(plugin, SCHEMATIC_FILE);
        this.giftKey = new NamespacedKey(plugin, "newyear_gift");
        this.rarityKey = new NamespacedKey(plugin, "newyear_rarity");
        this.giftIdKey = new NamespacedKey(plugin, "newyear_gift_id");
        this.santaKey = new NamespacedKey(plugin, "newyear_santa");
        this.shulkerKey = new NamespacedKey(plugin, "newyear_shulker");
        loadSpentIds();
    }

    public static final class GiftExchangeHolder implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    public boolean startEvent(Location targetCenter, Integer durationSecondsOverride) {
        if (targetCenter == null || targetCenter.getLevel() == null) {
            return false;
        }
        if (!plugin.getConfig().getBoolean("newyear.enabled", true)) {
            plugin.getLogger().warning("Ивент «Новый год» выключен (newyear.enabled: false).");
            return false;
        }
        if (plugin.getRiftManager() != null && plugin.getRiftManager().isActive()) {
            plugin.getRiftManager().stopEvent(false);
        }
        if (plugin.getGravityHoardManager() != null && plugin.getGravityHoardManager().isActive()) {
            plugin.getGravityHoardManager().stopEvent();
        }
        if (plugin.getSkibidiToiletManager() != null && plugin.getSkibidiToiletManager().isActive()) {
            plugin.getSkibidiToiletManager().stopEvent();
        }
        if (plugin.getRonaldoEventManager() != null && plugin.getRonaldoEventManager().isActive()) {
            plugin.getRonaldoEventManager().stopEvent();
        }
        if (plugin.getFishingEventManager() != null && plugin.getFishingEventManager().isActive()) {
            plugin.getFishingEventManager().stopEvent();
        }
        stopEvent(false);

        targetCenter.getChunk().load(true);
        this.active = true;
        this.unlocked = false;
        this.center = snapToSurface(targetCenter);
        this.santaUuid = null;
        this.scatterTick = 0;
        this.startEpochSeconds = System.currentTimeMillis() / 1000L;
        int wait = Math.max(10, plugin.getConfig().getInt("newyear.unlock-seconds", 600));
        int loot = Math.max(15, plugin.getConfig().getInt("newyear.loot-seconds", 180));
        this.unlockAtEpoch = this.startEpochSeconds + wait;
        this.eventEndEpochSeconds = this.startEpochSeconds
                + ((durationSecondsOverride != null && durationSecondsOverride > 0)
                ? durationSecondsOverride
                : (wait + loot));

        try {
            plugin.saveResource("schematics/" + SCHEMATIC_FILE, true);
            schematicManager.loadSchematicFile();
        } catch (IllegalArgumentException ignored) {
        }
        setChunksForceLoaded(this.center, true);
        schematicManager.pasteSchematic(this.center, ARENA_RADIUS, 10);
        schematicManager.persistRestoreState(restoreSnapshotFile());
        placeGiftShulker();
        spawnSanta();
        spawnHologram();
        createBossBar();
        broadcastSpawn();


        startTickLoop();
        return true;
    }

    public void stopEvent() {
        stopEvent(true);
    }

    private void stopEvent(boolean unused) {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        removeSanta();
        removeHologram();
        clearGiftDrops();
        schematicManager.restoreSchematic();
        schematicManager.discardPersistedState(restoreSnapshotFile());

        if (bossBar != null) {
            bossBar.removeAll();
            bossBar = null;
        }
        if (center != null) {
            setChunksForceLoaded(center, false);
        }
        this.active = false;
        this.unlocked = false;
        this.center = null;
        this.shulkerLocation = null;
        this.santaUuid = null;
    }

    public void cleanupOrphanSchematic() {
        File snapshot = restoreSnapshotFile();
        if (snapshot.exists()) {
            plugin.getLogger().info("Откат схемы «Новый год», оставшейся после рестарта...");
            schematicManager.restorePersistedState(snapshot);
        }
    }

    public boolean isActive() {
        return active;
    }

    public Location getCenterLocation() {
        return center == null ? null : center.clone();
    }

    public int getSecondsRemaining() {
        if (!active) {
            return 0;
        }
        return (int) Math.max(0, eventEndEpochSeconds - System.currentTimeMillis() / 1000L);
    }

    public boolean isGift(Item stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) {
            return false;
        }
        Byte mark = stack.getItemMeta().getPersistentDataContainer().get(giftKey, PersistentDataType.BYTE);
        return mark != null && mark == (byte) 1;
    }

    public boolean isHoldingGift(Player player) {
        if (player == null) {
            return false;
        }
        return isGift(player.getInventory().getItemInMainHand())
                || isGift(player.getInventory().getItemInOffHand());
    }

    public boolean hasAnyGift(Player player) {
        if (player == null) {
            return false;
        }
        PlayerInventory inv = player.getInventory();
        for (Item stack : inv.getContents()) {
            if (isGift(stack)) {
                return true;
            }
        }
        return isGift(player.getItemOnCursor());
    }

    public String giftRarity(Item stack) {
        if (!isGift(stack)) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer()
                .getOrDefault(rarityKey, PersistentDataType.STRING, "common");
    }

    public boolean isSpentGift(Item stack) {
        String id = giftId(stack);
        return id != null && spentGiftIds.contains(id);
    }

    private String giftId(Item stack) {
        if (!isGift(stack)) {
            return null;
        }
        return stack.getItemMeta().getPersistentDataContainer().get(giftIdKey, PersistentDataType.STRING);
    }

    public void sanitizePlayer(Player player) {
        if (player == null) {
            return;
        }
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            Item stack = inv.getItem(i);
            if (isSpentGift(stack)) {
                inv.setItem(i, null);
            } else {
                stampGiftId(stack);
            }
        }
        if (isSpentGift(player.getItemOnCursor())) {
            player.setItemOnCursor(null);
        } else {
            stampGiftId(player.getItemOnCursor());
        }
    }

    public void stampGiftId(Item stack) {
        if (!isGift(stack) || giftId(stack) != null) {
            return;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return;
        }
        meta.getPersistentDataContainer().set(giftIdKey, PersistentDataType.STRING, UUID.randomUUID().toString());
        stack.setItemMeta(meta);
    }

    private void startTickLoop() {
        if (tickTask != null) {
            tickTask.cancel();
        }
        tickTask = new NukkitRunnable() {
            @Override
            public void run() {
                if (!active) {
                    cancel();
                    return;
                }
                if (getSecondsRemaining() <= 0) {
                    Pnx.broadcast(ColorUtil.color("&e┼ &cКарета Санты улетела."));
                    stopEvent();
                    return;
                }
                long now = System.currentTimeMillis() / 1000L;
                tryUnlock(now);
                ensureGiftShulker();
                scatterTick++;
                if (unlocked && scatterTick >= Math.max(2, plugin.getConfig().getInt("newyear.gift-interval-seconds", 3))) {
                    scatterTick = 0;
                    scatterGifts();
                }
                shulkerFx();
                if (scatterTick % 2 == 0) {
                    snowBurst();
                }
                refreshHologram();
                refreshBossBar();
                if (bossBar != null) {
                    for (Player player : Pnx.players()) {
                        if (plugin.getBedrockService().canParticipate(player) || player.isOp()) {
                            bossBar.addPlayer(player);
                        } else {
                            bossBar.removePlayer(player);
                        }
                    }
                }
            }
        };
        tickTask.runTaskTimer(plugin, 20L, 20L);
    }

    private void tryUnlock(long now) {
        if (!active || unlocked || now < unlockAtEpoch) {
            return;
        }
        unlocked = true;
        scatterTick = 0;
        openGiftShulker();
        Pnx.broadcast(ColorUtil.color("&e┼ &cШалкер Санты открылся — лови подарки!"));
        Pnx.broadcast(ColorUtil.color("&e┠ &fРаздача 3 минуты. Обмен: &#E0C912/gifts"));
        Location mouth = sackLocation();
        if (mouth != null && mouth.getLevel() != null) {
            Level world = mouth.getLevel();
            Pnx.play(mouth, Sound.BLOCK_SHULKER_BOX_OPEN);
            Pnx.play(mouth, Sound.ENTITY_FIREWORK_ROCKET_BLAST);
            Pnx.play(mouth, Sound.ENTITY_PLAYER_LEVELUP);
            world.spawnParticle(Particle.CLOUD, mouth, 8, 0.2, 0.25, 0.2, 0.02);
        }
        int burst = 6;
        for (int i = 0; i < burst; i++) {
            final int idx = i;
            Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> {
                if (active && unlocked) {
                    launchGift(idx / (double) burst * Math.PI * 2.0, (int) 0.16, 1.05);
                }
            }, i * 3L);
        }
        refreshHologram();
        refreshBossBar();
    }

    private void scatterGifts() {
        if (!unlocked || countGroundGifts() >= 12) {
            return;
        }
        int n = 1 + ThreadLocalRandom.current().nextInt(2);
        for (int i = 0; i < n; i++) {
            double angle = ThreadLocalRandom.current().nextDouble() * Math.PI * 2.0;
            launchGift(angle, 0.10 + ThreadLocalRandom.current().nextDouble() * 0.10,
                    0.92 + ThreadLocalRandom.current().nextDouble() * 0.22);
        }
        Location mouth = sackLocation();
        if (mouth != null && mouth.getLevel() != null) {
            mouth.getLevel().playSound(mouth, Sound.BLOCK_NOTE_BLOCK_CHIME, 0.55f, 1.35f);
            mouth.getLevel().playSound(mouth, Sound.ENTITY_ITEM_PICKUP, 0.35f, 0.6f);
        }
    }

    private void launchGift(double angle, double speed, double up) {
        Location mouth = sackLocation();
        if (mouth == null || mouth.getLevel() == null) {
            return;
        }
        if (countGroundGifts() >= 12) {
            return;
        }
        Item gift = createGift(rollRarity());
        Item dropped = mouth.getLevel().dropItem(mouth, gift);
        dropped.setPickupDelay(16);
        dropped.setGlowing(true);
        dropped.setNameTag(gift.getItemMeta() != null ? gift.getItemMeta().getDisplayName() : null);
        dropped.setNameTagVisible(true);
        dropped.setVelocity(new Vector3(Math.cos(angle) * speed, up, Math.sin(angle) * speed));
        mouth.getLevel().spawnParticle(Particle.CLOUD, mouth, 3, 0.08, 0.12, 0.08, 0.01);
    }

    private Location sackLocation() {
        Location block = shulkerBlockLocation();
        if (block == null) {
            return null;
        }
        return block.clone().add(0.5, 1.15, 0.5);
    }

    private Location shulkerBlockLocation() {
        if (shulkerLocation != null) {
            return shulkerLocation.clone();
        }
        return null;
    }

    public boolean isEventShulker(Block block) {
        if (block == null || !active) {
            return false;
        }
        String type = block.getType();
        if (type != "minecraft:red_shulker_box" && !type.name().endsWith("SHULKER_BOX")) {
            return false;
        }
        Location expected = shulkerBlockLocation();
        if (expected != null && sameBlock(expected, block.getLocation())) {
            return true;
        }
        if (schematicManager.isProtectedBlock(block.getLocation())) {
            return true;
        }
        if (block.getState() instanceof TileState state) {
            Byte mark = state.getPersistentDataContainer().get(shulkerKey, PersistentDataType.BYTE);
            return mark != null && mark == (byte) 1;
        }
        return false;
    }

    public boolean isProtectedBlock(Location loc) {
        if (loc == null) {
            return false;
        }
        if (schematicManager.isProtectedBlock(loc)) {
            return true;
        }
        return shulkerBlockLocation() != null && sameBlock(shulkerBlockLocation(), loc);
    }

    private boolean sameBlock(Location a, Location b) {
        return a.getLevel() != null && a.getLevel().equals(b.getLevel())
                && a.getFloorX() == b.getFloorX()
                && a.getFloorY() == b.getFloorY()
                && a.getFloorZ() == b.getFloorZ();
    }

    private void placeGiftShulker() {
        if (center == null || center.getLevel() == null) {
            return;
        }
        Block found = null;
        Block fallback = null;
        Level world = center.getLevel();
        int cx = center.getFloorX();
        int cy = center.getFloorY();
        int cz = center.getFloorZ();
        for (int dx = -18; dx <= 18; dx++) {
            for (int dy = 0; dy <= 12; dy++) {
                for (int dz = -18; dz <= 18; dz++) {
                    Block block = world.getBlock(cx + dx, cy + dy, cz + dz);
                    if (block.getType() != "minecraft:red_shulker_box") {
                        continue;
                    }
                    if (fallback == null) {
                        fallback = block;
                    }
                    if (block.getBlockData() instanceof Directional directional
                            && directional.getFacing() == BlockFace.UP) {
                        found = block;
                        break;
                    }
                }
                if (found != null) {
                    break;
                }
            }
            if (found != null) {
                break;
            }
        }
        if (found == null) {
            found = fallback;
        }
        if (found == null) {
            return;
        }
        this.shulkerLocation = found.getLocation();
        if (found.getState() instanceof Object box) {
            box.getInventory().clear();
            box.getPersistentDataContainer().set(shulkerKey, PersistentDataType.BYTE, (byte) 1);
            box.update(true, false);
        }
        emptySchematicContainers();
    }

    private void emptySchematicContainers() {
        if (center == null || center.getLevel() == null) {
            return;
        }
        Level world = center.getLevel();
        int cx = center.getFloorX();
        int cy = center.getFloorY();
        int cz = center.getFloorZ();
        for (int dx = -20; dx <= 20; dx++) {
            for (int dy = 0; dy <= 12; dy++) {
                for (int dz = -24; dz <= 24; dz++) {
                    Block block = world.getBlock(cx + dx, cy + dy, cz + dz);
                    if (!schematicManager.isProtectedBlock(block.getLocation())) {
                        continue;
                    }
                    if (block.getState() instanceof Object box) {
                        box.getInventory().clear();
                        box.update(true, false);
                    } else if (block.getState() instanceof Object chest) {
                        chest.getInventory().clear();
                        chest.update(true, false);
                    }
                }
            }
        }
    }

    private void ensureGiftShulker() {
        Location loc = shulkerBlockLocation();
        if (loc == null || loc.getBlock().getType() != "minecraft:red_shulker_box") {
            placeGiftShulker();
            if (unlocked) {
                openGiftShulker();
            }
        }
    }

    private void openGiftShulker() {
        Location loc = shulkerBlockLocation();
        if (loc == null) {
            return;
        }
        Object state = loc.getBlock().getState();
        if (state instanceof Lidded lid) {
            lid.open();
            state.update(true, false);
        }
    }

    private void shulkerFx() {
        Location mouth = sackLocation();
        if (mouth == null || mouth.getLevel() == null) {
            return;
        }
        Level world = mouth.getLevel();
        if (!unlocked) {
            world.spawnParticle(Particle.END_ROD, mouth, 1, 0.12, 0.16, 0.12, 0.002);
            return;
        }
        world.spawnParticle(Particle.CLOUD, mouth, 2, 0.16, 0.2, 0.16, 0.01);
    }

    private int countGroundGifts() {
        if (center == null || center.getLevel() == null) {
            return 0;
        }
        int n = 0;
        for (Entity entity : center.getLevel().getNearbyEntities(center, ARENA_RADIUS + 6, 8, ARENA_RADIUS + 6)) {
            if (entity instanceof Item item && isGift(item.getItem())) {
                n++;
            }
        }
        return n;
    }

    private void snowBurst() {
        if (center == null || center.getLevel() == null) {
            return;
        }
        Location loc = center.clone().add(0, 4.5, 8);
        center.getLevel().spawnParticle(Particle.CLOUD, loc, 6, 3.5, 1.2, 6.0, 0.01);
    }

    private String rollRarity() {
        int r = ThreadLocalRandom.current().nextInt(100);
        if (r < 40) {
            return "common";
        }
        if (r < 70) {
            return "rare";
        }
        if (r < 90) {
            return "epic";
        }
        return "legendary";
    }

    private Item createGift(String rarity) {
        String box = switch (rarity) {
            case "rare" -> "minecraft:light_blue_shulker_box";
            case "epic" -> "minecraft:magenta_shulker_box";
            case "legendary" -> "minecraft:red_shulker_box";
            default -> "minecraft:white_shulker_box";
        };
        Item stack = Pnx.item(box, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(switch (rarity) {
                case "rare" -> "&9&lРедкий подарок";
                case "epic" -> "&d&lЭпический подарок";
                case "legendary" -> "&6&lЛегендарный подарок";
                default -> "&f&lОбычный подарок";
            }));
            meta.setLore(List.of(
                    ColorUtil.color("&7Обмен: &#E0C912/gifts"),
                    ColorUtil.color("&8Не ставится и не открывается")
            ));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
            meta.getPersistentDataContainer().set(giftKey, PersistentDataType.BYTE, (byte) 1);
            meta.getPersistentDataContainer().set(rarityKey, PersistentDataType.STRING, rarity);
            String id = UUID.randomUUID().toString();
            meta.getPersistentDataContainer().set(giftIdKey, PersistentDataType.STRING, id);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private Item rollLoot(String rarity) {
        List<PluginConfig.AlienLootItem> pool = plugin.getPluginConfig().getNewyearLoot(rarity);
        if (pool == null || pool.isEmpty()) {
            pool = plugin.getPluginConfig().getNewyearLoot("common");
        }
        if (pool == null || pool.isEmpty()) {
            return Pnx.item("minecraft:cookie", 4);
        }
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        PluginConfig.AlienLootItem item = pool.get(rng.nextInt(pool.size()));
        for (int i = 0; i < 6; i++) {
            PluginConfig.AlienLootItem cand = pool.get(rng.nextInt(pool.size()));
            if (rng.nextDouble() * 100.0 <= Math.max(8.0, cand.chancePercent())) {
                item = cand;
                break;
            }
        }
        int min = item.minAmount();
        int max = Math.max(min, item.maxAmount());
        int amount = min + (max > min ? rng.nextInt(max - min + 1) : 0);
        return LootStacks.fromAlien(item, Math.max(1, amount));
    }

    private String rarityLabel(String rarity) {
        return switch (rarity) {
            case "rare" -> "&9Редкий";
            case "epic" -> "&dЭпический";
            case "legendary" -> "&6Легендарный";
            default -> "&fОбычный";
        };
    }

    private void spawnSanta() {
        Location loc = schematicManager.getBossSpawnLocation();
        if (loc == null && center != null) {
            loc = center.clone().add(0.5, 3.0, 10.5);
        }
        if (loc == null || loc.getLevel() == null) {
            return;
        }
        loc.setYaw(180f);
        ArmorStand santa = loc.getLevel().spawn(loc, ArmorStand.class, s -> {
            s.setPersistent(false);
            s.setGravity(false);
            s.setInvulnerable(true);
            s.setBasePlate(false);
            s.setArms(true);
            s.setSmall(false);
            s.setCollidable(false);
            s.setNameTagVisible(true);
            s.setNameTag(ColorUtil.color("&c&lСанта"));
            s.setSilent(true);
            s.getPersistentDataContainer().set(santaKey, PersistentDataType.BYTE, (byte) 1);
        });
        if (santa.getEquipment() != null) {
            santa.getEquipment().setChestplate(dyed("minecraft:leather_chestplate", Color.fromRGB(180, 20, 20)));
            santa.getEquipment().setLeggings(dyed("minecraft:leather_leggings", Color.fromRGB(180, 20, 20)));
            santa.getEquipment().setBoots(dyed("minecraft:leather_boots", Color.fromRGB(40, 20, 20)));
            santa.getEquipment().setHelmet(dyed("minecraft:leather_helmet", Color.fromRGB(220, 30, 30)));
            santa.getEquipment().setItemInMainHand(createGift("legendary"));
        }
        this.santaUuid = santa.getUniqueId();
    }

    private Item dyed(String mat, Color color) {
        Item stack = Pnx.item(mat, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta instanceof LeatherArmorMeta leather) {
            leather.setColor(color);
            stack.setItemMeta(leather);
        }
        return stack;
    }

    private void removeSanta() {
        if (santaUuid != null) {
            Entity entity = Bukkit.getEntity(santaUuid);
            if (entity != null) {
                entity.remove();
            }
            santaUuid = null;
        }
    }

    private void spawnHologram() {
        removeHologram();
        if (center == null || center.getLevel() == null) {
            return;
        }
        Location base = hologramLocation();
        base.getChunk().load(true);
        String[] lines = hologramLines();
        for (int i = 0; i < lines.length; i++) {
            Location loc = base.clone().add(0, -0.28 * i, 0);
            final String line = lines[i];
            ArmorStand stand = center.getLevel().spawn(loc, ArmorStand.class, s -> {
                s.setPersistent(false);
                s.setGravity(false);
                s.setInvulnerable(true);
                s.setInvisible(true);
                s.setBasePlate(false);
                s.setArms(false);
                s.setSmall(true);
                s.setCollidable(false);
                s.setNameTagVisible(true);
                s.setNameTag(line);
                s.setSilent(true);
            });
            hologramIds.add(stand.getUniqueId());
        }
    }

    private void refreshHologram() {
        String[] lines = hologramLines();
        if (hologramIds.size() != lines.length) {
            spawnHologram();
            return;
        }
        Location base = hologramLocation();
        for (int i = 0; i < lines.length; i++) {
            Entity entity = Bukkit.getEntity(hologramIds.get(i));
            if (!(entity instanceof ArmorStand stand) || !stand.isValid()) {
                spawnHologram();
                return;
            }
            stand.setNameTag(lines[i]);
            if (base != null) {
                Location home = base.clone().add(0, -0.28 * i, 0);
                if (stand.getLocation().distanceSquared(home) > 0.25) {
                    stand.teleport(home);
                }
            }
        }
    }

    private Location hologramLocation() {
        Location block = shulkerBlockLocation();
        if (block == null) {
            return null;
        }
        return block.clone().add(0.5, 1.33, 0.5);
    }

    private String[] hologramLines() {
        if (!unlocked) {
            long left = Math.max(0L, unlockAtEpoch - System.currentTimeMillis() / 1000L);
            return new String[]{
                    ColorUtil.color("&c&lПодарок Санты"),
                    ColorUtil.color("&eОткроется через " + ColorUtil.formatDuration(left)),
                    ColorUtil.color("&7Потом подарки 3 минуты")
            };
        }
        return new String[]{
                ColorUtil.color("&c&lПодарки летят!"),
                ColorUtil.color("&aРаздача: " + ColorUtil.formatDuration(getSecondsRemaining())),
                ColorUtil.color("&7Обмен: &#E0C912/gifts")
        };
    }

    private void removeHologram() {
        for (UUID id : hologramIds) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null) {
                entity.remove();
            }
        }
        hologramIds.clear();
    }

    private void createBossBar() {
        if (bossBar != null) {
            bossBar.removeAll();
        }
        bossBar = Bukkit.createBossBar(ColorUtil.color("&c&lНовый год"), BarColor.RED, BarStyle.SEGMENTED_10);
        bossBar.setVisible(true);
        refreshBossBar();
    }

    private void refreshBossBar() {
        if (bossBar == null) {
            return;
        }
        int left = getSecondsRemaining();
        if (!unlocked) {
            long wait = Math.max(0L, unlockAtEpoch - System.currentTimeMillis() / 1000L);
            int totalWait = Math.max(1, plugin.getConfig().getInt("newyear.unlock-seconds", 600));
            bossBar.setColor(BarColor.YELLOW);
            bossBar.setProgress(Math.max(0.0, Math.min(1.0, wait / (double) totalWait)));
            bossBar.setTitle(ColorUtil.color("&c&lНовый год &8| &eОткроется "
                    + ColorUtil.formatDuration(wait)));
        } else {
            long total = Math.max(1L, eventEndEpochSeconds - unlockAtEpoch);
            bossBar.setColor(BarColor.RED);
            bossBar.setProgress(Math.max(0.0, Math.min(1.0, left / (double) total)));
            bossBar.setTitle(ColorUtil.color("&c&lПодарки летят &8| &f"
                    + ColorUtil.formatDuration(left)));
        }
    }

    private void playSpawnSound() {
        for (Player player : Pnx.players()) {
            Pnx.play(player.getLocation(), SPAWN_SOUND);
        }
    }

    private void broadcastSpawn() {
        if (center == null) {
            return;
        }
        playSpawnSound();
        Pnx.broadcast(ColorUtil.color("&e┼ &cКарета Санты приземлилась!"));
        Pnx.broadcast(ColorUtil.color("&e┠ &fКрасный шалкер откроется через 10 минут"));
        Pnx.broadcast(ColorUtil.color("&e┠ &fПотом 3 минуты подарки из мешка"));
        Pnx.broadcast(ColorUtil.color("&e┠ &fОбмен: &#E0C912/gifts"));
        Pnx.broadcast(ColorUtil.color("&e┠ &fКоординаты: &#E0C912"
                + center.getFloorX() + " " + center.getFloorY() + " " + center.getFloorZ()));
        Pnx.broadcast(ColorUtil.color("&e┠ &fЛокатор: &#34D711/event gps"));
    }

    private void clearGiftDrops() {
        if (center == null || center.getLevel() == null) {
            return;
        }
        for (Entity entity : center.getLevel().getNearbyEntities(center, ARENA_RADIUS + 8, 10, ARENA_RADIUS + 8)) {
            if (entity instanceof Item item && isGift(item.getItem())) {
                item.remove();
            }
        }
    }

    private Location snapToSurface(Location loc) {
        if (loc == null || loc.getLevel() == null) {
            return loc;
        }
        Level world = loc.getLevel();
        int y = world.getHighestBlockYAt(loc.getFloorX(), loc.getFloorZ(), HeightMap.MOTION_BLOCKING_NO_LEAVES);
        Location snapped = loc.clone();
        snapped.setY(y);
        return snapped;
    }

    private void setChunksForceLoaded(Location loc, boolean loaded) {
        if (loc == null || loc.getLevel() == null) {
            return;
        }
        int cx = loc.getFloorX() >> 4;
        int cz = loc.getFloorZ() >> 4;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                loc.getLevel().getChunkAt(cx + dx, cz + dz).setForceLoaded(loaded);
            }
        }
    }

    private File restoreSnapshotFile() {
        return new File(plugin.getDataFolder(), "schematics/newyear-restore.yml");
    }

    @SuppressWarnings("deprecation")
    public void openExchangeMenu(Player player) {
        sanitizePlayer(player);
        Inventory inv = Bukkit.createInventory(new GiftExchangeHolder(), 27, ColorUtil.color("&8Обмен подарков"));
        Item fill = icon("minecraft:gray_stained_glass_pane", "&7", List.of());
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, fill);
        }
        inv.setItem(10, icon("minecraft:white_shulker_box", "&f&lОбычный подарок",
                List.of("&7Нужен белый шалкер-подарок", "&eНажмите, чтобы обменять")));
        inv.setItem(12, icon("minecraft:light_blue_shulker_box", "&9&lРедкий подарок",
                List.of("&7Нужен голубой шалкер-подарок", "&eНажмите, чтобы обменять")));
        inv.setItem(14, icon("minecraft:magenta_shulker_box", "&d&lЭпический подарок",
                List.of("&7Нужен пурпурный шалкер-подарок", "&eНажмите, чтобы обменять")));
        inv.setItem(16, icon("minecraft:red_shulker_box", "&6&lЛегендарный подарок",
                List.of("&7Нужен красный шалкер-подарок", "&eНажмите, чтобы обменять")));
        Bukkit.getScheduler().scheduleTask(plugin, () -> {
            if (player.isOnline()) {
                player.openInventory(inv);
            }
        });
    }

    public boolean handleInventoryClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof GiftExchangeHolder)) {
            return false;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return true;
        }
        if (event.getClickedInventory() != event.getView().getTopInventory()) {
            return true;
        }
        String rarity = switch (event.getSlot()) {
            case 10 -> "common";
            case 12 -> "rare";
            case 14 -> "epic";
            case 16 -> "legendary";
            default -> null;
        };
        if (rarity == null) {
            return true;
        }
        if (!exchangeBusy.add(player.getUniqueId())) {
            return true;
        }
        Bukkit.getScheduler().scheduleTask(plugin, () -> {
            try {
                exchangeOne(player, rarity);
            } finally {
                exchangeBusy.remove(player.getUniqueId());
            }
        });
        return true;
    }

    public boolean handleInventoryDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof GiftExchangeHolder) {
            event.setCancelled(true);
            return true;
        }
        return false;
    }

    private void exchangeOne(Player player, String rarity) {
        if (!player.isOnline()) {
            return;
        }
        sanitizePlayer(player);
        if (!takeOneGift(player, rarity)) {
            Pnx.play(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS);
            return;
        }
        Item prize = rollLoot(rarity);
        if (prize != null && !prize.getType().isAir()) {
            Map<Integer, Item> leftover = player.getInventory().addItem(prize);
            leftover.values().forEach(drop -> player.getLevel().dropItemNaturally(player.getLocation(), drop));
        }
        Pnx.play(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP);
    }

    private boolean takeOneGift(Player player, String rarity) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            final int slot = i;
            if (consumeGiftSlot(inv.getItem(slot), rarity, stack -> inv.setItem(slot, stack))) {
                return true;
            }
        }
        if (consumeGiftSlot(inv.getItemInOffHand(), rarity, inv::setItemInOffHand)) {
            return true;
        }
        return consumeGiftSlot(player.getItemOnCursor(), rarity, player::setItemOnCursor);
    }

    private boolean consumeGiftSlot(Item stack, String rarity, java.util.function.Consumer<Item> set) {
        if (!isGift(stack) || !rarity.equalsIgnoreCase(giftRarity(stack))) {
            return false;
        }
        if (isSpentGift(stack)) {
            set.accept(null);
            return false;
        }
        String id = giftId(stack);
        if (id != null) {
            markSpent(id);
        }
        if (stack.getCount() <= 1) {
            set.accept(null);
        } else {
            stack.setCount(stack.getCount() - 1);
            set.accept(stack);
        }
        return true;
    }

    private void markSpent(String id) {
        if (id == null || id.isEmpty()) {
            return;
        }
        spentGiftIds.add(id);
        while (spentGiftIds.size() > 8000) {
            String first = spentGiftIds.iterator().next();
            spentGiftIds.remove(first);
        }
        saveSpentIds();
    }

    private void loadSpentIds() {
        File file = spentFile();
        if (!file.exists()) {
            return;
        }
        Config yaml = Pnx.yaml(file);
        for (String id : yaml.getStringList("spent")) {
            if (id != null && !id.isEmpty()) {
                spentGiftIds.add(id);
            }
        }
    }

    private void saveSpentIds() {
        File file = spentFile();
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        Config yaml = new org.powernukkitx.utils.Config();
        yaml.set("spent", new ArrayList<>(spentGiftIds));
        try {
            yaml.save(file);
        } catch (IOException ignored) {
        }
    }

    private File spentFile() {
        return new File(plugin.getDataFolder(), "newyear-spent.yml");
    }

    @SuppressWarnings("deprecation")
    private Item icon(String material, String name, List<String> lore) {
        Item stack = Pnx.item(material, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(name));
            List<String> colored = new ArrayList<>();
            for (String line : lore) {
                colored.add(ColorUtil.color(line));
            }
            meta.setLore(colored);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
