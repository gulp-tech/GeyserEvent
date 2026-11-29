package ru.geyserevent.mine;

import ru.geyserevent.shim.*;
import org.powernukkitx.utils.Config;
import org.powernukkitx.utils.ConfigSection;
import org.powernukkitx.scheduler.TaskHandler;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.Server;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Sound;
import org.powernukkitx.block.Block;
import org.powernukkitx.math.BlockFace;
import org.powernukkitx.entity.item.EntityArmorStand;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.Player;
import org.powernukkitx.entity.EntityLiving;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.boss.BossAbilityController;
import ru.geyserevent.excavation.BrushTier;
import ru.geyserevent.mine.MinerBackpackManager.MineOreType;
import ru.geyserevent.util.ColorUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Постоянный анархический ивент «Шахта Древних (Жила Жеод)» v1.8.3 (schema-version: 5).
 *
 * Исправления и архитектура v5:
 * 1) Исправлен краш частицы Particle.FLASH в Purpur 26.2 (из-за которого таймер не сбрасывался
 *    и руды обновлялись каждую секунду бесконечно).
 * 2) 2.5-метровый Древний Кузнец стоит НА вершине подиума (centerY + 2.0, не проваливается в блок!)
 *    и имеет увеличенный рост (scale = 1.38).
 * 3) Полностью переработанная цельная схематика 45x45 (schema-version: 5):
 *    - Полноценная сплошная ступенчатая крыша над центральной Ротондой Кузни (без дыр и висящих колец);
 *    - Ни одного блока в воздухе: все деревянные шахтёрские арки стоят на твёрдом полу и имеют сплошные балки;
 *    - Сгруппированные реалистичные жилы руд по секторам (Медно-Железная, Золотая, Изумрудная, Алмазно-Древняя),
 *      которые при обновлении сохраняют тип своей жилы, а не превращаются в разноцветную «кашу».
 */
public class AncientMineManager {

    private static final int CURRENT_MINE_SCHEMA_VERSION = 13;
    public static final int MINE_RADIUS = 24;
    public static final double MINE_ZONE_LIMIT = 26.5;
    /** Верхняя кромка crater-lobby (трава). Origin ставится так, чтобы кромка была на уровне земли. */
    private static final int RIM_DY = 9;
    private static final int FLOOR_DY = -2;
    /** Широкая каменная лестница к южной кромке (относительно origin). */
    private static final int LIFT_DX = -1;
    private static final int LIFT_WIDTH = 3;
    private static final int LIFT_START_DZ = 6;
    private static final int LIFT_STEPS = 10;
    /** Мини-пещера в crater-lobby (относительно центра 0,0). */
    private static final double NPC_DX = -10.0;
    private static final double NPC_DY = -1.0;
    private static final double NPC_DZ = -16.0;
    private static final float NPC_YAW = -30.0f;

    private final GeyserEventPlugin plugin;
    private final File schematicFile;
    private final File backupFile;

    private final List<BlockEntry> cachedSchematic = new ArrayList<>();
    private final List<Offset> geodePoolOffsets = new ArrayList<>();
    private final Set<BlockKey> protectedBlocks = new HashSet<>();
    private final Set<BlockKey> activeGeodeBlocks = new HashSet<>();
    private final Set<BlockKey> mineableOreSpots = new HashSet<>();
    private final Map<BlockKey, String> defaultOreMaterials = new HashMap<>();
    private final Set<BlockKey> anvilStations = new HashSet<>();

    private Location centerLocation;
    private UUID blacksmithUuid;
    private final List<UUID> hologramUuids = new ArrayList<>();

    private TaskHandler mainTickTask;
    private TaskHandler particleTask;
    private TaskHandler blacksmithPinTask;
    private int secondsUntilFullRegen = 180;
    private int regenCycleCounter = 0;
    private boolean richVeinActive = false;
    private boolean mineActive = false;

    /**
     * Время последней полной очистки территории шахты. Полная очистка (обход 25 чанков
     * со всеми сущностями) делается не чаще раза в 15 секунд, поэтому на людном сервере
     * телепорты игроков не могут вызвать серию сканов чанков.
     */
    private long lastBlacksmithCleanupMillis = 0L;

    /**
     * Время последнего вызова проверки Кузнеца из события (телепорт/смена мира).
     * Главный тик шахты и так проверяет Кузнеца раз в секунду.
     */
    private long lastBlacksmithEventCheckMillis = 0L;

    public record BlockEntry(int dx, int dy, int dz, BlockData blockData, boolean geodeSpot) {
    }

    public record Offset(int dx, int dy, int dz) {
    }

    public record BlockKey(String world, int x, int y, int z) {
        public static BlockKey of(Block block) {
            return new BlockKey(block.getLevel().getName(), block.getFloorX(), block.getFloorY(), block.getFloorZ());
        }

        public static BlockKey of(Level world, int x, int y, int z) {
            return new BlockKey(world.getName(), x, y, z);
        }
    }

    public AncientMineManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        File schemFolder = new File(plugin.getDataFolder(), "schematics");
        if (!schemFolder.exists()) {
            schemFolder.mkdirs();
        }
        this.schematicFile = new File(schemFolder, "ancient_mine.schem.yml");
        this.backupFile = new File(plugin.getDataFolder(), "mine_terrain_backup.yml");
        ensureDefaultMineSchematic();
        loadMineSchematic();
    }

    /**
     * Запускает постоянный ивент «Шахта Древних» на 0 ~ 0 при старте сервера.
     * Гарантированно удаляет старого НПС, старые голограммы, старые стойки рюкзаков и перезаписывает схему v5.
     */
    public void initializePermanentMine() {
        if (!plugin.getConfig().getBoolean("ancient-mine.enabled", true)) {
            plugin.getLogger().info("Постоянный ивент «Шахта Древних» отключён в config.yml.");
            return;
        }

        String worldName = plugin.getConfig().getString("ancient-mine.world", plugin.getPluginConfig().getWorldName());
        Level world = Pnx.world(worldName);
        if (world == null && !Bukkit.getWorlds().isEmpty()) {
            world = Bukkit.getWorlds().iterator().next();
        }
        if (world == null) {
            plugin.getLogger().warning("Не найден мир для постоянного ивента «Шахта Древних»!");
            return;
        }

        int centerX = plugin.getConfig().getInt("ancient-mine.center-x", 0);
        int centerZ = plugin.getConfig().getInt("ancient-mine.center-z", 0);

        for (int cx = (centerX - MINE_RADIUS - 16) >> 4; cx <= (centerX + MINE_RADIUS + 16) >> 4; cx++) {
            for (int cz = (centerZ - MINE_RADIUS - 16) >> 4; cz <= (centerZ + MINE_RADIUS + 16) >> 4; cz++) {
                world.loadChunk(cx, cz, true);
            }
        }

        Integer preservedCenterY = null;
        boolean schemaUpgrade = false;
        if (backupFile.exists()) {
            Config backupYml = Pnx.yaml(backupFile);
            if (backupYml.get("center-y") != null) {
                preservedCenterY = backupYml.getInt("center-y");
            }
            int backupSchemaVer = backupYml.getInt("backup-schema-version", 1);
            if (backupSchemaVer < CURRENT_MINE_SCHEMA_VERSION) {
                plugin.getLogger().info("Обнаружена старая постройка Шахты Древних (v" + backupSchemaVer
                        + "). Выполняется полный откат и перезапись на новую архитектуру v" + CURRENT_MINE_SCHEMA_VERSION + "...");
                restoreOrCaptureTerrain(world, centerX, centerZ, true);
                backupFile.delete();
                schemaUpgrade = true;
                preservedCenterY = null;
            }
        }

        int configuredY = plugin.getConfig().getInt("ancient-mine.center-y", -9999);
        int centerY;
        if (configuredY != -9999) {
            centerY = configuredY;
        } else if (!schemaUpgrade && preservedCenterY != null) {
            centerY = preservedCenterY;
        } else {
            int rimY = resolveTerrainY(world, centerX, centerZ);
            centerY = rimY - RIM_DY;
        }
        this.centerLocation = Pnx.loc(world, centerX + 0.5, centerY, centerZ + 0.5);

        purgeOldMineEntities(world, centerX, centerY, centerZ);
        if (plugin.getMinerBackpackManager() != null) {
            plugin.getMinerBackpackManager().purgeOrphanedBackpackStands();
        }

        restoreOrCaptureTerrain(world, centerX, centerZ, false);
        clearLeftoverMineVolume(world, centerX, centerZ, centerY + RIM_DY);
        pasteMineSchematic(this.centerLocation);

        spawnOrVerifyBlacksmith();
        this.secondsUntilFullRegen = getRegenIntervalSeconds();
        regenerateVeinsAndGeodes(true, false);

        this.mineActive = true;
        startTasks();

        Location rim = getSafeRimLocation();
        if (rim != null) {
            try {
                world.setSpawnLocation(rim);
            } catch (Throwable ignored) {
            }
            for (Player online : world.getPlayers().values()) {
                rescueIfBuried(online);
            }
        }

        plugin.getLogger().info("Постоянный ивент «Шахта Древних (crater-lobby, v9)» активен на "
                + centerX + " " + centerY + " " + centerZ + " (" + world.getName()
                + "), кромка Y=" + (centerY + RIM_DY) + "!");
    }

    public Location getSafeRimLocation() {
        if (centerLocation == null || centerLocation.getLevel() == null) {
            return null;
        }
        return Pnx.loc(
                centerLocation.getLevel(),
                centerLocation.getX(),
                centerLocation.getFloorY() + RIM_DY + 1.0,
                centerLocation.getZ()
        );
    }

    public void rescueIfBuried(Player player) {
        if (!mineActive || player == null || !player.isOnline() || centerLocation == null || player.getLocation() == null) {
            return;
        }
        Location loc = player.getLocation();
        if (!isPlayerInsideMineZone(loc) && !isInsideMineProtection(loc)) {
            return;
        }
        Location rim = getSafeRimLocation();
        if (rim == null) {
            return;
        }
        Block feet = loc.getLevelBlock();
        Block head = Pnx.offset(feet, 0, 1, 0);
        boolean buried = Pnx.isSolid(feet) || Pnx.isSolid(head);
        boolean inPit = loc.getY() < rim.getY() - 0.5;
        if (!buried && !inPit) {
            return;
        }
        player.teleport(rim);
    }

    /**
     * Проверка Кузнеца из игровых событий (телепортация, смена мира, загрузка чанков).
     * Главный тик шахты проверяет Кузнеца раз в секунду, поэтому здесь стоит троттлинг:
     * иначе каждый /warp и /home вызывал бы обход чанков карьера.
     */
    public void verifyBlacksmithFromEvent() {
        long now = System.currentTimeMillis();
        if (now - lastBlacksmithEventCheckMillis < 2_000L) {
            return;
        }
        lastBlacksmithEventCheckMillis = now;
        spawnOrVerifyBlacksmith();
    }

    private void purgeOldMineEntities(Level world, int centerX, int centerY, int centerZ) {
        int baseCx = centerX >> 4;
        int baseCz = centerZ >> 4;
        // Удерживаем все 4 центральных чанка вокруг (0 ~ 0): (-1,-1), (-1,0), (0,-1), (0,0)
        for (int cx = baseCx - 1; cx <= baseCx; cx++) {
            for (int cz = baseCz - 1; cz <= baseCz; cz++) {
                world.loadChunk(cx, cz, true);
            }
        }

        for (int cx = baseCx - 3; cx <= baseCx + 3; cx++) {
            for (int cz = baseCz - 3; cz <= baseCz + 3; cz++) {
                world.loadChunk(cx, cz, true);
                var loaded = world.getChunkEntities(cx, cz);
                if (loaded == null) {
                    continue;
                }
                for (Entity entity : loaded.values()) {
                    if (entity instanceof Player || entity instanceof org.powernukkitx.entity.item.EntityItem) {
                        continue;
                    }
                    if (entity instanceof org.powernukkitx.entity.passive.EntityVillager
                            || entity instanceof org.powernukkitx.entity.passive.EntityVillagerV2
                            || entity instanceof org.powernukkitx.entity.item.EntityArmorStand) {
                        Pnx.remove(entity);
                    } else if (isInsideMineProtection(entity.getLocation())) {
                        Pnx.remove(entity);
                    }
                }
            }
        }

        Location center = Pnx.loc(world, centerX + 0.5, centerY, centerZ + 0.5);
        var nearby = world.getEntities(center, 60.0, true);
        if (nearby != null) {
            for (Entity entity : nearby) {
                if (entity instanceof Player || entity instanceof org.powernukkitx.entity.item.EntityItem) {
                    continue;
                }
                if (entity instanceof org.powernukkitx.entity.passive.EntityVillager
                        || entity instanceof org.powernukkitx.entity.passive.EntityVillagerV2
                        || entity instanceof org.powernukkitx.entity.item.EntityArmorStand) {
                    Pnx.remove(entity);
                } else if (isInsideMineProtection(entity.getLocation())) {
                    Pnx.remove(entity);
                }
            }
        }
        blacksmithUuid = null;
        hologramUuids.clear();
    }

    /**
     * Вызывается мгновенно в момент подгрузки сущностей чанка с диска (EntitiesLoadEvent / ChunkLoadEvent),
     * когда игрок подходит к 0 ~ 0. Сразу удаляет любые старые ArmorStand и лишних жителей во всех
     * соседних чанках (-3..+3), чтобы у игрока не проседал FPS при приближении к НПС!
     */
    public void onChunkEntitiesLoaded(org.powernukkitx.level.Level level, int chunkX, int chunkZ, List<Entity> entities) {
        if (centerLocation == null || centerLocation.getLevel() == null || level == null) {
            return;
        }
        if (!level.equals(centerLocation.getLevel())) {
            return;
        }
        int baseCx = centerLocation.getFloorX() >> 4;
        int baseCz = centerLocation.getFloorZ() >> 4;
        if (Math.abs(chunkX - baseCx) > 3 || Math.abs(chunkZ - baseCz) > 3) {
            return;
        }

        Location npcLoc = blacksmithLocation();
        for (Entity entity : entities) {
            if (entity == null || entity instanceof Player || entity instanceof org.powernukkitx.entity.item.EntityItem) {
                continue;
            }
            if (entity instanceof org.powernukkitx.entity.item.EntityArmorStand stand) {
                if (plugin.getMinerBackpackManager() == null
                        || !plugin.getMinerBackpackManager().isActiveMountedBackpackStand(stand)) {
                    Pnx.remove(stand);
                }
                continue;
            }
            if (entity instanceof org.powernukkitx.entity.passive.EntityVillager
                    || entity instanceof org.powernukkitx.entity.passive.EntityVillagerV2) {
                if (blacksmithUuid != null && entity.getUniqueId().equals(blacksmithUuid) && !entity.isClosed() && entity.isAlive()) {
                    continue;
                }
                if (blacksmithUuid == null && !entity.isClosed() && entity.isAlive() && entity.getLocation().distanceSquared(npcLoc) <= 16.0) {
                    blacksmithUuid = entity.getUniqueId();
                    continue;
                }
                Pnx.remove(entity);
                continue;
            }
            if (isInsideMineProtection(entity.getLocation())) {
                Pnx.remove(entity);
            }
        }
    }

    private int resolveGroundY(Level world, int x, int z) {
        int configuredY = plugin.getConfig().getInt("ancient-mine.center-y", -9999);
        if (configuredY != -9999) {
            return configuredY;
        }
        if (backupFile.exists()) {
            Config yml = Pnx.yaml(backupFile);
            if (yml.exists("center-y")) {
                return yml.getInt("center-y", 64);
            }
        }
        return resolveTerrainY(world, x, z) - RIM_DY;
    }

    /**
     * Высота поверхности земли ВОКРУГ шахты (не по листьям джунглей и не по висящему острову на 0 0).
     */
    private int resolveTerrainY(Level world, int x, int z) {
        int[][] offsets = {
                {36, 0}, {-36, 0}, {0, 36}, {0, -36},
                {32, 32}, {32, -32}, {-32, 32}, {-32, -32},
                {40, 8}, {-40, -8}, {8, 40}, {-8, -40}
        };
        List<Integer> samples = new ArrayList<>();
        for (int[] o : offsets) {
            int sy = scanSolidSurfaceY(world, x + o[0], z + o[1]);
            if (sy != Integer.MIN_VALUE) {
                samples.add(sy);
            }
        }
        if (samples.isEmpty()) {
            int fallback = scanSolidSurfaceY(world, x, z);
            return fallback == Integer.MIN_VALUE ? 64 : fallback;
        }
        java.util.Collections.sort(samples);
        return samples.get(samples.size() / 2);
    }

    private int scanSolidSurfaceY(Level world, int x, int z) {
        int highest = world.getHighestBlockAt(x, z);
        for (int y = Math.min(world.getMaxHeight() - 2, highest + 2); y >= world.getMinHeight() + 8; y--) {
            String m = world.getBlock(x, y, z).getId();
            if (isTerrainSurface(m)) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    private boolean isTerrainSurface(String m) {
        if (m == null || Pnx.isAir(m)) {
            return false;
        }
        String n = m.toUpperCase();
        if (n.contains("LEAVES") || n.contains("LOG") || n.contains("WOOD")
                || n.contains("STEM") || n.contains("HYPHAE") || n.contains("FENCE")
                || n.contains("SLAB") || n.contains("STAIR") || n.contains("PLANK")
                || n.contains("VINE") || n.contains("BAMBOO") || n.contains("MUSHROOM")
                || n.contains("GLASS") || n.contains("BANNER") || n.contains("SIGN")) {
            return false;
        }
        return true;
    }

    private boolean isFoliageOrTree(String m) {
        if (m == null || Pnx.isAir(m)) {
            return false;
        }
        String n = m.toUpperCase();
        return n.contains("LEAVES") || n.contains("LOG") || n.contains("VINE")
                || n.contains("BAMBOO") || n.contains("SAPLING") || n.contains("FERN")
                || n.contains("FLOWER") || n.contains("MUSHROOM") || n.contains("COCOA")
                || n.contains("MOSS") || n.contains("SNOW") || n.equals("GRASS")
                || n.equals("SHORT_GRASS") || n.equals("TALL_GRASS")
                || n.contains("ROOTS") || n.contains("HANGING");
    }

    public int getRegenIntervalSeconds() {
        return Math.max(45, plugin.getConfig().getInt("ancient-mine.regen-interval-seconds", 180));
    }

    public int getActiveGeodesPerCycle() {
        int base = Math.max(12, plugin.getConfig().getInt("ancient-mine.geodes-per-cycle", 20));
        return richVeinActive ? (int) Math.round(base * 1.4) : base;
    }

    private void startTasks() {
        stopTasks();

        mainTickTask = new NukkitRunnable() {
            @Override
            public void run() {
                if (!mineActive || centerLocation == null || centerLocation.getLevel() == null) {
                    return;
                }
                spawnOrVerifyBlacksmith();
                secondsUntilFullRegen--;

                if (secondsUntilFullRegen == 30) {
                    notifyNearbyMiners(ColorUtil.color(
                            "&e┠ " + plugin.getPluginConfig().getIconMine() + " &6Шахта Древних (0 ~ 0) &8» &fРудная жила и древние жеоды обновятся через &e30 сек.&f!"
                    ));
                }

                if (secondsUntilFullRegen <= 0) {
                    // Сначала сбрасываем таймер, чтобы он НИКОГДА не зациклился!
                    secondsUntilFullRegen = getRegenIntervalSeconds();
                    regenCycleCounter++;
                    richVeinActive = (regenCycleCounter % 3 == 0);
                    try {
                        regenerateVeinsAndGeodes(false, true);
                    } catch (Throwable t) {
                        plugin.getLogger().warning("Ошибка при обновлении жил Шахты Древних: " + t.getMessage());
                    }
                }

            }
        }.runTaskTimer(plugin, 20L, 20L);

        blacksmithPinTask = Pnx.repeat(plugin, this::pinLoadedBlacksmith, 1, 1);
    }

    private void notifyNearbyMiners(String message) {
        if (centerLocation == null || centerLocation.getLevel() == null) {
            return;
        }
        var players = centerLocation.getLevel().getPlayers();
        if (players == null) {
            return;
        }
        for (Player p : players.values()) {
            if (p != null && p.getLocation().distanceSquared(centerLocation) <= 65.0 * 65.0) {
                p.sendMessage(message);
            }
        }
    }

    private void stopTasks() {
        if (mainTickTask != null) {
            mainTickTask.cancel();
            mainTickTask = null;
        }
        if (particleTask != null) {
            particleTask.cancel();
            particleTask = null;
        }
        if (blacksmithPinTask != null) {
            blacksmithPinTask.cancel();
            blacksmithPinTask = null;
        }
    }

    public void shutdownMine(boolean restoreTerrain) {
        stopTasks();
        removeBlacksmithAndHologram();
        if (restoreTerrain && centerLocation != null && centerLocation.getLevel() != null) {
            restoreOrCaptureTerrain(centerLocation.getLevel(), centerLocation.getFloorX(), centerLocation.getFloorZ(), true);
        }
        protectedBlocks.clear();
        activeGeodeBlocks.clear();
        mineableOreSpots.clear();
        defaultOreMaterials.clear();
        anvilStations.clear();
        mineActive = false;
    }

    /**
     * Обновляет все вскопанные рудные жилы (сохраняя родной тип жилы в каждом секторе, без «каши»!)
     * и пробуждает Древние жеоды. Пишет оповещение в чат (без БоссБара).
     */
    public void regenerateVeinsAndGeodes(boolean silent, boolean announceInChat) {
        if (centerLocation == null || centerLocation.getLevel() == null) {
            return;
        }
        Level w = centerLocation.getLevel();
        int ox = centerLocation.getFloorX();
        int oy = centerLocation.getFloorY();
        int oz = centerLocation.getFloorZ();

        // 1. Восстанавливаем все рудные точки строго в их родной материал жилы (чтобы жилы были аккуратными!)
        for (BlockKey oreKey : mineableOreSpots) {
            String veinMat = defaultOreMaterials.getOrDefault(oreKey, "minecraft:deepslate_gold_ore");
            Block b = w.getBlock(oreKey.x(), oreKey.y(), oreKey.z());
            if (!Pnx.idEq(b, veinMat)) {
                Pnx.setType(b, veinMat);
            }
        }

        // 2. Сбрасываем старые жеоды в красивый аметистовый блок (без белых пятен кальцита!)
        for (BlockKey oldKey : activeGeodeBlocks) {
            Block b = w.getBlock(oldKey.x(), oldKey.y(), oldKey.z());
            Pnx.setType(b, "minecraft:amethyst_block");
            Block above = b.getSide(BlockFace.UP);
            if (Pnx.idEq(above, "minecraft:amethyst_cluster") || Pnx.idEq(above, "minecraft:large_amethyst_bud")) {
                Pnx.setType(above, "minecraft:air");
            }
        }
        activeGeodeBlocks.clear();

        if (!geodePoolOffsets.isEmpty()) {
            List<Offset> shuffled = new ArrayList<>(geodePoolOffsets);
            java.util.Collections.shuffle(shuffled, ThreadLocalRandom.current());
            int count = Math.min(getActiveGeodesPerCycle(), shuffled.size());

            for (int i = 0; i < count; i++) {
                Offset off = shuffled.get(i);
                Block b = w.getBlock(ox + off.dx(), oy + off.dy(), oz + off.dz());
                Pnx.setType(b, "minecraft:budding_amethyst");

                Block above = b.getSide(BlockFace.UP);
                if (Pnx.idEq(above, "minecraft:air") || Pnx.idEq(above, "minecraft:amethyst_cluster")) {
                    Pnx.setType(above, "minecraft:amethyst_cluster");
                }
                activeGeodeBlocks.add(BlockKey.of(b));
            }
        }

        if (!silent) {
            Pnx.play(centerLocation, Sound.CHIME_AMETHYST_BLOCK);
            Pnx.play(centerLocation, Sound.RANDOM_ANVIL_LAND);
            // Используем END_ROD вместо FLASH (т.к. FLASH в Purpur 26.2 требует Color!)
            Pnx.particle(centerLocation, "enchant");
        }

        if (announceInChat) {
            if (richVeinActive) {
                Pnx.broadcast(ColorUtil.color(
                        "&e┠ " + plugin.getPluginConfig().getIconMine() + " &#FFB81C&lШахта Древних (0 ~ 0) &8» &fПробудилась &#34D711&lБОГАТАЯ РУДНАЯ ЖИЛА&f! В карьере обновились все руды и &d"
                                + activeGeodeBlocks.size() + " древних жеод&f!"
                ));
            } else {
                Pnx.broadcast(ColorUtil.color(
                        "&e┠ " + plugin.getPluginConfig().getIconMine() + " &#FFB81CШахта Древних (0 ~ 0) &8» &fРудные жилы обновились! Пробудилось &a"
                                + activeGeodeBlocks.size() + " древних жеод&f."
                ));
            }
        }
    }

    /**
     * Обрабатывает ломание блока игроком в «Шахте Древних»:
     * 1) Если это Древняя жеода или Кристалл аметиста — предмет жеоды падает НА ПОЛ!
     * 2) Если это рудная жила — кастомная руда падает НА ПОЛ, а блок временно становится глубинным сланцем!
     */
    public boolean handleMineBlockBreak(Player player, Block block) {
        if (!mineActive || centerLocation == null || !block.getLevel().equals(centerLocation.getLevel())) {
            return false;
        }
        BlockKey key = BlockKey.of(block);

        if (!activeGeodeBlocks.contains(key) && Pnx.idEq(block, "minecraft:amethyst_cluster")) {
            Block below = block.getSide(BlockFace.DOWN);
            BlockKey belowKey = BlockKey.of(below);
            if (activeGeodeBlocks.contains(belowKey)) {
                mineGeodeNode(player, below, belowKey);
                return true;
            }
        }

        if (activeGeodeBlocks.contains(key)) {
            mineGeodeNode(player, block, key);
            return true;
        }

        if (mineableOreSpots.contains(key)) {
            MineOreType oreType = MineOreType.fromBlockMaterial(block.getId());
            if (oreType != null) {
                mineOreNode(player, block, oreType);
            }
            return true;
        }

        return isInsideMineProtection(block.getLocation());
    }

    private void mineGeodeNode(Player player, Block geodeBlock, BlockKey key) {
        if (!plugin.getBedrockService().canParticipate(player)) {
            player.sendMessage(plugin.getPluginConfig().getMsgOnlyBedrock());
            return;
        }

        activeGeodeBlocks.remove(key);
        Pnx.setType(geodeBlock, "minecraft:amethyst_block");
        Block above = geodeBlock.getSide(BlockFace.UP);
        if (Pnx.idEq(above, "minecraft:amethyst_cluster") || Pnx.idEq(above, "minecraft:large_amethyst_bud")) {
            Pnx.setType(above, "minecraft:air");
        }

        BrushTier tier = rollGeodeTierForPlayer(player);
        Item geodeItem = plugin.getBrushLootManager().createGeodeItem(tier);

        Location dropLoc = geodeBlock.getLocation().add(0.5, 0.65, 0.5);
        geodeBlock.getLevel().dropItem(dropLoc, geodeItem);
        plugin.getMinerBackpackManager().incrementTotalMined(player.getUniqueId(), 1);

        Level w = geodeBlock.getLevel();
        Pnx.play(dropLoc, Sound.BREAK_AMETHYST_CLUSTER);
        Pnx.play(dropLoc, Sound.RANDOM_ORB);
        // Оптимизация FPS (v1.9.8): эффект добычи видит ТОЛЬКО сам игрок,
        // поэтому при 20 шахтёрах в карьере частиц на клиентах в 20 раз меньше
        Pnx.particle(dropLoc);

        String tierLabel = switch (tier) {
            case COMMON -> "&aКварцевая жеода";
            case EPIC -> "&dАметистовая жеода";
            case LEGENDARY -> "&6Магмовая жеода Древних";
        };
        Pnx.actionBar(player, ColorUtil.color(tierLabel));
    }

    private void mineOreNode(Player player, Block oreBlock, MineOreType oreType) {
        if (!plugin.getBedrockService().canParticipate(player)) {
            player.sendMessage(plugin.getPluginConfig().getMsgOnlyBedrock());
            return;
        }

        Pnx.setType(oreBlock, "minecraft:cobbled_deepslate");

        Item oreDrop = plugin.getMinerBackpackManager().createMineOreItem(oreType, 1);
        Location dropLoc = oreBlock.getLocation().add(0.5, 0.55, 0.5);
        oreBlock.getLevel().dropItem(dropLoc, oreDrop);
        plugin.getMinerBackpackManager().incrementTotalMined(player.getUniqueId(), 1);

        Level w = oreBlock.getLevel();
        Pnx.play(dropLoc, Sound.DIG_DEEPSLATE);
        // Оптимизация FPS: частицы добычи только для самого игрока
        Pnx.particle(dropLoc);

        int carried = plugin.getMinerBackpackManager().countCarriedMineItems(player);
        int maxCap = plugin.getMinerBackpackManager().getBackpackCapacity(player.getUniqueId());
        int lvl = plugin.getMinerBackpackManager().getBackpackLevel(player.getUniqueId());
        Pnx.actionBar(player, ColorUtil.color("&eРуда: " + carried + "/" + maxCap + " &8[&fур. " + lvl + "&8]"));
    }

    private BrushTier rollGeodeTierForPlayer(Player player) {
        int bonus = plugin.getMinerBackpackManager() != null
                ? plugin.getMinerBackpackManager().getGeodeBonusPercent(player.getUniqueId())
                : 0;
        int wCommon = Math.max(10, plugin.getConfig().getInt("ancient-mine.weights.common", 35) - bonus);
        int wEpic = Math.max(1, plugin.getConfig().getInt("ancient-mine.weights.epic", 40));
        int wLeg = Math.max(1, plugin.getConfig().getInt("ancient-mine.weights.legendary", 25) + bonus);
        int total = wCommon + wEpic + wLeg;
        int roll = ThreadLocalRandom.current().nextInt(total);
        if (roll < wCommon) {
            return BrushTier.COMMON;
        } else if (roll < wCommon + wEpic) {
            return BrushTier.EPIC;
        } else {
            return BrushTier.LEGENDARY;
        }
    }

    public boolean handleBlacksmithOrAnvilInteract(Player player) {
        if (!mineActive || centerLocation == null) {
            return false;
        }
        if (!plugin.getBedrockService().canParticipate(player)) {
            player.sendMessage(plugin.getPluginConfig().getMsgOnlyBedrock());
            return true;
        }
        plugin.getMinerBackpackManager().openForgeAndBackpackMenu(player);
        return true;
    }

    public boolean handleBlacksmithInteract(Player player) {
        return handleBlacksmithOrAnvilInteract(player);
    }

    public boolean isInsideMineTerritory(Location loc) {
        return isInsideMineProtection(loc);
    }

    public boolean isAnvilStation(Block block) {
        if (!mineActive || block == null) {
            return false;
        }
        if (anvilStations.contains(BlockKey.of(block))) {
            return true;
        }
        String m = block.getId();
        if (Pnx.idEq(m, "minecraft:anvil") || Pnx.idEq(m, "minecraft:chipped_anvil") || Pnx.idEq(m, "minecraft:damaged_anvil")
                || Pnx.idEq(m, "minecraft:blast_furnace") || Pnx.idEq(m, "minecraft:smithing_table")) {
            return isInsideMineProtection(block.getLocation());
        }
        return false;
    }

    public boolean isBlacksmithNpc(Entity entity) {
        if (!isVillagerNpc(entity)) {
            return false;
        }
        if (blacksmithUuid != null && blacksmithUuid.equals(entity.getUniqueId())) {
            return true;
        }
        return isInsideMineProtection(entity.getLocation());
    }

    public boolean isInsideMineProtection(Location loc) {
        if (!mineActive || centerLocation == null || loc == null || loc.getLevel() == null) {
            return false;
        }
        if (!loc.getLevel().equals(centerLocation.getLevel())) {
            return false;
        }
        int dx = Math.abs(loc.getFloorX() - centerLocation.getFloorX());
        int dz = Math.abs(loc.getFloorZ() - centerLocation.getFloorZ());
        int dy = loc.getFloorY() - centerLocation.getFloorY();
        return dx <= MINE_RADIUS + 1 && dz <= MINE_RADIUS + 1 && dy >= -14 && dy <= 18;
    }

    public boolean isPlayerInsideMineZone(Location loc) {
        if (!mineActive || centerLocation == null || loc == null || loc.getLevel() == null) {
            return false;
        }
        if (!loc.getLevel().equals(centerLocation.getLevel())) {
            return false;
        }
        double dx = loc.getX() - centerLocation.getX();
        double dz = loc.getZ() - centerLocation.getZ();
        double dy = loc.getY() - centerLocation.getY();
        return (dx * dx + dz * dz) <= (MINE_ZONE_LIMIT * MINE_ZONE_LIMIT) && dy >= -14.0 && dy <= 18.0;
    }

    // =========================================================================
    // 2.5-МЕТРОВЫЙ ДРЕВНИЙ КУЗНЕЦ НА ВЕРШИНЕ ПОДИУМА (centerY + 2.0)
    // =========================================================================

    public void spawnOrVerifyBlacksmith() {
        if (centerLocation == null || centerLocation.getLevel() == null) {
            return;
        }
        Level w = centerLocation.getLevel();
        Location npcLoc = blacksmithLocation();

        // 1. Если в радиусе 64 блоков от 0 ~ 0 нет ни одного игрока — НЕ трогаем чанки и НЕ спавним НПС!
        //    Когда рядом нет игроков, чанки выгружают свои сущности (isEntitiesLoaded() == false),
        //    и попытка спавнить НПС каждую секунду накапливала сотни сущностей в чанке!
        boolean anyPlayerNear = false;
        var online = w.getPlayers();
        if (online != null) {
            for (Player p : online.values()) {
                if (p != null && p.isOnline() && p.getLocation().distanceSquared(npcLoc) <= 64.0 * 64.0) {
                    anyPlayerNear = true;
                    break;
                }
            }
        }
        if (!anyPlayerNear) {
            return;
        }

        int npcCx = npcLoc.getFloorX() >> 4;
        int npcCz = npcLoc.getFloorZ() >> 4;
        if (!w.isChunkLoaded(npcCx, npcCz)) {
            return;
        }

        // 2. БЫСТРЫЙ ПУТЬ (оптимизация v1.9.7): если Кузнец уже существует, стоит на месте,
        //    светится и виден — НЕ сканируем 25 чанков со всеми сущностями каждую секунду!
        //    Полный обход территории выполняется лишь раз в 16 секунд (редкая очистка).
        if (blacksmithUuid != null) {
            Entity existing = findLoadedEntity(w, blacksmithUuid);
            if (isVillagerNpc(existing) && existing.isAlive() && existing.getLevel() != null && existing.getLevel().equals(w)) {
                pinBlacksmith(existing);
                if (System.currentTimeMillis() - lastBlacksmithCleanupMillis < 15_000L) {
                    return;
                }
            } else {
                blacksmithUuid = null;
            }
        }
        lastBlacksmithCleanupMillis = System.currentTimeMillis();

        int baseCx = centerLocation.getFloorX() >> 4;
        int baseCz = centerLocation.getFloorZ() >> 4;
        Entity validBlacksmith = null;

        for (int cx = baseCx - 2; cx <= baseCx + 2; cx++) {
            for (int cz = baseCz - 2; cz <= baseCz + 2; cz++) {
                if (!w.isChunkLoaded(cx, cz)) {
                    continue;
                }
                var loaded = w.getChunkEntities(cx, cz);
                if (loaded == null) {
                    continue;
                }
                for (Entity entity : loaded.values()) {
                    if (entity instanceof Player || entity instanceof org.powernukkitx.entity.item.EntityItem) {
                        continue;
                    }
                    if (entity instanceof org.powernukkitx.entity.item.EntityArmorStand stand) {
                        if (plugin.getMinerBackpackManager() == null
                                || !plugin.getMinerBackpackManager().isActiveMountedBackpackStand(stand)) {
                            Pnx.remove(stand);
                        }
                        continue;
                    }
                    if (isVillagerNpc(entity)) {
                        if (entity.isClosed() || !entity.isAlive()) {
                            Pnx.remove(entity);
                            continue;
                        }
                        if (validBlacksmith == null
                                && ((blacksmithUuid != null && entity.getUniqueId().equals(blacksmithUuid))
                                || entity.getLocation().distanceSquared(npcLoc) <= 16.0)) {
                            validBlacksmith = entity;
                            this.blacksmithUuid = entity.getUniqueId();
                        } else {
                            Pnx.remove(entity);
                        }
                        continue;
                    }
                    if (isInsideMineProtection(entity.getLocation())) {
                        Pnx.remove(entity);
                    }
                }
            }
        }

        if (validBlacksmith != null && !validBlacksmith.isClosed() && validBlacksmith.isAlive()) {
            pinBlacksmith(validBlacksmith);
            return;
        }

        removeBlacksmithAndHologram();

        Entity spawned = Pnx.spawn(npcLoc, "minecraft:villager_v2");
        if (spawned == null) {
            spawned = Pnx.spawn(npcLoc, "minecraft:villager");
        }
        if (spawned == null) {
            return;
        }
        spawned.setNameTag(ColorUtil.color("&#FFB81C&lДревний Кузнец &8[&aКузница и Рюкзак&8]"));
        spawned.setNameTagVisible(true);
        Pnx.alwaysShowName(spawned);
        if (spawned instanceof EntityLiving living) {
            BossAbilityController.applyEntityScale(living, 1.0);
        }
        this.blacksmithUuid = spawned.getUniqueId();
        pinBlacksmith(spawned);
    }

    private void pinLoadedBlacksmith() {
        if (!mineActive || centerLocation == null || centerLocation.getLevel() == null || blacksmithUuid == null) {
            return;
        }
        Entity existing = findLoadedEntity(centerLocation.getLevel(), blacksmithUuid);
        if (isVillagerNpc(existing) && existing.isAlive() && !existing.isClosed()) {
            pinBlacksmith(existing);
        }
    }

    private void pinBlacksmith(Entity entity) {
        if (entity == null || entity.isClosed()) {
            return;
        }
        try {
            entity.setImmobile(true);
        } catch (Throwable ignored) {
        }
        try {
            entity.getClass().getMethod("setCanTrade", boolean.class).invoke(entity, false);
        } catch (Throwable ignored) {
        }
        try {
            entity.getClass().getMethod("setProfession", int.class, boolean.class).invoke(entity, 0, true);
        } catch (Throwable ignored) {
        }
        if (entity instanceof EntityLiving living) {
            try {
                living.setMovementSpeed(0.0f);
            } catch (Throwable ignored) {
            }
            Pnx.removeEffect(living, "INVISIBILITY".toLowerCase());
        }
        try {
            entity.setMotion(org.powernukkitx.math.Vector3.ZERO);
        } catch (Throwable ignored) {
        }
        Location npcLoc = blacksmithLocation();
        if (npcLoc != null) {
            try {
                entity.teleport(npcLoc);
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean isVillagerNpc(Entity entity) {
        return entity instanceof org.powernukkitx.entity.passive.EntityVillager
                || entity instanceof org.powernukkitx.entity.passive.EntityVillagerV2;
    }

    private Entity findLoadedEntity(Level world, UUID id) {
        if (world == null || id == null) {
            return null;
        }
        Entity[] all = world.getEntities();
        if (all == null) {
            return null;
        }
        for (Entity entity : all) {
            if (entity != null && id.equals(entity.getUniqueId())) {
                return entity;
            }
        }
        return null;
    }

    private Location blacksmithLocation() {
        Location loc = centerLocation.clone().add(NPC_DX, NPC_DY, NPC_DZ);
        loc.setYaw(NPC_YAW);
        loc.setPitch(0.0f);
        return loc;
    }

    private boolean areHologramsValid() {
        for (UUID id : hologramUuids) {
            Entity e = Bukkit.getEntity(id);
            if (e == null || (e.isClosed())) {
                return false;
            }
        }
        return true;
    }

    private void spawnHologramLine(Location loc, String text) {
        if (loc.getLevel() == null) {
            return;
        }
        Entity stand = Pnx.spawn(loc, "minecraft:armor_stand");
        if (stand == null) {
            return;
        }
        Pnx.prepareHologram(stand, text);
        hologramUuids.add(stand.getUniqueId());
    }

    private void clearHologramsOnly() {
        for (UUID id : hologramUuids) {
            Entity e = Bukkit.getEntity(id);
            if (e != null) {
                Pnx.remove(e);
            }
        }
        hologramUuids.clear();
    }

    private void removeBlacksmithAndHologram() {
        if (blacksmithUuid != null) {
            Entity e = Bukkit.getEntity(blacksmithUuid);
            if (e != null) {
                Pnx.remove(e);
            }
            blacksmithUuid = null;
        }
        clearHologramsOnly();
    }

    // =========================================================================
    // СХЕМАТИКА 45x45 «ШАХТА ДРЕВНИХ (ЖИЛА ЖЕОД)» (schema-version: 5)
    // =========================================================================

    private void ensureDefaultMineSchematic() {
        if (schematicFile.exists()) {
            Config existing = Pnx.yaml(schematicFile);
            if (existing.getInt("schema-version", 1) >= CURRENT_MINE_SCHEMA_VERSION) {
                return;
            }
            plugin.getLogger().info("Перезапись схемы ancient_mine.schem.yml до версии "
                    + CURRENT_MINE_SCHEMA_VERSION + " (crater в грунт + подъём)...");
        }
        try {
            plugin.saveResource("schematics/ancient_mine.schem.yml", true);
            if (schematicFile.exists()) {
                return;
            }
        } catch (IllegalArgumentException ignored) {
        }

        Config yml = new org.powernukkitx.utils.Config();
        yml.set("schema-version", CURRENT_MINE_SCHEMA_VERSION);
        yml.set("name", "crater-lobby-no-jump-n-run");
        yml.set("size.width", 45);
        yml.set("size.length", 43);
        yml.set("size.height", 12);

        List<Map<String, Object>> serialized = new ArrayList<>();
        for (BlockEntry entry : buildDefaultSchematic()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("dx", entry.dx());
            m.put("dy", entry.dy());
            m.put("dz", entry.dz());
            m.put("data", entry.blockData().getAsString());
            if (entry.geodeSpot()) {
                m.put("geode", true);
            }
            serialized.add(m);
        }
        yml.set("blocks", serialized);

        try {
            yml.save(schematicFile);
        } catch (Throwable e) {
            plugin.getLogger().error("Не удалось сохранить ancient_mine.schem.yml: " + e.getMessage());
        }
    }

    public final void loadSchematic() {
        ensureDefaultMineSchematic();
        loadMineSchematic();
        initializePermanentMine();
    }

    public final void loadMineSchematic() {
        cachedSchematic.clear();
        geodePoolOffsets.clear();
        if (!schematicFile.exists()) {
            ensureDefaultMineSchematic();
        }

        Config yml = Pnx.yaml(schematicFile);
        List<Map<?, ?>> list = yml.getMapList("blocks");
        for (Map<?, ?> raw : list) {
            try {
                int dx = ((Number) raw.get("dx")).intValue();
                int dy = ((Number) raw.get("dy")).intValue();
                int dz = ((Number) raw.get("dz")).intValue();
                String dataStr = String.valueOf(raw.get("data"));
                BlockData data = Bukkit.createBlockData(dataStr);
                boolean geode = raw.containsKey("geode") && Boolean.TRUE.equals(raw.get("geode"));
                cachedSchematic.add(new BlockEntry(dx, dy, dz, data, geode));
                if (geode) {
                    geodePoolOffsets.add(new Offset(dx, dy, dz));
                }
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Строит цельную, аккуратную и симметричную архитектуру 45x45 (schema-version: 5):
     * 1) Ровный каменный пол на dy = 0 (без ям, в которых висят столбы!).
     * 2) Полноценная сплошная шатровая крыша над Центральной Ротондой Кузни (-7..+7, dy = 6..10)
     *    на 8 мощных каменных колоннах — без дыр и без висящих в воздухе блоков!
     * 3) В 4 секторах (NW, NE, SW, SE) — аккуратные скальные гряды из глубинного сланца и туфа,
     *    в которые встроены СГРУППИРОВАННЫЕ ЖИЛЫ РУД (каждая жила состоит из 6-9 блоков одной породы,
     *    а не вразброс!).
     * 4) Цельные П-образные деревянные шахтёрские крепи (стойки на полу dy = 1..3 + сплошная перекладина dy = 4).
     */
    private List<BlockEntry> buildDefaultSchematic() {
        Map<String, BlockEntry> entries = new LinkedHashMap<>();

        // 0. Очистка воздуха над всей территорией 45x45
        for (int dx = -MINE_RADIUS; dx <= MINE_RADIUS; dx++) {
            for (int dz = -MINE_RADIUS; dz <= MINE_RADIUS; dz++) {
                if (Math.hypot(dx, dz) <= MINE_RADIUS + 0.5) {
                    for (int dy = 1; dy <= 11; dy++) {
                        add(entries, dx, dy, dz, "minecraft:air");
                    }
                }
            }
        }

        // 1. Твёрдый фундамент и ровный каменный пол 45x45 (dy = -2..0)
        for (int dx = -MINE_RADIUS; dx <= MINE_RADIUS; dx++) {
            for (int dz = -MINE_RADIUS; dz <= MINE_RADIUS; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist > MINE_RADIUS + 0.5) {
                    continue;
                }
                int ax = Math.abs(dx);
                int az = Math.abs(dz);

                add(entries, dx, -2, dz, "minecraft:deepslate_bricks");
                add(entries, dx, -1, dz, "minecraft:polished_deepslate");

                if (ax <= 6 && az <= 6) {
                    // Центральная площадь Ротонды Кузни
                    if (ax == 6 || az == 6 || ax == az) {
                        add(entries, dx, 0, dz, "minecraft:polished_blackstone_bricks");
                    } else {
                        add(entries, dx, 0, dz, "minecraft:deepslate_tiles");
                    }
                } else if (ax <= 2 || az <= 2) {
                    // 4 главных проспекта (ширина 5 блоков)
                    if (ax == 0 || az == 0) {
                        add(entries, dx, 0, dz, "minecraft:chiseled_deepslate");
                    } else if (ax == 2 || az == 2) {
                        add(entries, dx, 0, dz, "minecraft:polished_blackstone_bricks");
                    } else {
                        add(entries, dx, 0, dz, "minecraft:polished_deepslate");
                    }
                } else {
                    // Пол в 4 шахтёрских секторах — ровный тёмный сланец и туф
                    if ((ax + az) % 3 == 0) {
                        add(entries, dx, 0, dz, "minecraft:deepslate_bricks");
                    } else {
                        add(entries, dx, 0, dz, "minecraft:cobbled_deepslate");
                    }
                }
            }
        }

        // 2. Внешняя крепостная стена карьера (радиус 20.2..22.5) и 4 входные арки
        for (int dx = -MINE_RADIUS; dx <= MINE_RADIUS; dx++) {
            for (int dz = -MINE_RADIUS; dz <= MINE_RADIUS; dz++) {
                double dist = Math.hypot(dx, dz);
                int ax = Math.abs(dx);
                int az = Math.abs(dz);
                boolean isMainAvenue = (ax <= 2 || az <= 2);

                if (dist >= 20.2 && dist <= 22.5 && !isMainAvenue) {
                    add(entries, dx, 1, dz, "minecraft:polished_blackstone_bricks");
                    add(entries, dx, 2, dz, "minecraft:deepslate_bricks");
                    add(entries, dx, 3, dz, "minecraft:deepslate_brick_wall");
                    if (dist >= 21.0 && (ax + az) % 4 == 0) {
                        add(entries, dx, 3, dz, "minecraft:chiseled_polished_blackstone");
                        add(entries, dx, 4, dz, "minecraft:shroomlight");
                        add(entries, dx, 5, dz, "minecraft:deepslate_tile_slab");
                    }
                }
            }
        }

        // 4 парадных портала-арки на входах (Север, Юг, Запад, Восток)
        int[][] gateSigns = {{0, -1}, {0, 1}, {-1, 0}, {1, 0}};
        for (int[] g : gateSigns) {
            for (int side : new int[]{-3, 3}) {
                int gx = g[0] != 0 ? g[0] * 21 : side;
                int gz = g[1] != 0 ? g[1] * 21 : side;
                for (int y = 1; y <= 5; y++) {
                    add(entries, gx, y, gz, y == 3 ? "minecraft:chiseled_deepslate" : "minecraft:polished_blackstone_bricks");
                }
                add(entries, gx, 6, gz, "minecraft:shroomlight");
                add(entries, gx, 7, gz, "minecraft:deepslate_brick_slab");
            }
            for (int span = -2; span <= 2; span++) {
                int bx = g[0] != 0 ? g[0] * 21 : span;
                int bz = g[1] != 0 ? g[1] * 21 : span;
                add(entries, bx, 6, bz, "minecraft:polished_blackstone_bricks");
                add(entries, bx, 7, bz, "minecraft:deepslate_tile_slab");
                if (span == 0) {
                    add(entries, bx, 5, bz, "minecraft:chain");
                    add(entries, bx, 4, bz, "minecraft:soul_lantern");
                }
            }
        }

        // 3. Фонарные столбы вдоль главных проспектов
        for (int d : new int[]{11, 17}) {
            int[][] lampCoords = {
                    {-3, -d}, {3, -d}, {-3, d}, {3, d},
                    {-d, -3}, {-d, 3}, {d, -3}, {d, 3}
            };
            for (int[] lc : lampCoords) {
                add(entries, lc[0], 1, lc[1], "minecraft:polished_blackstone_bricks");
                add(entries, lc[0], 2, lc[1], "minecraft:deepslate_brick_wall");
                add(entries, lc[0], 3, lc[1], "minecraft:deepslate_brick_wall");
                add(entries, lc[0], 4, lc[1], "minecraft:chiseled_deepslate");
                add(entries, lc[0], 5, lc[1], "minecraft:lantern");
            }
        }

        // 4. Четыре шахтёрских сектора со СГРУППИРОВАННЫМИ ЖИЛАМИ РУД и цельными скалами:
        //    - Сектор NW (-1, -1): Медная жила + Железная жила
        //    - Сектор NE (+1, -1): Золотая жила + Позолоченный чернит
        //    - Сектор SW (-1, +1): Изумрудная жила + Золотая жила
        //    - Сектор SE (+1, +1): Алмазная жила + Древние обломки
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                String primaryOre;
                String secondaryOre;
                if (sx < 0 && sz < 0) {
                    primaryOre = "minecraft:deepslate_iron_ore";
                    secondaryOre = "minecraft:deepslate_copper_ore";
                } else if (sx > 0 && sz < 0) {
                    primaryOre = "minecraft:deepslate_gold_ore";
                    secondaryOre = "minecraft:gilded_blackstone";
                } else if (sx < 0 && sz > 0) {
                    primaryOre = "minecraft:deepslate_emerald_ore";
                    secondaryOre = "minecraft:deepslate_gold_ore";
                } else {
                    primaryOre = "minecraft:deepslate_diamond_ore";
                    secondaryOre = "minecraft:ancient_debris";
                }

                // 4a. Внешняя скальная порода сектора (чистый сланец и туф, без «конфетти»!)
                for (int ax = 6; ax <= 19; ax++) {
                    for (int az = 6; az <= 19; az++) {
                        double dist = Math.hypot(ax, az);
                        if (dist < 14.5 || dist > 19.8) {
                            continue;
                        }
                        int dx = sx * ax;
                        int dz = sz * az;
                        int height = dist >= 18.0 ? 3 : (dist >= 16.2 ? 2 : 1);
                        for (int y = 1; y <= height; y++) {
                            String rock = ((ax + az + y) % 3 == 0) ? "minecraft:tuff" : "minecraft:cobbled_deepslate";
                            add(entries, dx, y, dz, rock);
                        }
                    }
                }

                // 4b. Сгруппированная Жила №1 (вдоль северной/южной скальной стены сектора, ax = 7..11, az = 13..15)
                int[][] vein1Offsets = {
                        {7, 1, 13}, {8, 1, 13}, {9, 1, 13}, {10, 1, 13},
                        {8, 1, 14}, {9, 1, 14}, {10, 1, 14}, {11, 1, 14},
                        {8, 2, 14}, {9, 2, 14}, {10, 2, 14},
                        {9, 2, 15}, {10, 2, 15}
                };
                for (int[] v : vein1Offsets) {
                    add(entries, sx * v[0], v[1], sz * v[2], primaryOre);
                }

                // 4c. Сгруппированная Жила №2 (вдоль западной/восточной скальной стены сектора, ax = 13..15, az = 7..11)
                int[][] vein2Offsets = {
                        {13, 1, 7}, {13, 1, 8}, {13, 1, 9}, {13, 1, 10},
                        {14, 1, 8}, {14, 1, 9}, {14, 1, 10}, {14, 1, 11},
                        {14, 2, 8}, {14, 2, 9}, {14, 2, 10},
                        {15, 2, 9}, {15, 2, 10}
                };
                for (int[] v : vein2Offsets) {
                    add(entries, sx * v[0], v[1], sz * v[2], secondaryOre);
                }

                // 4d. Центральный рудный утёс внутри сектора (ax = 8..10, az = 8..10) — цельная жила!
                for (int ax = 8; ax <= 10; ax++) {
                    for (int az = 8; az <= 10; az++) {
                        if (ax == 10 && az == 10) {
                            continue;
                        }
                        add(entries, sx * ax, 1, sz * az, primaryOre);
                    }
                }
                add(entries, sx * 9, 2, sz * 9, primaryOre);
                add(entries, sx * 8, 2, sz * 9, secondaryOre);
                add(entries, sx * 9, 2, sz * 8, secondaryOre);

                // 4e. Две цельные П-образные деревянные шахтёрские крепи (стойки на полу dy=1..3 + сплошная балка dy=4)
                // Крепь №1: от (sx*7, sz*12) до (sx*11, sz*12)
                for (int y = 1; y <= 3; y++) {
                    add(entries, sx * 7, y, sz * 12, "minecraft:dark_oak_log");
                    add(entries, sx * 11, y, sz * 12, "minecraft:dark_oak_log");
                }
                for (int span = 7; span <= 11; span++) {
                    add(entries, sx * span, 4, sz * 12, "minecraft:dark_oak_planks");
                }
                add(entries, sx * 9, 3, sz * 12, "minecraft:lantern");

                // Крепь №2: от (sx*12, sz*7) до (sx*12, sz*11)
                for (int y = 1; y <= 3; y++) {
                    add(entries, sx * 12, y, sz * 7, "minecraft:dark_oak_log");
                    add(entries, sx * 12, y, sz * 11, "minecraft:dark_oak_log");
                }
                for (int span = 7; span <= 11; span++) {
                    add(entries, sx * 12, 4, sz * span, "minecraft:dark_oak_planks");
                }
                add(entries, sx * 12, 3, sz * 9, "minecraft:lantern");
            }
        }

        // 5. Аметистовые гнезда Древних жеод (24 точки в красивых аметистовых друзах)
        int[][] geodeCoords = {
                {-7, 1, -7}, {7, 1, -7}, {-7, 1, 7}, {7, 1, 7},
                {-11, 1, -11}, {11, 1, -11}, {-11, 1, 11}, {11, 1, 11},
                {-12, 1, -13}, {12, 1, -13}, {-12, 1, 13}, {12, 1, 13},
                {-13, 1, -12}, {13, 1, -12}, {-13, 1, 12}, {13, 1, 12},
                {-15, 2, -11}, {15, 2, -11}, {-15, 2, 11}, {15, 2, 11},
                {-11, 2, -15}, {11, 2, -15}, {-11, 2, 15}, {11, 2, 15}
        };
        for (int[] gc : geodeCoords) {
            addGeodeSpot(entries, gc[0], gc[1], gc[2], "minecraft:budding_amethyst");
            add(entries, gc[0], gc[1] + 1, gc[2], "minecraft:amethyst_cluster");
        }

        // 6. Центральный Подиум Древнего Кузнеца на 0 ~ 0 (dy = 1)
        //    На (0, 1, 0) — цельный блок CHISELED_POLISHED_BLACKSTONE, а ступени вокруг ведут ВВЕРХ к центру!
        add(entries, 0, 1, 0, "minecraft:chiseled_polished_blackstone");
        addStair(entries, 0, 1, -1, "minecraft:polished_blackstone_brick_stairs", BlockFace.SOUTH);
        addStair(entries, 0, 1, 1, "minecraft:polished_blackstone_brick_stairs", BlockFace.NORTH);
        addStair(entries, -1, 1, 0, "minecraft:polished_blackstone_brick_stairs", BlockFace.EAST);
        addStair(entries, 1, 1, 0, "minecraft:polished_blackstone_brick_stairs", BlockFace.WEST);
        add(entries, -1, 1, -1, "minecraft:polished_blackstone_brick_slab");
        add(entries, 1, 1, -1, "minecraft:polished_blackstone_brick_slab");
        add(entries, -1, 1, 1, "minecraft:polished_blackstone_brick_slab");
        add(entries, 1, 1, 1, "minecraft:polished_blackstone_brick_slab");

        // 7. 4 Кузнечные Станции по углам площади и 8 Колонн Центральной Ротонды (dy = 1..6)
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                add(entries, sx * 4, 1, sz * 4, "minecraft:anvil");
                add(entries, sx * 5, 1, sz * 4, "minecraft:lodestone");
                add(entries, sx * 4, 1, sz * 5, "minecraft:smithing_table");
                add(entries, sx * 5, 1, sz * 5, "minecraft:chiseled_polished_blackstone");

                // Угловые несущие колонны ротонды на (±6, ±6), dy = 1..6
                for (int y = 1; y <= 6; y++) {
                    add(entries, sx * 6, y, sz * 6,
                            (y == 1 || y == 6) ? "minecraft:chiseled_polished_blackstone" : "minecraft:polished_blackstone_bricks");
                }
                // Промежуточные колонны арок на (±6, ±3) и (±3, ±6), dy = 1..6
                for (int y = 1; y <= 6; y++) {
                    String colMat = (y == 1 || y == 6) ? "minecraft:chiseled_deepslate" : "minecraft:deepslate_brick_wall";
                    add(entries, sx * 6, y, sz * 3, colMat);
                    add(entries, sx * 3, y, sz * 6, colMat);
                }
            }
        }

        // 8. ПОЛНОЦЕННАЯ СПЛОШНАЯ СТУПЕНЧАТАЯ КРЫША РОТОНДЫ (dy = 6..10, без единой дыры и висящих блоков!)
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                int ax = Math.abs(dx);
                int az = Math.abs(dz);
                int maxA = Math.max(ax, az);

                if (maxA == 7) {
                    // Внешний карниз крыши (dy = 6)
                    add(entries, dx, 6, dz, "minecraft:deepslate_tile_slab");
                } else if (maxA == 6) {
                    // Несущее кольцо балок над колоннами (dy = 6) + первый ярус ската (dy = 7)
                    add(entries, dx, 6, dz, "minecraft:polished_blackstone_bricks");
                    add(entries, dx, 7, dz, "minecraft:deepslate_tile_slab");
                } else if (maxA == 5 || maxA == 4) {
                    // Второй сплошной ярус крыши (dy = 7)
                    add(entries, dx, 7, dz, "minecraft:deepslate_tiles");
                    if (maxA == 4) {
                        add(entries, dx, 8, dz, "minecraft:deepslate_tile_slab");
                    }
                } else if (maxA == 3 || maxA == 2) {
                    // Третий сплошной ярус крыши (dy = 8)
                    add(entries, dx, 8, dz, "minecraft:polished_blackstone_bricks");
                    if (maxA == 2) {
                        add(entries, dx, 9, dz, "minecraft:deepslate_tile_slab");
                    }
                } else {
                    // Центральный купол крыши (maxA <= 1, dy = 9)
                    add(entries, dx, 9, dz, "minecraft:chiseled_polished_blackstone");
                    add(entries, dx, 10, dz, "minecraft:deepslate_tile_slab");
                }
            }
        }
        // Люстра под куполом в центре ротонды
        add(entries, 0, 9, 0, "minecraft:shroomlight");
        add(entries, 0, 8, 0, "minecraft:chain");
        add(entries, 0, 7, 0, "minecraft:soul_lantern");

        return new ArrayList<>(entries.values());
    }

    private void add(Map<String, BlockEntry> map, int dx, int dy, int dz, String mat) {
        map.put(dx + ":" + dy + ":" + dz, new BlockEntry(dx, dy, dz, Bukkit.createBlockData(mat), false));
    }

    private void addGeodeSpot(Map<String, BlockEntry> map, int dx, int dy, int dz, String mat) {
        map.put(dx + ":" + dy + ":" + dz, new BlockEntry(dx, dy, dz, Bukkit.createBlockData(mat), true));
    }

    private void addStair(Map<String, BlockEntry> map, int dx, int dy, int dz, String mat, BlockFace facing) {
        BlockData data = Bukkit.createBlockData(mat);
        map.put(dx + ":" + dy + ":" + dz, new BlockEntry(dx, dy, dz, data, false));
    }

    private void pasteMineSchematic(Location origin) {
        Level w = origin.getLevel();
        if (w == null) {
            return;
        }
        protectedBlocks.clear();
        activeGeodeBlocks.clear();
        mineableOreSpots.clear();
        defaultOreMaterials.clear();
        anvilStations.clear();

        int ox = origin.getFloorX();
        int oy = origin.getFloorY();
        int oz = origin.getFloorZ();

        Map<String, Integer> lowestY = new HashMap<>();
        Map<String, Integer> highestY = new HashMap<>();
        Set<String> columns = new HashSet<>();

        for (BlockEntry entry : cachedSchematic) {
            int x = ox + entry.dx();
            int y = oy + entry.dy();
            int z = oz + entry.dz();
            Block block = w.getBlock(x, y, z);
            if (!BlockData.of(block).equals(entry.blockData())) {
                entry.blockData().apply(block);
            }

            BlockKey key = BlockKey.of(w, x, y, z);
            String m = entry.blockData().getId();
            if (!Pnx.idEq(m, "minecraft:air")) {
                protectedBlocks.add(key);
            }
            if (Pnx.idEq(m, "minecraft:anvil") || Pnx.idEq(m, "minecraft:chipped_anvil") || Pnx.idEq(m, "minecraft:damaged_anvil")) {
                anvilStations.add(key);
            }
            if (!entry.geodeSpot() && MineOreType.fromBlockMaterial(m) != null) {
                mineableOreSpots.add(key);
                defaultOreMaterials.put(key, m);
            }
            String col = entry.dx() + ":" + entry.dz();
            columns.add(col);
            lowestY.merge(col, entry.dy(), (a, b) -> a < b ? a : b);
            highestY.merge(col, entry.dy(), (a, b) -> a > b ? a : b);
        }

        for (String col : columns) {
            String[] parts = col.split(":");
            int dx = Integer.parseInt(parts[0]);
            int dz = Integer.parseInt(parts[1]);
            int low = lowestY.get(col);
            int high = highestY.get(col);
            String fill = high >= RIM_DY - 1 ? "minecraft:dirt" : "minecraft:stone";
            for (int dy = low - 1; dy >= low - 3; dy--) {
                Block b = w.getBlock(ox + dx, oy + dy, oz + dz);
                String type = b.getId();
                if (Pnx.isAir(type) || Pnx.idEq(type, "minecraft:cave_air") || Pnx.idEq(type, "minecraft:void_air")
                        || isFoliageOrTree(type) || Pnx.idEq(type, "minecraft:water") || Pnx.idEq(type, "minecraft:lava")) {
                    String use = (low - dy) <= 3 && Pnx.idEq(fill, "minecraft:dirt") ? "minecraft:dirt" : "minecraft:stone";
                    Pnx.setType(b, use);
                    protectedBlocks.add(BlockKey.of(b));
                } else if (b.isSolid()) {
                    break;
                }
            }
            for (int dy = high + 1; dy <= RIM_DY + 6; dy++) {
                Block above = w.getBlock(ox + dx, oy + dy, oz + dz);
                if (isFoliageOrTree(above.getId())) {
                    Pnx.setType(above, "minecraft:air");
                }
            }
        }

        buildCraterAscent(origin);
        sealOuterCliffs(origin);
        plantOreVeins(origin);
    }

    /**
     * Убирает висящий остров/старую шахту в цилиндре 0 0, чтобы crater сел в грунт.
     */
    private void clearLeftoverMineVolume(Level world, int centerX, int centerZ, int rimY) {
        int top = Math.min(world.getMaxHeight() - 1, Math.max(world.getHighestBlockAt(centerX, centerZ), rimY) + 16);
        int bottom = Math.max(world.getMinHeight() + 1, rimY - 22);
        for (int dx = -MINE_RADIUS - 1; dx <= MINE_RADIUS + 1; dx++) {
            for (int dz = -MINE_RADIUS - 1; dz <= MINE_RADIUS + 1; dz++) {
                if (Math.hypot(dx, dz) > MINE_RADIUS + 1.5) {
                    continue;
                }
                for (int y = top; y >= bottom; y--) {
                    Block b = world.getBlock(centerX + dx, y, centerZ + dz);
                    String m = b.getId();
                    if (Pnx.idEq(m, "minecraft:bedrock") || Pnx.idEq(m, "minecraft:end_portal") || Pnx.idEq(m, "minecraft:end_portal_frame")) {
                        continue;
                    }
                    if (!Pnx.isAir(m)) {
                        Pnx.setType(b, "minecraft:air");
                    }
                }
            }
        }
        plugin.getLogger().info("Шахта Древних: старый объём очищен (Y " + bottom + ".." + top
                + "), кромка будет на Y=" + rimY + ".");
    }

    /**
     * Одна широкая каменная лестница по склону чаши (без кирпичной башни и перил).
     */
    private void buildCraterAscent(Location origin) {
        Level w = origin.getLevel();
        if (w == null) {
            return;
        }
        int ox = origin.getFloorX();
        int oy = origin.getFloorY();
        int oz = origin.getFloorZ();
        int x1 = LIFT_DX;
        int x2 = LIFT_DX + LIFT_WIDTH - 1;

        for (int t = 0; t < LIFT_STEPS; t++) {
            int dz = LIFT_START_DZ + t;
            int dy = FLOOR_DY + 1 + t;
            for (int dx = x1; dx <= x2; dx++) {
                Block under = w.getBlock(ox + dx, oy + dy - 1, oz + dz);
                Pnx.setType(under, "minecraft:stone");
                protectedBlocks.add(BlockKey.of(under));
                Block step = w.getBlock(ox + dx, oy + dy, oz + dz);
                Pnx.setType(step, "minecraft:stone_stairs");
                protectedBlocks.add(BlockKey.of(step));
                for (int h = 1; h <= 2; h++) {
                    Block head = w.getBlock(ox + dx, oy + dy + h, oz + dz);
                    if (!Pnx.idEq(head, "minecraft:air") && (isCraterRock(head.getId())
                            || Pnx.idEq(head, "minecraft:grass_block")
                            || Pnx.idEq(head, "minecraft:dirt")
                            || isFoliageOrTree(head.getId())
                            || Pnx.idEq(head, "minecraft:stone_bricks")
                            || Pnx.idEq(head, "minecraft:stone_brick_stairs")
                            || Pnx.idEq(head, "minecraft:stone_brick_wall")
                            || Pnx.idEq(head, "minecraft:cobblestone_stairs"))) {
                        Pnx.setType(head, "minecraft:air");
                    }
                }
            }
        }
    }

    private boolean isCraterRock(String m) {
        return Pnx.idEq(m, "minecraft:stone") || Pnx.idEq(m, "minecraft:andesite") || Pnx.idEq(m, "minecraft:granite")
                || Pnx.idEq(m, "minecraft:diorite") || Pnx.idEq(m, "minecraft:cobblestone") || Pnx.idEq(m, "minecraft:deepslate")
                || Pnx.idEq(m, "minecraft:tuff");
    }

    private boolean isExposedToAir(Block block) {
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST, BlockFace.UP}) {
            String n = block.getSide(face).getId();
            if (Pnx.isAir(n) || Pnx.idEq(n, "minecraft:cave_air")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Засыпает обрыв/пещеру у кромки: снаружи пологий грунт, без каменного каньона.
     */
    private void sealOuterCliffs(Location origin) {
        Level w = origin.getLevel();
        if (w == null) {
            return;
        }
        int ox = origin.getFloorX();
        int oy = origin.getFloorY();
        int oz = origin.getFloorZ();
        int rimY = oy + RIM_DY;
        for (int dx = -30; dx <= 30; dx++) {
            for (int dz = -30; dz <= 30; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist < 16.0 || dist > 34.0) {
                    continue;
                }
                int drop = (int) Math.round(Math.max(0.0, dist - 16.0) * 1.15);
                int topY = rimY - drop;
                for (int y = topY; y >= rimY - 22; y--) {
                    Block b = w.getBlock(ox + dx, y, oz + dz);
                    String t = b.getId();
                    if (Pnx.isAir(t) || Pnx.idEq(t, "minecraft:cave_air") || Pnx.idEq(t, "minecraft:void_air")
                            || Pnx.idEq(t, "minecraft:water") || Pnx.idEq(t, "minecraft:lava") || isFoliageOrTree(t)) {
                        if (y == topY) {
                            Pnx.setType(b, dist <= 22.0 ? "minecraft:grass_block" : "minecraft:dirt");
                        } else if (y >= topY - 2) {
                            Pnx.setType(b, "minecraft:dirt");
                        } else {
                            Pnx.setType(b, "minecraft:stone");
                        }
                    } else if (b.isSolid() && y < topY - 1) {
                        break;
                    }
                }
            }
        }
    }

    private int surfaceRelY(Level w, int ox, int oy, int oz, int dx, int dz) {
        for (int dy = RIM_DY; dy >= FLOOR_DY; dy--) {
            Block b = w.getBlock(ox + dx, oy + dy, oz + dz);
            if (Pnx.isSolid(b)) {
                Block above = w.getBlock(ox + dx, oy + dy + 1, oz + dz);
                if (Pnx.isAir(above) || isFoliageOrTree(above.getId())) {
                    return dy;
                }
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Жилы руд в стенках кратера — в схеме crater-lobby руд нет. */
    private void plantOreVeins(Location origin) {
        Level w = origin.getLevel();
        if (w == null) {
            return;
        }
        List<Block> exposed = new ArrayList<>();
        for (BlockKey key : new ArrayList<>(protectedBlocks)) {
            Block b = w.getBlock(key.x(), key.y(), key.z());
            if (!isCraterRock(b.getId())) {
                continue;
            }
            if (b.getY() < origin.getFloorY() + FLOOR_DY || b.getY() > origin.getFloorY() + RIM_DY - 1) {
                continue;
            }
            if (isExposedToAir(b)) {
                exposed.add(b);
            }
        }
        java.util.Collections.shuffle(exposed, ThreadLocalRandom.current());
        int oreCount = Math.min(96, Math.max(36, exposed.size() / 6));
        String[] ores = {
                "minecraft:deepslate_copper_ore", "minecraft:deepslate_copper_ore", "minecraft:deepslate_iron_ore",
                "minecraft:deepslate_iron_ore", "minecraft:deepslate_gold_ore", "minecraft:deepslate_emerald_ore",
                "minecraft:deepslate_diamond_ore", "minecraft:ancient_debris"
        };
        int placed = 0;
        for (int i = 0; i < exposed.size() && placed < oreCount; i++) {
            Block b = exposed.get(i);
            if (MineOreType.fromBlockMaterial(b.getId()) != null) {
                continue;
            }
            String ore = ores[placed % ores.length];
            if (placed % 11 == 10) {
                ore = "minecraft:ancient_debris";
            }
            Pnx.setType(b, ore);
            BlockKey key = BlockKey.of(b);
            protectedBlocks.add(key);
            mineableOreSpots.add(key);
            defaultOreMaterials.put(key, ore);
            placed++;
        }

        int extraGeodes = 0;
        for (Block b : exposed) {
            if (extraGeodes >= 24) {
                break;
            }
            if (!isCraterRock(b.getId()) && MineOreType.fromBlockMaterial(b.getId()) != null) {
                continue;
            }
            if (!b.getSide(BlockFace.UP).isAir()) {
                continue;
            }
            if (ThreadLocalRandom.current().nextInt(8) != 0) {
                continue;
            }
            int dx = b.getFloorX() - origin.getFloorX();
            int dy = b.getFloorY() - origin.getFloorY();
            int dz = b.getFloorZ() - origin.getFloorZ();
            geodePoolOffsets.add(new Offset(dx, dy, dz));
            extraGeodes++;
        }
        plugin.getLogger().info("Шахта Древних: посажено жил руды " + placed + ", жеод-точек +" + extraGeodes + ".");
    }

    private void restoreOrCaptureTerrain(Level world, int centerX, int centerZ, boolean forceRestoreOnly) {
        if (backupFile.exists()) {
            if (!forceRestoreOnly) {
                // Бэкап ландшафта уже сохранён на диске — пропускаем повторное чтение/запись 40,000 блоков при рестарте!
                return;
            }
            Config yml = Pnx.yaml(backupFile);
            ConfigSection sec = yml.getSection("blocks");
            if (sec != null) {
                for (String key : sec.getKeys(false)) {
                    try {
                        String[] parts = key.split("_");
                        int x = Integer.parseInt(parts[0]);
                        int y = Integer.parseInt(parts[1]);
                        int z = Integer.parseInt(parts[2]);
                        BlockData data = Bukkit.createBlockData(sec.getString(key, "minecraft:air"));
                        data.apply(world.getBlock(x, y, z));
                    } catch (Exception ignored) {
                    }
                }
            }
            return;
        }

        if (forceRestoreOnly) {
            return;
        }

        int centerY = (centerLocation != null && centerLocation.getLevel() == world)
                ? centerLocation.getFloorY()
                : resolveGroundY(world, centerX, centerZ);
        Config backup = new org.powernukkitx.utils.Config();
        backup.set("backup-schema-version", CURRENT_MINE_SCHEMA_VERSION);
        backup.set("world", world.getName());
        backup.set("center-x", centerX);
        backup.set("center-y", centerY);
        backup.set("center-z", centerZ);

        for (int dx = -MINE_RADIUS - 1; dx <= MINE_RADIUS + 1; dx++) {
            for (int dz = -MINE_RADIUS - 1; dz <= MINE_RADIUS + 1; dz++) {
                for (int dy = FLOOR_DY - 10; dy <= RIM_DY + 8; dy++) {
                    int x = centerX + dx;
                    int y = centerY + dy;
                    int z = centerZ + dz;
                    Block b = world.getBlock(x, y, z);
                    backup.set("blocks." + x + "_" + y + "_" + z, BlockData.of(b).getAsString());
                }
            }
        }
        try {
            backup.save(backupFile);
        } catch (Throwable e) {
            plugin.getLogger().warning("Не удалось сохранить бэкап ландшафта Шахты Древних: " + e.getMessage());
        }
    }

    public void regenerateAllOresAndGeodes() {
        regenerateVeinsAndGeodes(false, true);
        this.secondsUntilFullRegen = getRegenIntervalSeconds();
    }

    public void spawnMineAt(Location targetLoc, boolean saveToConfig) {
        if (targetLoc == null || targetLoc.getLevel() == null) {
            return;
        }
        shutdownMine(true);
        if (saveToConfig) {
            plugin.getConfig().set("ancient-mine.world", targetLoc.getLevel().getName());
            plugin.getConfig().set("ancient-mine.center-x", targetLoc.getFloorX());
            plugin.getConfig().set("ancient-mine.center-y", targetLoc.getFloorY());
            plugin.getConfig().set("ancient-mine.center-z", targetLoc.getFloorZ());
            plugin.saveConfig();
        }
        if (backupFile.exists()) {
            backupFile.delete();
        }
        initializePermanentMine();
    }

    public boolean isMineActive() {
        return mineActive;
    }

    public Location getCenterLocation() {
        return centerLocation;
    }

    public int getActiveGeodeCount() {
        return activeGeodeBlocks.size();
    }

    public int getSecondsUntilFullRegen() {
        return secondsUntilFullRegen;
    }
}
