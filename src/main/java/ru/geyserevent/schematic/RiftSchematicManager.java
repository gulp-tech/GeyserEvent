package ru.geyserevent.schematic;

import ru.geyserevent.shim.*;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.block.Block;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Location;
import org.powernukkitx.utils.Config;
import org.powernukkitx.utils.ConfigSection;
import ru.geyserevent.GeyserEventPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Менеджер улучшенной схематики «Адский Разлом» (15x15 Цитадель Разлома).
 * Загружает и строит портал Разлома без физики распада портала,
 * защищает игроков от телепортации в Ад и полностью откатывает ландшафт после ивента.
 */
public class RiftSchematicManager {

    private final GeyserEventPlugin plugin;
    private final List<SavedBlock> savedBlocks = new ArrayList<>();
    private final Set<String> schematicBlockKeys = new HashSet<>();
    private final Set<String> portalBlockKeys = new HashSet<>();

    private Location activeCenter;
    private Location bossSpawnOffset = Pnx.loc(null, 0.5, 1.0, 2.5, 0.0f, 0.0f);

    /** Имя файла схемы в plugins/GeyserEvent/schematics (null — из конфига). */
    private final String schematicFileName;

    public record RelativeBlock(int dx, int dy, int dz, String material, String data) {
        public RelativeBlock(int dx, int dy, int dz, String material) {
            this(dx, dy, dz, material, null);
        }
    }

    private record SavedBlock(Level world, int x, int y, int z, String blockId) {
    }

    private final List<RelativeBlock> loadedBlocks = new ArrayList<>();

    public RiftSchematicManager(GeyserEventPlugin plugin) {
        this(plugin, null);
    }

    /**
     * Менеджер схемы для отдельного файла (например, alien_landing.schem.yml),
     * чтобы один плагин мог держать несколько структур.
     */
    public RiftSchematicManager(GeyserEventPlugin plugin, String schematicFileName) {
        this.plugin = plugin;
        this.schematicFileName = schematicFileName;
        loadSchematicFile();
    }

    public final void loadSchematicFile() {
        loadedBlocks.clear();
        File schemDir = new File(plugin.getDataFolder(), "schematics");
        if (!schemDir.exists()) {
            schemDir.mkdirs();
        }

        String fileName = schematicFileName != null ? schematicFileName : plugin.getPluginConfig().getSchematicFile();
        if ("infernal_rift.schem.yml".equals(fileName)) {
            fileName = "infernal_citadel_25.schem.yml";
        }
        File schemFile = new File(schemDir, fileName);
        boolean sponge = fileName.endsWith(".schem") && !fileName.endsWith(".yml");
        boolean export = !schemFile.exists() || sponge;
        if (schemFile.exists()
                && ("infernal_citadel_25.schem.yml".equals(fileName)
                || "fishing_pond.schem.yml".equals(fileName)
                || "santa_sleigh.schem.yml".equals(fileName))) {
            Config existing = Pnx.yaml(schemFile);
            int need = "santa_sleigh.schem.yml".equals(fileName) ? 3 : 3;
            if (existing.getInt("schematic-version", 1) < need) {
                export = true;
            }
        }
        if (export) {
            try {
                plugin.saveResource("schematics/" + fileName, true);
            } catch (IllegalArgumentException ignored) {
            }
        }

        if (schemFile.exists() && sponge) {
            try {
                SpongeSchematicReader.Result result = SpongeSchematicReader.read(schemFile);
                for (SpongeSchematicReader.LoadedBlock block : result.blocks()) {
                    loadedBlocks.add(new RelativeBlock(block.dx(), block.dy(), block.dz(), block.material(), block.data()));
                }
                this.bossSpawnOffset = Pnx.loc(null, 0.5, 3.0, -4.0, 180.0f, 0.0f);
            } catch (Exception ex) {
                plugin.getLogger().warning("Не удалось прочитать " + fileName + ": " + ex.getMessage());
            }
        } else if (schemFile.exists()) {
            Config yaml = Pnx.yaml(schemFile);
            parseYamlSchematic(yaml);
        }

        if (loadedBlocks.isEmpty() && !sponge) {
            buildBuiltInFallbackSchematic();
        }
    }

    private void parseYamlSchematic(Config yaml) {
        double offX = yaml.getDouble("boss-spawn-offset.x", 0.5);
        double offY = yaml.getDouble("boss-spawn-offset.y", 1.0);
        double offZ = yaml.getDouble("boss-spawn-offset.z", 2.5);
        float yaw = (float) yaml.getDouble("boss-spawn-offset.yaw", 0.0);
        float pitch = (float) yaml.getDouble("boss-spawn-offset.pitch", 0.0);
        this.bossSpawnOffset = Pnx.loc(null, offX, offY, offZ, yaw, pitch);

        Map<Character, String> palette = new HashMap<>();
        ConfigSection paletteSec = yaml.getSection("palette");
        if (paletteSec != null) {
            for (String key : paletteSec.getKeys(false)) {
                if (!key.isEmpty()) {
                    String mat = Pnx.id(paletteSec.getString(key, "AIR"));
                    if (mat != null) {
                        palette.put(key.charAt(0), mat);
                    }
                }
            }
        }

        Map<String, RelativeBlock> blockMap = new LinkedHashMap<>();

        ConfigSection layersSec = yaml.getSection("layers");
        if (layersSec != null) {
            for (String yKey : layersSec.getKeys(false)) {
                int dy;
                try {
                    dy = Integer.parseInt(yKey);
                } catch (NumberFormatException ex) {
                    continue;
                }
                List<String> rows = layersSec.getStringList(yKey);
                int halfZ = rows.size() / 2;
                for (int r = 0; r < rows.size(); r++) {
                    String compact = rows.get(r).replace(" ", "");
                    int halfX = compact.length() / 2;
                    int dz = r - halfZ;
                    for (int c = 0; c < compact.length(); c++) {
                        char symbol = compact.charAt(c);
                        if (symbol == '.') {
                            continue;
                        }
                        String mat = palette.get(symbol);
                        if (mat != null && !Pnx.idEq(mat, "minecraft:air")) {
                            int dx = c - halfX;
                            blockMap.put(dx + ":" + dy + ":" + dz, new RelativeBlock(dx, dy, dz, mat));
                        }
                    }
                }
            }
        }

        List<Map<?, ?>> blockList = yaml.getMapList("blocks");
        for (Map<?, ?> entry : blockList) {
            int dx = toInt(entry.get("x"), 0);
            int dy = toInt(entry.get("y"), 0);
            int dz = toInt(entry.get("z"), 0);
            String matName = String.valueOf(entry.get("material"));
            String mat = Pnx.id(matName);
            if (mat != null) {
                blockMap.put(dx + ":" + dy + ":" + dz, new RelativeBlock(dx, dy, dz, mat));
            }
        }

        loadedBlocks.addAll(blockMap.values());
    }

    private int toInt(Object obj, int def) {
        if (obj instanceof Number num) {
            return num.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(obj));
        } catch (Exception ex) {
            return def;
        }
    }

    private void buildBuiltInFallbackSchematic() {
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                if (dx * dx + dz * dz <= 38) {
                    String floor = (dx == 0 && dz == 0) ? "minecraft:lodestone"
                            : ((Math.abs(dx) + Math.abs(dz)) % 3 == 0 ? "minecraft:crying_obsidian"
                            : ((Math.abs(dx) + Math.abs(dz)) % 2 == 0 ? "minecraft:polished_blackstone_bricks" : "minecraft:magma_block"));
                    loadedBlocks.add(new RelativeBlock(dx, 0, dz, floor));
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            loadedBlocks.add(new RelativeBlock(dx, 1, -2, "minecraft:obsidian"));
            loadedBlocks.add(new RelativeBlock(dx, 6, -2, "minecraft:crying_obsidian"));
        }
        for (int dy = 2; dy <= 5; dy++) {
            loadedBlocks.add(new RelativeBlock(-2, dy, -2, "minecraft:crying_obsidian"));
            loadedBlocks.add(new RelativeBlock(2, dy, -2, "minecraft:crying_obsidian"));
            for (int dx = -1; dx <= 1; dx++) {
                loadedBlocks.add(new RelativeBlock(dx, dy, -2, "minecraft:nether_portal"));
            }
        }
    }

    public Location pasteSchematic(Location center) {
        return pasteSchematic(center, 7, 10);
    }

    /**
     * Вставляет схему, очищая пространство радиусом {@code clearRadius} и
     * высотой {@code clearHeight} (нужно для больших структур вроде посадки пришельцев).
     */
    public Location pasteSchematic(Location center, int clearRadius, int clearHeight) {
        restoreSchematic();

        Level world = center.getLevel();
        if (world == null) {
            return center;
        }

        int cx = center.getFloorX();
        int cy = center.getFloorY();
        int cz = center.getFloorZ();
        this.activeCenter = Pnx.loc(world, cx + 0.5, cy, cz + 0.5);

        Set<String> capturedCoords = new HashSet<>();
        Set<String> occupy = new HashSet<>(Math.max(16, loadedBlocks.size() * 2));
        int minDx = 0;
        int maxDx = 0;
        int minDz = 0;
        int maxDz = 0;
        int maxDy = 0;
        for (RelativeBlock rel : loadedBlocks) {
            occupy.add(blockKey(world.getName(), cx + rel.dx(), cy + rel.dy(), cz + rel.dz()));
            minDx = Math.min(minDx, rel.dx());
            maxDx = Math.max(maxDx, rel.dx());
            minDz = Math.min(minDz, rel.dz());
            maxDz = Math.max(maxDz, rel.dz());
            maxDy = Math.max(maxDy, rel.dy());
        }
        // Только реальные препятствия в контуре схемы — без цилиндра на десятки тысяч блоков.
        int airHeight = Math.max(1, Math.min(maxDy, Math.max(1, clearHeight)));
        int airRadius = Math.max(Math.abs(minDx), Math.max(Math.abs(maxDx), Math.max(Math.abs(minDz), Math.abs(maxDz))));
        if (clearRadius > 0) {
            airRadius = Math.min(airRadius, clearRadius);
        }
        for (int dx = minDx; dx <= maxDx; dx++) {
            for (int dz = minDz; dz <= maxDz; dz++) {
                if (dx * dx + dz * dz > airRadius * airRadius) {
                    continue;
                }
                for (int dy = 1; dy <= airHeight; dy++) {
                    int bx = cx + dx;
                    int by = cy + dy;
                    int bz = cz + dz;
                    if (occupy.contains(blockKey(world.getName(), bx, by, bz))) {
                        continue;
                    }
                    Block block = world.getBlock(bx, by, bz);
                    String type = block.getId();
                    if (Pnx.isAir(type) || Pnx.idEq(type, "minecraft:cave_air") || Pnx.idEq(type, "minecraft:void_air")) {
                        continue;
                    }
                    captureAndSet(world, bx, by, bz, "minecraft:air", capturedCoords);
                }
            }
        }

        List<RelativeBlock> deferredPortalAndFire = new ArrayList<>();
        for (RelativeBlock rel : loadedBlocks) {
            if (Pnx.idEq(rel.material(), "minecraft:nether_portal")
                    || Pnx.idEq(rel.material(), "minecraft:soul_fire")
                    || Pnx.idEq(rel.material(), "minecraft:fire")
                    || Pnx.idEq(rel.material(), "minecraft:soul_lantern")) {
                deferredPortalAndFire.add(rel);
                continue;
            }
            captureAndSet(world, cx + rel.dx(), cy + rel.dy(), cz + rel.dz(), rel, capturedCoords);
        }
        for (RelativeBlock rel : deferredPortalAndFire) {
            captureAndSet(world, cx + rel.dx(), cy + rel.dy(), cz + rel.dz(), rel, capturedCoords);
        }

        return getBossSpawnLocation();
    }

    private void captureAndSet(Level world, int bx, int by, int bz, String material, Set<String> capturedCoords) {
        captureAndSet(world, bx, by, bz, new RelativeBlock(0, 0, 0, material, null), capturedCoords);
    }

    private void captureAndSet(Level world, int bx, int by, int bz, RelativeBlock rel, Set<String> capturedCoords) {
        String key = blockKey(world.getName(), bx, by, bz);
        Block block = world.getBlock(bx, by, bz);
        schematicBlockKeys.add(key);
        String material = SpongeSchematicReader.blockIdOf(rel.data(), rel.material());
        String current = block.getId();
        if (Pnx.idEq(current, material) && !Pnx.idEq(material, "nether_portal") && rel.data() == null) {
            return;
        }
        if (Pnx.idEq(material, "soul_fire") && Pnx.isAir(world.getBlock(bx, by - 1, bz))) {
            return;
        }
        if (capturedCoords.add(key)) {
            savedBlocks.add(new SavedBlock(world, bx, by, bz, current));
        }
        setWorldBlock(world, bx, by, bz, material);
        if (Pnx.idEq(material, "nether_portal")) {
            portalBlockKeys.add(key);
        }
    }

    private void setWorldBlock(Level world, int x, int y, int z, String material) {
        try {
            Block placed = Block.get(Pnx.id(material));
            if (placed == null) {
                return;
            }
            world.setBlock(x, y, z, placed, true, false);
        } catch (Throwable ignored) {
            plugin.getLogger().warning("Схема: не удалось поставить " + material + " (" + x + "," + y + "," + z + ")");
        }
    }

    public void restoreSchematic() {
        if (!savedBlocks.isEmpty() && plugin.getPluginConfig().isRestoreBlocksOnEnd()) {
            List<SavedBlock> reverse = new ArrayList<>(savedBlocks);
            Collections.reverse(reverse);
            for (SavedBlock saved : reverse) {
                if (saved.world() == null) {
                    continue;
                }
                Block b = saved.world().getBlock(saved.x(), saved.y(), saved.z());
                if (Pnx.idEq(b.getId(), saved.blockId())) {
                    continue;
                }
                setWorldBlock(saved.world(), saved.x(), saved.y(), saved.z(), saved.blockId());
            }
        }
        savedBlocks.clear();
        schematicBlockKeys.clear();
        portalBlockKeys.clear();
        activeCenter = null;
    }

    /** Удаляет файл отката без повторной установки блоков (память уже восстановлена). */
    public void discardPersistedState(File file) {
        if (file != null && file.exists() && !file.delete()) {
            file.deleteOnExit();
        }
    }

    public void persistRestoreState(File file) {
        if (file == null || savedBlocks.isEmpty()) {
            return;
        }
        Config yaml = new org.powernukkitx.utils.Config();
        List<Map<String, Object>> list = new ArrayList<>();
        for (SavedBlock saved : savedBlocks) {
            if (saved.world() == null) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("world", saved.world().getName());
            row.put("x", saved.x());
            row.put("y", saved.y());
            row.put("z", saved.z());
            row.put("data", saved.blockId());
            list.add(row);
        }
        yaml.set("blocks", list);
        try {
            file.getParentFile().mkdirs();
            yaml.save(file);
        } catch (Throwable ex) {
            plugin.getLogger().warning("Не удалось сохранить откат схемы: " + ex.getMessage());
        }
    }

    public boolean restorePersistedState(File file) {
        if (file == null || !file.exists()) {
            return false;
        }
        Config yaml = Pnx.yaml(file);
        List<?> raw = yaml.getList("blocks");
        if (raw == null || raw.isEmpty()) {
            file.delete();
            return false;
        }
        List<SavedBlock> snapshot = new ArrayList<>();
        for (Object entry : raw) {
            if (!(entry instanceof Map<?, ?> map)) {
                continue;
            }
            String worldName = String.valueOf(map.get("world"));
            Level world = Pnx.world(worldName);
            if (world == null) {
                continue;
            }
            int x = toInt(map.get("x"), 0);
            int y = toInt(map.get("y"), 0);
            int z = toInt(map.get("z"), 0);
            Object dataObj = map.get("data");
            if (dataObj == null) {
                continue;
            }
            snapshot.add(new SavedBlock(world, x, y, z, String.valueOf(dataObj)));
        }
        if (!snapshot.isEmpty()) {
            List<SavedBlock> reverse = new ArrayList<>(snapshot);
            Collections.reverse(reverse);
            for (SavedBlock saved : reverse) {
                Block b = saved.world().getBlock(saved.x(), saved.y(), saved.z());
                if (!Pnx.idEq(b.getId(), saved.blockId())) {
                    saved.world().setBlock(saved.x(), saved.y(), saved.z(),
                            Block.get(Pnx.id(saved.blockId())), true, false);
                }
            }
        }
        if (!file.delete()) {
            file.deleteOnExit();
        }
        return !snapshot.isEmpty();
    }

    public Location getBossSpawnLocation() {
        if (activeCenter == null) {
            return null;
        }
        return activeCenter.clone().add(
                bossSpawnOffset.getX(),
                bossSpawnOffset.getY(),
                bossSpawnOffset.getZ()
        );
    }

    public boolean isRiftPortalOrZone(Location loc) {
        if (loc == null || loc.getLevel() == null) {
            return false;
        }
        String key = blockKey(loc.getLevel().getName(), loc.getFloorX(), loc.getFloorY(), loc.getFloorZ());
        if (portalBlockKeys.contains(key) || schematicBlockKeys.contains(key)) {
            return true;
        }
        if (activeCenter != null && activeCenter.getLevel().equals(loc.getLevel())) {
            int radius = plugin.getPluginConfig().getProtectionRadius() + 4;
            return activeCenter.distanceSquared(loc) <= (double) (radius * radius);
        }
        return false;
    }

    public boolean isProtectedBlock(Location loc) {
        if (!plugin.getPluginConfig().isProtectRegion() || loc == null || loc.getLevel() == null) {
            return false;
        }
        String key = blockKey(loc.getLevel().getName(), loc.getFloorX(), loc.getFloorY(), loc.getFloorZ());
        if (schematicBlockKeys.contains(key)) {
            return true;
        }
        if (activeCenter != null && activeCenter.getLevel().equals(loc.getLevel())) {
            int r = plugin.getPluginConfig().getProtectionRadius();
            double dx = Math.abs(loc.getX() - activeCenter.getX());
            double dy = Math.abs(loc.getY() - activeCenter.getY());
            double dz = Math.abs(loc.getZ() - activeCenter.getZ());
            return dx <= r && dz <= r && dy <= 12;
        }
        return false;
    }

    public int saveCustomSchematicFromWorld(Location center, int radius) throws IOException {
        Level world = center.getLevel();
        if (world == null) {
            return 0;
        }
        int cx = center.getFloorX();
        int cy = center.getFloorY();
        int cz = center.getFloorZ();

        List<Map<String, Object>> serializedBlocks = new ArrayList<>();
        loadedBlocks.clear();

        for (int dy = -1; dy <= radius + 3; dy++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    Block block = world.getBlock(cx + dx, cy + dy, cz + dz);
                    String type = block.getId();
                    if (Pnx.isAir(type)) {
                        continue;
                    }
                    Map<String, Object> entry = new LinkedHashMap<>();
                    entry.put("x", dx);
                    entry.put("y", dy);
                    entry.put("z", dz);
                    entry.put("material", type);
                    serializedBlocks.add(entry);
                    loadedBlocks.add(new RelativeBlock(dx, dy, dz, type));
                }
            }
        }

        File schemDir = new File(plugin.getDataFolder(), "schematics");
        if (!schemDir.exists()) {
            schemDir.mkdirs();
        }
        File schemFile = new File(schemDir, schematicFileName != null ? schematicFileName : plugin.getPluginConfig().getSchematicFile());
        Config yaml = new org.powernukkitx.utils.Config();
        yaml.set("name", "infernal_rift_custom");
        yaml.set("boss-spawn-offset.x", 0.5);
        yaml.set("boss-spawn-offset.y", 1.0);
        yaml.set("boss-spawn-offset.z", 2.5);
        yaml.set("blocks", serializedBlocks);
        yaml.save(schemFile);

        return serializedBlocks.size();
    }

    public Location getActiveCenter() {
        return activeCenter;
    }

    private String blockKey(String worldName, int x, int y, int z) {
        return worldName + ":" + x + ":" + y + ":" + z;
    }
}
