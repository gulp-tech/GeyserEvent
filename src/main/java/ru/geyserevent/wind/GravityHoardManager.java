package ru.geyserevent.wind;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.Server;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Sound;
import org.powernukkitx.block.Block;
import org.powernukkitx.math.BlockFace;
import org.powernukkitx.entity.item.EntityArmorStand;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.Player;
import org.powernukkitx.event.entity.ProjectileHitEvent;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.math.Vector3;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.config.PluginConfig;
import ru.geyserevent.util.ColorUtil;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * «Древний клад» — один эндер-сундук с текстурой ancient-chest, голограмма,
 * таймер по клику, дрожь самого сундука, крышка только в конце, GUI на 54 слота.
 */
public final class GravityHoardManager {

    public static final String REGION_ID = "geyserevent_wind";
    public static final int ARENA_RADIUS = 12;
    public static final int CONE_RADIUS = 9;
    public static final int CONE_HEIGHT = 7;

    private final GeyserEventPlugin plugin;
    private final NamespacedKey chestKey;
    private final Random random = new Random();
    private record SavedBlock(Level world, int x, int y, int z, BlockData data) {
    }

    private final List<SavedBlock> savedBlocks = new ArrayList<>();
    private final Set<String> savedKeys = new HashSet<>();
    private final Set<String> protectedKeys = ConcurrentHashMap.newKeySet();
    private final List<UUID> hologramIds = new ArrayList<>();

    private boolean active;
    private boolean activated;
    private boolean unlocked;
    private boolean lootFilled;
    private Location center;
    private Location chestLocation;
    private long startEpochSeconds;
    private long unlockAtEpoch;
    private long eventEndEpochSeconds;
    private BossBar bossBar;
    private NukkitRunnable tickTask;
    private NukkitRunnable ejectTask;
    private int shakeCounter;
    private int eruptWaves;
    private int bossBarSyncCounter;
    private String eruptTier = "common";
    private final Map<UUID, Long> ejectCooldown = new ConcurrentHashMap<>();

    public GravityHoardManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        this.chestKey = new NamespacedKey(plugin, "wind_chest");
    }

    public boolean startEvent(Location targetCenter, Integer durationSecondsOverride) {
        if (targetCenter == null || targetCenter.getLevel() == null) {
            return false;
        }
        if (!plugin.getConfig().getBoolean("wind.enabled", true)) {
            plugin.getLogger().warning("Ивент «Древний клад» выключен (wind.enabled: false).");
            return false;
        }
        if (plugin.getRiftManager() != null && plugin.getRiftManager().isActive()) {
            plugin.getRiftManager().stopEvent(false);
        }
        if (plugin.getSkibidiToiletManager() != null && plugin.getSkibidiToiletManager().isActive()) {
            plugin.getSkibidiToiletManager().stopEvent();
        }
        if (plugin.getRonaldoEventManager() != null && plugin.getRonaldoEventManager().isActive()) {
            plugin.getRonaldoEventManager().stopEvent();
        }
        stopEvent();

        targetCenter.getChunk().load(true);
        this.active = true;
        this.activated = true;
        this.unlocked = false;
        this.lootFilled = false;
        this.shakeCounter = 0;
        this.eruptWaves = 0;
        this.center = snapToSurface(targetCenter);
        this.eruptTier = rollRarity();
        this.startEpochSeconds = System.currentTimeMillis() / 1000L;

        int wait = Math.max(10, plugin.getConfig().getInt("wind.unlock-seconds", 600));
        int lootSeconds = 180;
        long durationSeconds = (durationSecondsOverride != null && durationSecondsOverride > 0)
                ? durationSecondsOverride
                : (wait + lootSeconds);
        this.unlockAtEpoch = this.startEpochSeconds + wait;
        this.eventEndEpochSeconds = this.startEpochSeconds + durationSeconds;

        setChunksForceLoaded(this.center, true);
        pasteArena(this.center);
        this.chestLocation = mouthLocation(this.center);
        spawnHolograms();
        createBossBar();
        broadcastSpawn();


        startTickLoop();
        startEjectLoop();
        return true;
    }

    public void stopEvent() {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (ejectTask != null) {
            ejectTask.cancel();
            ejectTask = null;
        }
        ejectCooldown.clear();
        clearHolograms();
        this.eruptTier = "common";

        restoreArena();
        if (bossBar != null) {
            bossBar.removeAll();
            bossBar = null;
        }
        if (center != null) {
            setChunksForceLoaded(center, false);
        }
        this.active = false;
        this.activated = false;
        this.unlocked = false;
        this.lootFilled = false;
        this.eruptWaves = 0;
        this.center = null;
        this.chestLocation = null;
    }

    public boolean isEventChest(Block block) {
        return false;
    }

    private static boolean sameBlock(Block block, Location loc) {
        return loc != null
                && block.getLevel().equals(loc.getLevel())
                && block.getX() == loc.getFloorX()
                && block.getY() == loc.getFloorY()
                && block.getZ() == loc.getFloorZ();
    }

    /**
     * @return true — открытие сундука надо отменить (ещё не активирован / идёт отсчёт)
     */
    public boolean handleChestClick(Player player) {
        return false;
    }

    public boolean isLootGui(Inventory inventory) {
        return false;
    }

    public boolean isProtectedBlock(Location loc) {
        if (!active || loc == null || loc.getLevel() == null || center == null) {
            return false;
        }
        if (!loc.getLevel().equals(center.getLevel())) {
            return false;
        }
        return protectedKeys.contains(blockKey(loc.getLevel().getName(), loc.getFloorX(), loc.getFloorY(), loc.getFloorZ()));
    }

    public boolean isInsideArena(Location loc) {
        if (!active || loc == null || loc.getLevel() == null || center == null) {
            return false;
        }
        if (!loc.getLevel().equals(center.getLevel())) {
            return false;
        }
        double dx = loc.getX() - center.getX();
        double dz = loc.getZ() - center.getZ();
        double dy = loc.getY() - center.getY();
        return Math.abs(dx) <= ARENA_RADIUS + 2
                && Math.abs(dz) <= ARENA_RADIUS + 2
                && dy >= -4 && dy <= 16;
    }

    public boolean isActive() {
        return active;
    }

    public boolean isDefeated() {
        return false;
    }

    public Location getCenterLocation() {
        return center;
    }

    public Location getChestLocation() {
        return chestLocation;
    }

    public int getSecondsRemaining() {
        long left = eventEndEpochSeconds - (System.currentTimeMillis() / 1000L);
        return (int) Math.max(0L, left);
    }

    public double getCoreHealth() {
        return 0;
    }

    public double getCoreMaxHealth() {
        return 0;
    }

    public org.powernukkitx.entity.EntityLiving getCoreEntity() {
        return null;
    }

    public void handleCoreDefeated() {
    }

    public void handleShulkerDeath(org.powernukkitx.entity.EntityLiving entity) {
    }

    public boolean isCore(Entity entity) {
        return false;
    }

    public boolean isHoardShulker(Entity entity) {
        return false;
    }

    public boolean isHoardEntity(Entity entity) {
        return false;
    }

    public boolean handleDamage(org.powernukkitx.entity.EntityLiving victim, Player attacker, double damage) {
        return false;
    }

    public void handleChargeHit(ProjectileHitEvent event) {
    }

    public boolean cancelFallInArena(Location loc) {
        return isInCrater(loc);
    }

    public boolean isInCrater(Location loc) {
        if (!active || loc == null || center == null || loc.getLevel() == null) {
            return false;
        }
        if (!loc.getLevel().equals(center.getLevel())) {
            return false;
        }
        double dx = loc.getX() - center.getX();
        double dz = loc.getZ() - center.getZ();
        if (dx * dx + dz * dz > 2.25 * 2.25) {
            return false;
        }
        double dy = loc.getY() - center.getFloorY();
        return dy >= 0.0 && dy <= CONE_HEIGHT + 1.2;
    }

    private void startTickLoop() {
        tickTask = new NukkitRunnable() {
            @Override
            public void run() {
                if (!active) {
                    cancel();
                    return;
                }
                if (getSecondsRemaining() <= 0) {
                    Pnx.broadcast(ColorUtil.color(
                            "&e┼ &cГейзер затих — жерло закрылось."));
                    stopEvent();
                    return;
                }
                long now = System.currentTimeMillis() / 1000L;
                tryUnlock(now);
                int interval = Math.max(1, plugin.getConfig().getInt("wind.erupt-interval-seconds", 3));
                if (unlocked && (now - unlockAtEpoch) % interval == 0) {
                    eruptBurst();
                }
                if (chestLocation != null && chestLocation.getLevel() != null && now % 2 == 0) {
                    chestLocation.getLevel().spawnParticle(Particle.CLOUD,
                            chestLocation, unlocked ? 3 : 1, 0.18, 0.35, 0.18, 0.005);
                }
                refreshHolograms();
                refreshBossBar();
            }
        };
        tickTask.runTaskTimer(plugin, 20L, 20L);
    }

    private void startEjectLoop() {
        ejectTask = new NukkitRunnable() {
            @Override
            public void run() {
                if (!active || center == null || center.getLevel() == null) {
                    return;
                }
                ejectPlayersFromCrater();
            }
        };
        ejectTask.runTaskTimer(plugin, 5L, 5L);
    }

    private void ejectPlayersFromCrater() {
        Level world = center.getLevel();
        double cx = center.getX();
        double cy = center.getFloorY();
        double cz = center.getZ();
        long now = System.currentTimeMillis();
        Sound whoosh = sound("ENTITY_WIND_CHARGE_WIND_BURST", Sound.ENTITY_PLAYER_ATTACK_SWEEP);
        for (Player player : world.getPlayers()) {
            if (player.getGamemode() == Player.SPECTATOR
                    || player.getGamemode() == Player.CREATIVE) {
                continue;
            }
            Location loc = player.getLocation();
            double dx = loc.getX() - cx;
            double dz = loc.getZ() - cz;
            double distSq = dx * dx + dz * dz;
            if (distSq > 2.2 * 2.2) {
                continue;
            }
            double dy = loc.getY() - cy;
            if (dy < 0.15 || dy > CONE_HEIGHT + 0.8) {
                continue;
            }
            Long until = ejectCooldown.get(player.getUniqueId());
            if (until != null && until > now) {
                continue;
            }
            ejectCooldown.put(player.getUniqueId(), now + 400L);
            Vector dir;
            if (distSq < 0.05) {
                dir = new Vector3(random.nextGaussian(), 0, random.nextGaussian());
            } else {
                dir = new Vector3(dx, 0, dz);
            }
            if (dir.lengthSquared() < 0.0001) {
                dir = new Vector3(1, 0, 0);
            }
            dir.normalize().multiply(0.72).setY(0.22);
            player.setVelocity(dir);
            Pnx.play(loc, whoosh);
            Pnx.play(loc, Sound.BLOCK_LAVA_EXTINGUISH);
        }
        if (ejectCooldown.size() > 32) {
            ejectCooldown.entrySet().removeIf(e -> e.getValue() < now);
        }
    }

    private static Sound sound(String name, Sound fallback) {
        try {
            return Sound.valueOf(name);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private void ensureChestBlock() {
        if (chestLocation == null) {
            return;
        }
        if (chestLocation.getBlock().getType() != "minecraft:ender_chest") {
            placeEnderChestBlock();
        }
    }

    private void shakeChest(double progress) {
        Level world = chestLocation.getLevel();
        Location fx = chestLocation.clone().add(0.5, 0.55, 0.5);
        float pitch = (float) (0.55 + progress * 1.1);
        Pnx.play(fx, Sound.BLOCK_ENDER_CHEST_CLOSE) progress * 0.45f, pitch);
        Pnx.play(fx, Sound.BLOCK_STONE_HIT) progress * 0.4f, 0.45f);
        world.spawnParticle(Particle.CRIT, fx, 4 + (int) (progress * 10), 0.28, 0.18, 0.28, 0.04);
        world.spawnParticle(Particle.SMOKE, fx, 2 + (int) (progress * 5), 0.2, 0.12, 0.2, 0.01);
        world.spawnParticle(Particle.BLOCK, fx, 8 + (int) (progress * 12), 0.25, 0.2, 0.25, 0.03,
                "minecraft:ender_chest".createBlockData());
    }

    private void placeEventChest() {
        if (center == null) {
            return;
        }
        Block block = center.getBlock().getRelative(0, 1, 0);
        this.chestLocation = block.getLocation();
        placeEnderChestBlock();
        Level world = block.getLevel();
        Pnx.play(block.getLocation(), Sound.BLOCK_ENDER_CHEST_CLOSE);
        world.spawnParticle(Particle.SCULK_SOUL, block.getLocation().add(0.5, 0.8, 0.5), 16, 0.3, 0.25, 0.3, 0.02);
    }

    private void placeEnderChestBlock() {
        if (chestLocation == null) {
            return;
        }
        Block block = chestLocation.getBlock();
        Object data =
                (Object) "minecraft:ender_chest".createBlockData();
        data.setFacing(BlockFace.SOUTH);
        block.setBlockData(data, false);
        markProtected(block);
        if (block.getState() instanceof Object state) {
            state.getPersistentDataContainer().set(chestKey, PersistentDataType.BYTE, (byte) 1);
            state.update(true, false);
        }
    }

    private void tryUnlock(long now) {
        if (!activated || unlocked) {
            return;
        }
        if (now < unlockAtEpoch) {
            return;
        }
        unlocked = true;
        eruptWaves = 0;
        Pnx.broadcast(ColorUtil.color("&e┼ &#7DF9FFГейзер прорвался!"));
        Pnx.broadcast(ColorUtil.color("&e┠ &fИз жерла идёт " + rarityLabel() + " &fдобыча"));
        Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> {
            if (!active || !unlocked) {
                return;
            }
            knockbackNearby();
            if (chestLocation != null && chestLocation.getLevel() != null) {
                Level world = chestLocation.getLevel();
                Location fx = chestLocation.clone().add(0, (int) 0.4, 0);
                Pnx.play(fx, Sound.ENTITY_GENERIC_EXPLODE);
                Pnx.play(fx, Sound.BLOCK_LAVA_POP);
                world.spawnParticle(Particle.CLOUD, fx, 8, 0.35, 0.6, 0.35, 0.03);
            }
        }, 4L);
        refreshHolograms();
        refreshBossBar();
    }

    private String rarityLabel() {
        return switch (eruptTier == null ? "common" : eruptTier) {
            case "rare" -> "&9&lРедкая";
            case "epic" -> "&d&lЭпическая";
            case "legendary" -> "&6&lЛегендарная";
            default -> "&a&lОбычная";
        };
    }

    private String rarityLabelMasculine() {
        return switch (eruptTier == null ? "common" : eruptTier) {
            case "rare" -> "&9&lРедкий";
            case "epic" -> "&d&lЭпический";
            case "legendary" -> "&6&lЛегендарный";
            default -> "&a&lОбычный";
        };
    }

    private String rollRarity() {
        // Шанс, с которым заспавнится ивент с этой редкостью лута:
        // обычная 40%, редкая 30%, эпическая 20%, легендарная 10%.
        int roll = java.util.concurrent.ThreadLocalRandom.current().nextInt(100);
        if (roll < 40) {
            return "common";
        }
        if (roll < 70) {
            return "rare";
        }
        if (roll < 90) {
            return "epic";
        }
        return "legendary";
    }

    private void keepLidOpen() {
        if (chestLocation == null) {
            return;
        }
        BlockState state = chestLocation.getBlock().getState();
        if (state instanceof Lidded lid && !lid.isOpen()) {
            lid.open();
        }
    }

    private void keepLidClosed() {
        if (chestLocation == null) {
            return;
        }
        BlockState state = chestLocation.getBlock().getState();
        if (state instanceof Lidded lid && lid.isOpen()) {
            lid.close();
        }
    }

    private void knockbackNearby() {
        if (chestLocation == null || chestLocation.getLevel() == null) {
            return;
        }
        Location origin = chestLocation.clone();
        double radius = ARENA_RADIUS + 2;
        double radiusSq = radius * radius;
        for (Player player : chestLocation.getLevel().getPlayers()) {
            if (!plugin.getBedrockService().canParticipate(player) && !player.isOp()) {
                continue;
            }
            if (player.getLocation().distanceSquared(origin) > radiusSq) {
                continue;
            }
            Vector dir = player.getLocation().toVector().subtract(origin.toVector());
            dir.setY(0);
            if (dir.lengthSquared() < 0.04) {
                dir = new Vector3(random.nextGaussian(), 0, random.nextGaussian());
                dir.setY(0);
            }
            if (dir.lengthSquared() < 0.0001) {
                dir = new Vector3(1, 0, 0);
            }
            dir.normalize().multiply(1.75).setY(0.48);
            player.setVelocity(dir);
        }
    }

    private void fillInventory(Inventory inv) {
        inv.clear();
        int slot = 0;
        int size = inv.getSize();
        slot = addTierRolls(inv, slot, size, "common", 2);
        slot = addTierRolls(inv, slot, size, "rare", 1);
        slot = addTierRolls(inv, slot, size, "epic", 1);
        slot = addTierRolls(inv, slot, size, "legendary", 1);
        if (slot == 0) {
            inv.addItem(new Item("minecraft:iron_ingot", 8 + random.nextInt(8)));
            inv.addItem(new Item("minecraft:diamond", 3 + random.nextInt(4)));
            inv.addItem(new Item("minecraft:ancient_debris", 1 + random.nextInt(2)));
        }
    }

    private int addTierRolls(Inventory inv, int slot, int size, String tier, int count) {
        List<PluginConfig.AlienLootItem> pool = plugin.getPluginConfig().getWindLoot(tier);
        if (pool == null || pool.isEmpty()) {
            pool = plugin.getPluginConfig().getWindLoot("common");
        }
        if (pool == null || pool.isEmpty() || count <= 0) {
            return slot;
        }
        for (int i = 0; i < count && slot < size; i++) {
            PluginConfig.AlienLootItem item = pickLoot(pool);
            if (item == null) {
                continue;
            }
            inv.setItem(slot++, stackFromLoot(item));
        }
        return slot;
    }

    private PluginConfig.AlienLootItem pickLoot(List<PluginConfig.AlienLootItem> pool) {
        if (pool == null || pool.isEmpty()) {
            return null;
        }
        for (int i = 0; i < 8; i++) {
            PluginConfig.AlienLootItem item = pool.get(random.nextInt(pool.size()));
            if (random.nextDouble() * 100.0 <= Math.max(8.0, item.chancePercent())) {
                return item;
            }
        }
        return pool.get(random.nextInt(pool.size()));
    }

    private void eruptBurst() {
        if (chestLocation == null || chestLocation.getLevel() == null) {
            return;
        }
        eruptWaves++;
        Level world = chestLocation.getLevel();
        Location mouth = chestLocation.clone().add(0, 0.35, 0);
        Pnx.play(mouth, Sound.BLOCK_LAVA_POP) * 0.4f);
        world.spawnParticle(Particle.CLOUD, mouth, 4, 0.22, 0.55, 0.22, 0.02);
        int throwsCount = 1 + random.nextInt(2);
        for (int i = 0; i < throwsCount; i++) {
            Item stack = eruptStack();
            if (stack == null) {
                continue;
            }
            org.powernukkitx.entity.item.EntityItem dropped = Pnx.drop(mouth, stack);
            dropped.setPickupDelay(12);
            dropped.setVelocity(new Vector3(
                    (random.nextDouble() - 0.5) * 0.55,
                    0.72 + random.nextDouble() * 0.4,
                    (random.nextDouble() - 0.5) * 0.55
            ));
        }
    }

    private Item eruptStack() {
        String tier = eruptTier == null ? "common" : eruptTier;
        List<PluginConfig.AlienLootItem> pool = plugin.getPluginConfig().getWindLoot(tier);
        if (pool == null || pool.isEmpty()) {
            pool = plugin.getPluginConfig().getWindLoot();
        }
        PluginConfig.AlienLootItem item = pickLoot(pool);
        return item == null ? null : stackFromLoot(item);
    }

    private static Particle particle(String name, Particle fallback) {
        try {
            return Particle.valueOf(name);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private Item stackFromLoot(PluginConfig.AlienLootItem item) {
        int min = item.minAmount();
        int max = Math.max(min, item.maxAmount());
        int amount = min + (max > min ? random.nextInt(max - min + 1) : 0);
        return ru.geyserevent.util.LootStacks.fromAlien(item, Math.max(1, amount));
    }

    private Location mouthLocation(Location origin) {
        return new Location(origin.getLevel(), origin.getX(), origin.getFloorY() + 2.15, origin.getZ());
    }

    private void pasteArena(Location origin) {
        restoreArena();
        Level world = origin.getLevel();
        int cx = origin.getFloorX();
        int cy = origin.getFloorY();
        int cz = origin.getFloorZ();
        int r = CONE_RADIUS;
        String magma = mat("MAGMA_BLOCK", "minecraft:netherrack");

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist > r + 0.35) {
                    continue;
                }
                for (int dy = 1; dy <= CONE_HEIGHT + 2; dy++) {
                    Block block = world.getBlock(cx + dx, cy + dy, cz + dz);
                    String type = block.getType();
                    if (type.isAir() || type == "minecraft:cave_air" || type == "minecraft:void_air") {
                        continue;
                    }
                    saveOnce(block);
                    block.setType("minecraft:air", false);
                }

                double t = Math.max(0.0, 1.0 - dist / (r + 0.2));
                int height = (int) Math.round(CONE_HEIGHT * t);
                if (dist > r - 1.2) {
                    height = Math.min(height, 1);
                }
                boolean crater = dist < 2.15;

                if (crater) {
                    setProtected(world, cx + dx, cy, cz + dz, coneShell(dx, 0, dz));
                    setProtected(world, cx + dx, cy + 1, cz + dz, magma);
                    continue;
                }

                for (int h = 0; h <= Math.max(0, height); h++) {
                    if (dist < 2.6 && h >= 2) {
                        continue;
                    }
                    setProtected(world, cx + dx, cy + h, cz + dz, coneShell(dx, h, dz));
                }
                if (dist >= 2.15 && dist < 3.15) {
                    int rim = Math.max(height, 5);
                    for (int h = 2; h <= rim; h++) {
                        setProtected(world, cx + dx, cy + h, cz + dz,
                                h == rim ? magma : coneShell(dx, h, dz));
                    }
                }
            }
        }
        setProtected(world, cx, cy + 1, cz, magma);
    }

    private String coneShell(int dx, int dy, int dz) {
        int n = Math.floorMod(dx * 131 + dz * 197 + dy * 17, 10);
        if (dy == 0) {
            if (n < 4) {
                return "minecraft:stone";
            }
            if (n < 7) {
                return "minecraft:andesite";
            }
            return "minecraft:cobblestone";
        }
        if (n < 3) {
            return "minecraft:stone";
        }
        if (n < 5) {
            return "minecraft:andesite";
        }
        if (n < 7) {
            return "minecraft:cobblestone";
        }
        if (n < 9) {
            return mat("TUFF", "minecraft:andesite");
        }
        return mat("SMOOTH_BASALT", "minecraft:basalt");
    }

    private void setProtected(Level world, int x, int y, int z, String material) {
        Block block = world.getBlock(x, y, z);
        if (block.getType() != material) {
            saveOnce(block);
            block.setType(material, false);
        }
        markProtected(block);
    }

    private void saveOnce(Block block) {
        String key = blockKey(block.getLevel().getName(), block.getX(), block.getY(), block.getZ());
        if (savedKeys.add(key)) {
            savedBlocks.add(new SavedBlock(
                    block.getLevel(),
                    block.getX(),
                    block.getY(),
                    block.getZ(),
                    block.getBlockData().clone()
            ));
        }
    }

    private void markProtected(Block block) {
        protectedKeys.add(blockKey(block.getLevel().getName(), block.getX(), block.getY(), block.getZ()));
    }

    private void restoreArena() {
        for (int i = savedBlocks.size() - 1; i >= 0; i--) {
            SavedBlock saved = savedBlocks.get(i);
            if (saved.world() == null) {
                continue;
            }
            Block block = saved.world().getBlock(saved.x(), saved.y(), saved.z());
            if (!block.getBlockData().matches(saved.data())) {
                block.setBlockData(saved.data(), false);
            }
        }
        savedBlocks.clear();
        savedKeys.clear();
        protectedKeys.clear();
    }

    private static String mat(String name, String fallback) {
        String material = String.matchMaterial(name);
        return material != null ? material : fallback;
    }

    private void spawnHolograms() {
        clearHolograms();
        if (chestLocation == null || chestLocation.getLevel() == null) {
            return;
        }
        double hologramY = (center != null ? center.getFloorY() : chestLocation.getFloorY()) + CONE_HEIGHT + 0.55;
        Location base = new Location(
                chestLocation.getLevel(),
                chestLocation.getX(),
                hologramY,
                chestLocation.getZ()
        );
        String[] lines = hologramLines();
        for (int i = 0; i < lines.length; i++) {
            Location lineLoc = base.clone().add(0, 0.28 * (lines.length - 1 - i), 0);
            String text = lines[i];
            ArmorStand stand = chestLocation.getLevel().spawn(lineLoc, ArmorStand.class, s -> {
                s.setVisible(false);
                s.setGravity(false);
                s.setMarker(true);
                s.setSmall(false);
                s.setBasePlate(false);
                s.setArms(false);
                s.setNameTagVisible(true);
                s.setInvulnerable(true);
                s.setPersistent(false);
                s.setNameTag(text);
            });
            hologramIds.add(stand.getUniqueId());
        }
    }

    private void refreshHolograms() {
        String[] lines = hologramLines();
        if (hologramIds.size() != lines.length || !hologramsAlive()) {
            if (active && chestLocation != null) {
                spawnHolograms();
            }
            return;
        }
        for (int i = 0; i < lines.length; i++) {
            Entity entity = Bukkit.getEntity(hologramIds.get(i));
            if (entity instanceof ArmorStand stand) {
                stand.setNameTag(lines[i]);
                stand.setNameTagVisible(true);
            }
        }
    }

    private boolean hologramsAlive() {
        for (UUID id : hologramIds) {
            Entity entity = Bukkit.getEntity(id);
            if (entity == null || !entity.isValid()) {
                return false;
            }
        }
        return true;
    }

    private String[] hologramLines() {
        String rarity = ColorUtil.color("&fредкость: " + rarityLabel());
        if (!unlocked) {
            long left = Math.max(0L, unlockAtEpoch - System.currentTimeMillis() / 1000L);
            return new String[]{
                    ColorUtil.color("&#7DF9FF&lГейзер"),
                    rarity,
                    ColorUtil.color("&eОткроется через " + ColorUtil.formatDuration(left))
            };
        }
        return new String[]{
                ColorUtil.color("&#34D711&lГейзер открыт"),
                rarity,
                ColorUtil.color("&fЛут из жерла каждые 3 сек")
        };
    }

    private void clearHolograms() {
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
        bossBar = Bukkit.createBossBar(ColorUtil.color("&b&lГейзер"), BarColor.BLUE, BarStyle.SEGMENTED_10);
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
            int totalWait = Math.max(1, plugin.getConfig().getInt("wind.unlock-seconds", 600));
            bossBar.setColor(BarColor.YELLOW);
            bossBar.setProgress(Math.max(0.0, Math.min(1.0, wait / (double) totalWait)));
            bossBar.setTitle(ColorUtil.color("&b&lГейзер &8| " + rarityLabelMasculine()
                    + " &8| &e" + ColorUtil.formatDuration(wait)));
        } else {
            long total = Math.max(1L, eventEndEpochSeconds - unlockAtEpoch);
            bossBar.setColor(BarColor.GREEN);
            bossBar.setProgress(Math.max(0.0, Math.min(1.0, left / (double) total)));
            bossBar.setTitle(ColorUtil.color("&b&lГейзер бьёт &8| " + rarityLabelMasculine()
                    + " &8| &f" + ColorUtil.formatDuration(left)));
        }
        if (bossBarSyncCounter++ % 5 == 0) {
            for (Player player : Pnx.players()) {
                if (plugin.getBedrockService().canParticipate(player)) {
                    bossBar.addPlayer(player);
                }
            }
        }
    }

    private void broadcastSpawn() {
        if (center == null) {
            return;
        }
        int wait = Math.max(10, plugin.getConfig().getInt("wind.unlock-seconds", 600));
        Pnx.broadcast(ColorUtil.color("&e┼ &#7DF9FFГейзер &fзаспавнился!"));
        Pnx.broadcast(ColorUtil.color("&e┠ &fРедкость лута этого ивента: " + rarityLabel()));
        Pnx.broadcast(ColorUtil.color("&e┠ &fВесь лут из жерла будет только этой редкости"));
        Pnx.broadcast(ColorUtil.color("&e┠ &fЧерез &#E0C912" + ColorUtil.formatDuration(wait)
                + " &fжерло откроется"));
        Pnx.broadcast(ColorUtil.color("&e┠ &fКоординаты: &#E0C912"
                + center.getFloorX() + " " + center.getFloorY() + " " + center.getFloorZ()));
        Pnx.broadcast(ColorUtil.color("&e┠ &fЛокатор: &#34D711/event gps"));
    }

    private Location snapToSurface(Location loc) {
        Level world = loc.getLevel();
        int x = loc.getFloorX();
        int z = loc.getFloorZ();
        int y = world.getHighestBlockYAt(x, z);
        return Pnx.loc(world, x + 0.5, y, z + 0.5);
    }

    private void setChunksForceLoaded(Location loc, boolean loaded) {
        if (loc == null || loc.getLevel() == null) {
            return;
        }
        Level world = loc.getLevel();
        int cx = loc.getFloorX() >> 4;
        int cz = loc.getFloorZ() >> 4;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                Chunk chunk = world.getChunkAt(cx + dx, cz + dz);
                chunk.setForceLoaded(loaded);
                if (loaded) {
                    chunk.load(true);
                }
            }
        }
    }

    private static String blockKey(String world, int x, int y, int z) {
        return world + ":" + x + ":" + y + ":" + z;
    }
}
