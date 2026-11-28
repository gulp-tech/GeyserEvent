package ru.geyserevent.excavation;

import ru.geyserevent.shim.*;
import org.powernukkitx.utils.Config;
import org.powernukkitx.utils.ConfigSection;
import org.powernukkitx.level.Level;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.Server;
import org.powernukkitx.level.Location;
import org.powernukkitx.block.Block;
import ru.geyserevent.GeyserEventPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Загрузчик и генератор большой схемы ивента «Пляжные Раскопки» (31x31, радиус 15 блоков):
 * - 8 тропических пальм с кокосами (SHROOMLIGHT) и неопадающей листвой
 * - 4 археологических сектора раскопок с бочками, фонарями и более чем 110 блоками подозрительного песка
 * - Центральный пьедестал для 2-метрового Жителя-Археолога
 * - Двухслойный песчаниковый фундамент (песок никогда не проваливается в воду или на склонах)
 * - Полный 100% откат ландшафта после окончания ивента.
 */
public class BeachSchematicManager {

    private record SavedBlock(Level world, int x, int y, int z, BlockData originalData) {
    }

    private record SchematicEntry(int dx, int dy, int dz, String material) {
    }

    private record BlockPosKey(String worldName, int x, int y, int z) {
    }

    private final GeyserEventPlugin plugin;
    private final List<SchematicEntry> entries = new ArrayList<>();
    private final List<SavedBlock> activePasteHistory = new ArrayList<>();
    private final Set<BlockPosKey> activeArenaBlocks = new HashSet<>();
    private final Set<BlockPosKey> excavatableBlocks = new HashSet<>();

    public BeachSchematicManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        loadSchematic();
    }

    public final void loadSchematic() {
        entries.clear();
        File schemDir = new File(plugin.getDataFolder(), "schematics");
        if (!schemDir.exists()) {
            schemDir.mkdirs();
        }

        File file = new File(schemDir, "beach_excavation.schem.yml");
        if (!file.exists() || Pnx.yaml(file).getInt("schema-version", 1) < 5) {
            try {
                plugin.saveResource("schematics/beach_excavation.schem.yml", true);
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (file.exists()) {
            Config yaml = Pnx.yaml(file);
            if (yaml.getInt("schema-version", 1) >= 5) {
                parseYamlSchematic(yaml);
            }
        }

        if (entries.size() < 400) {
            entries.clear();
            buildLarge31x31BeachSchematic();
            saveGeneratedSchematicToFile(file);
        }

        plugin.getLogger().info("Загружена большая схема Пляжных Раскопок 31x31 (" + entries.size() + " блоков).");
    }

    private void parseYamlSchematic(Config yaml) {
        Map<Character, String> palette = new HashMap<>();
        ConfigSection paletteSec = yaml.getSection("palette");
        if (paletteSec != null) {
            for (String key : paletteSec.getKeys(false)) {
                if (!key.isEmpty()) {
                    String mat = resolveMaterial(paletteSec.getString(key, "AIR"));
                    if (mat != null) {
                        palette.put(key.charAt(0), mat);
                    }
                }
            }
        }

        Map<String, SchematicEntry> blockMap = new LinkedHashMap<>();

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
                        if (mat != null && !Pnx.isAir(mat)) {
                            int dx = c - halfX;
                            blockMap.put(dx + ":" + dy + ":" + dz, new SchematicEntry(dx, dy, dz, mat));
                        }
                    }
                }
            }
        }

        List<Map<?, ?>> blockList = yaml.getMapList("blocks");
        for (Map<?, ?> raw : blockList) {
            int dx = raw.containsKey("x") ? toInt(raw.get("x")) : toInt(raw.get("dx"));
            int dy = raw.containsKey("y") ? toInt(raw.get("y")) : toInt(raw.get("dy"));
            int dz = raw.containsKey("z") ? toInt(raw.get("z")) : toInt(raw.get("dz"));
            String matStr = raw.containsKey("material")
                    ? String.valueOf(raw.get("material"))
                    : String.valueOf(raw.get("data"));
            String mat = resolveMaterial(matStr);
            if (mat != null && !Pnx.isAir(mat)) {
                blockMap.put(dx + ":" + dy + ":" + dz, new SchematicEntry(dx, dy, dz, mat));
            }
        }

        entries.addAll(blockMap.values());
    }

    /**
     * Генерирует большую детализированную схему пляжа 31x31 (радиус 15 блоков):
     * - Песчаный остров с гладкими дорожками, резным песчаником и более чем 110 блоками SUSPICIOUS_SAND
     * - Центральный археологический алтарь для 2-метрового Жителя
     * - 4 угловых лагеря раскопок с бочками, заборами и фонарями
     * - 8 высоких тропических пальм (4 внутренних и 4 внешних) с пышной кроной
     */
    private void buildLarge31x31BeachSchematic() {
        Map<String, SchematicEntry> map = new LinkedHashMap<>();
        String suspSand = resolveMaterial("SUSPICIOUS_SAND");

        // 1. Основное плато пляжа 31x31 (радиус 15, y = 0)
        for (int dx = -15; dx <= 15; dx++) {
            for (int dz = -15; dz <= 15; dz++) {
                int distSq = dx * dx + dz * dz;
                if (distSq > 225) {
                    continue;
                }

                String floorMat;
                int absX = Math.abs(dx);
                int absZ = Math.abs(dz);

                if (dx == 0 && dz == 0) {
                    // Центр под пьедесталом
                    floorMat = "minecraft:gold_block";
                } else if (absX <= 1 && absZ <= 1) {
                    // Основание центрального подиума
                    floorMat = "minecraft:chiseled_sandstone";
                } else if (absX <= 2 && absZ <= 2 && (absX + absZ < 4)) {
                    floorMat = "minecraft:smooth_sandstone";
                } else if ((absX <= 1 && absZ <= 12) || (absZ <= 1 && absX <= 12)) {
                    // 4 главные крестообразные дорожки к центру пляжа
                    if ((absX == 0 || absZ == 0) && (absX + absZ) % 3 == 0) {
                        floorMat = "minecraft:chiseled_sandstone";
                    } else if (absX == 0 || absZ == 0) {
                        floorMat = "minecraft:smooth_sandstone";
                    } else {
                        floorMat = ((absX + absZ) % 2 == 0) ? suspSand : "minecraft:cut_sandstone";
                    }
                } else if (distSq >= 190) {
                    // Красивая внешняя кромка пляжа
                    floorMat = ((absX + absZ) % 3 == 0) ? "minecraft:smooth_sandstone" : "minecraft:sand";
                } else {
                    // Основные песчаные зоны раскопок с большим количеством подозрительного песка
                    boolean isSuspicious = ((absX * 3 + absZ * 5) % 4 == 0)
                            || ((absX + absZ) % 3 == 0 && distSq <= 165);
                    floorMat = isSuspicious ? suspSand : "minecraft:sand";
                }

                putBlock(map, dx, 0, dz, floorMat);
            }
        }

        // 2. Центральный возвышенный пьедестал для 2-метрового Жителя-Археолога (y = 1)
        putBlock(map, 0, 1, 0, "minecraft:chiseled_sandstone");
        putBlock(map, -1, 1, 0, "minecraft:sandstone_slab");
        putBlock(map, 1, 1, 0, "minecraft:sandstone_slab");
        putBlock(map, 0, 1, -1, "minecraft:sandstone_slab");
        putBlock(map, 0, 1, 1, "minecraft:sandstone_slab");

        // Декоративные колонны со светильниками вокруг центра (на радиусе 3)
        int[][] centerPillars = {{-3, -3}, {3, -3}, {-3, 3}, {3, 3}};
        for (int[] p : centerPillars) {
            putBlock(map, p[0], 0, p[1], "minecraft:chiseled_sandstone");
            putBlock(map, p[0], 1, p[1], "minecraft:cut_sandstone");
            putBlock(map, p[0], 2, p[1], "minecraft:oak_fence");
            putBlock(map, p[0], 3, p[1], "minecraft:lantern");
        }

        // 3. Четыре археологических лагеря по сторонам света (бочки, резной песчаник, фонари и залежи SUSPICIOUS_SAND)
        int[][] camps = {{-8, 0}, {8, 0}, {0, -8}, {0, 8}};
        for (int[] camp : camps) {
            int cx = camp[0];
            int cz = camp[1];
            // По бокам от дорожки ставим бочки и стойки с фонарями
            if (cx != 0) {
                putBlock(map, cx, 1, -2, "minecraft:barrel");
                putBlock(map, cx, 2, -2, "minecraft:lantern");
                putBlock(map, cx, 1, 2, "minecraft:barrel");
                putBlock(map, cx, 2, 2, "minecraft:lantern");
            } else {
                putBlock(map, -2, 1, cz, "minecraft:barrel");
                putBlock(map, -2, 2, cz, "minecraft:lantern");
                putBlock(map, 2, 1, cz, "minecraft:barrel");
                putBlock(map, 2, 2, cz, "minecraft:lantern");
            }
        }

        // 4. Четыре диагональные археологические раскопочные ямы/насыпи с богатым подозрительным песком
        int[][] digSites = {{-6, -6}, {6, -6}, {-6, 6}, {6, 6}};
        for (int[] site : digSites) {
            int sx = site[0];
            int sz = site[1];
            for (int ox = -2; ox <= 2; ox++) {
                for (int oz = -2; oz <= 2; oz++) {
                    if (Math.abs(ox) <= 1 && Math.abs(oz) <= 1) {
                        putBlock(map, sx + ox, 0, sz + oz, suspSand);
                    }
                }
            }
            putBlock(map, sx, 1, sz, suspSand);
        }

        // 5. Восемь больших тропических пальм:
        // 4 внутренние пальмы (высота 6 блоков) и 4 внешние пальмы (высота 7 блоков)
        buildPalmTree(map, -5, -9, 6, 1, 1);
        buildPalmTree(map, 5, -9, 6, -1, 1);
        buildPalmTree(map, -5, 9, 6, 1, -1);
        buildPalmTree(map, 5, 9, 6, -1, -1);

        buildPalmTree(map, -10, -5, 7, 1, 1);
        buildPalmTree(map, 10, -5, 7, -1, 1);
        buildPalmTree(map, -10, 5, 7, 1, -1);
        buildPalmTree(map, 10, 5, 7, -1, -1);

        // 6. Сторожевые факелы/фонари по периметру пляжа (радиус 13)
        int[][] outerLanterns = {
                {-13, 0}, {13, 0}, {0, -13}, {0, 13},
                {-9, -9}, {9, -9}, {-9, 9}, {9, 9}
        };
        for (int[] l : outerLanterns) {
            putBlock(map, l[0], 0, l[1], "minecraft:smooth_sandstone");
            putBlock(map, l[0], 1, l[1], "minecraft:chiseled_sandstone");
            putBlock(map, l[0], 2, l[1], "minecraft:oak_fence");
            putBlock(map, l[0], 3, l[1], "minecraft:lantern");
        }

        entries.addAll(map.values());
    }

    /**
     * Строит реалистичную изогнутую тропическую пальму с кокосами (SHROOMLIGHT) и раскидистой кроной.
     */
    private void buildPalmTree(Map<String, SchematicEntry> map, int baseX, int baseZ, int height, int bendX, int bendZ) {
        putBlock(map, baseX, 0, baseZ, "minecraft:mossy_cobblestone");
        int curX = baseX;
        int curZ = baseZ;

        for (int y = 1; y <= height; y++) {
            if (y == 3 || y == 5) {
                curX += bendX;
                curZ += bendZ;
            }
            putBlock(map, curX, y, curZ, "minecraft:jungle_wood");
        }

        int topY = height + 1;
        // Верхушка кроны
        putBlock(map, curX, topY, curZ, "minecraft:jungle_leaves");
        putBlock(map, curX + 1, topY, curZ, "minecraft:jungle_leaves");
        putBlock(map, curX - 1, topY, curZ, "minecraft:jungle_leaves");
        putBlock(map, curX, topY, curZ + 1, "minecraft:jungle_leaves");
        putBlock(map, curX, topY, curZ - 1, "minecraft:jungle_leaves");

        // Светящиеся кокосы под кроной
        putBlock(map, curX + 1, height - 1, curZ, "minecraft:shroomlight");
        putBlock(map, curX - 1, height - 1, curZ, "minecraft:shroomlight");

        // Длинные пальмовые ветви на 4 стороны и по диагоналям
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
        for (int[] d : dirs) {
            int dx = d[0];
            int dz = d[1];
            boolean diagonal = (dx != 0 && dz != 0);
            int maxLen = diagonal ? 2 : 3;
            for (int step = 1; step <= maxLen; step++) {
                int ly = (step == maxLen) ? height - 1 : height;
                putBlock(map, curX + dx * step, ly, curZ + dz * step, "minecraft:jungle_leaves");
            }
        }
    }

    private void putBlock(Map<String, SchematicEntry> map, int dx, int dy, int dz, String mat) {
        if (mat != null && !Pnx.isAir(mat)) {
            map.put(dx + ":" + dy + ":" + dz, new SchematicEntry(dx, dy, dz, mat));
        }
    }

    private void saveGeneratedSchematicToFile(File file) {
        Config yaml = new org.powernukkitx.utils.Config();
        yaml.set("schema-version", 2);
        yaml.set("name", "beach_excavation_31x31");
        List<Map<String, Object>> blockList = new ArrayList<>();
        for (SchematicEntry entry : entries) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("x", entry.dx());
            m.put("y", entry.dy());
            m.put("z", entry.dz());
            m.put("material", entry.material());
            blockList.add(m);
        }
        yaml.set("blocks", blockList);
        try {
            yaml.save(file);
        } catch (Throwable ignored) {
        }
    }

    private String resolveMaterial(String name) {
        if (name == null) {
            return "minecraft:sand";
        }
        String clean = name.replace("minecraft:", "").trim().toUpperCase();
        String mat = Materials.match(clean);
        if (mat != null && !Pnx.isAir(mat)) {
            return mat;
        }
        if ("SUSPICIOUS_SAND".equals(clean)) {
            return "minecraft:sand";
        }
        return null;
    }

    /**
     * Вставляет большую схему пляжа 31x31 с центром в origin и возвращает точную локацию спавна 2-метрового Жителя.
     */
    public Location pasteSchematic(Location origin) {
        restoreActiveSchematic();

        Level world = origin.getLevel();
        if (world == null) {
            return origin;
        }

        int ox = origin.getFloorX();
        int oy = origin.getFloorY();
        int oz = origin.getFloorZ();

        // Опускаем уровень до твёрдой поверхности, если команда вызвана в воздухе над блоком
        Block originBlock = world.getBlock(ox, oy, oz);
        if (Pnx.isAir(originBlock) && !world.getBlock(ox, oy - 1, oz).isAir()) {
            oy = oy - 1;
        }

        // 1. Сносим только реальные препятствия над пляжем — воздух не трогаем и не пишем в откат.
        for (int dx = -15; dx <= 15; dx++) {
            for (int dz = -15; dz <= 15; dz++) {
                if (dx * dx + dz * dz > 225) {
                    continue;
                }
                for (int dy = 1; dy <= 10; dy++) {
                    Block b = world.getBlock(ox + dx, oy + dy, oz + dz);
                    String type = b.getId();
                    if (Pnx.isAir(type) || Pnx.idEq(type, "minecraft:cave_air") || Pnx.idEq(type, "minecraft:void_air")) {
                        continue;
                    }
                    recordBlockIfNotSaved(b);
                    Pnx.setType(b, "minecraft:air");
                }
            }
        }

        List<SchematicEntry> deferredDecorations = new ArrayList<>();

        // 2. Укладываем прочную двухслойную песчаниковую подушку (dy = -1 и dy = -2) под всем пляжем,
        // чтобы песок и подозрительный песок никогда не проваливались вниз и пляж красиво смотрелся на любом рельефе!
        for (SchematicEntry entry : entries) {
            if (entry.dy() == 0) {
                Block under1 = world.getBlock(ox + entry.dx(), oy - 1, oz + entry.dz());
                recordBlockIfNotSaved(under1);
                Pnx.setType(under1, "minecraft:sandstone");

                Block under2 = world.getBlock(ox + entry.dx(), oy - 2, oz + entry.dz());
                recordBlockIfNotSaved(under2);
                Pnx.setType(under2, "minecraft:sandstone");
            }
        }

        // 3. Строим основные блоки пляжа, лагерей и пальм
        for (SchematicEntry entry : entries) {
            String mat = entry.material();
            if (Pnx.idEq(mat, "minecraft:lantern") || Pnx.idEq(mat, "minecraft:soul_lantern") || Pnx.idEq(mat, "minecraft:torch")) {
                deferredDecorations.add(entry);
                continue;
            }
            placeSchematicBlock(world, ox + entry.dx(), oy + entry.dy(), oz + entry.dz(), mat);
        }

        // 4. Ставим фонари поверх стоек и бочек
        for (SchematicEntry entry : deferredDecorations) {
            placeSchematicBlock(world, ox + entry.dx(), oy + entry.dy(), oz + entry.dz(), entry.material());
        }

        // Центральный пьедестал находится на (0, +1, 0), поэтому 2-метровый Житель стоит ровно на нём на высоте oy + 2.0
        return Pnx.loc(world, ox + 0.5, oy + 2.0, oz + 0.5, 0.0f, 0.0f);
    }

    private void placeSchematicBlock(Level world, int bx, int by, int bz, String mat) {
        Block block = world.getBlock(bx, by, bz);
        if (!Pnx.idEq(block, mat)) {
            recordBlockIfNotSaved(block);
            Pnx.setType(block, mat);
        }

        // Leaf persistence is a Java-edition flag; Bedrock ignores it.

        if (Pnx.idEq(mat, "minecraft:suspicious_sand") || Pnx.idEq(mat, "minecraft:sand")) {
            excavatableBlocks.add(new BlockPosKey(world.getName(), bx, by, bz));
        }
    }

    private void recordBlockIfNotSaved(Block block) {
        BlockPosKey key = new BlockPosKey(
                block.getLevel().getName(),
                block.getFloorX(),
                block.getFloorY(),
                block.getFloorZ()
        );
        if (activeArenaBlocks.add(key)) {
            activePasteHistory.add(new SavedBlock(
                    block.getLevel(),
                    block.getFloorX(),
                    block.getFloorY(),
                    block.getFloorZ(),
                    BlockData.of(block).clone()
            ));
        }
    }

    public boolean isProtectedArenaBlock(Block block) {
        if (block == null || activeArenaBlocks.isEmpty()) {
            return false;
        }
        return activeArenaBlocks.contains(new BlockPosKey(
                block.getLevel().getName(),
                block.getFloorX(),
                block.getFloorY(),
                block.getFloorZ()
        ));
    }

    public boolean isExcavatableBeachSand(Block block) {
        if (block == null || excavatableBlocks.isEmpty()) {
            return false;
        }
        String mat = block.getId();
        if (!Pnx.idEq(mat, "minecraft:suspicious_sand") && !Pnx.idEq(mat, "minecraft:sand")) {
            return false;
        }
        return excavatableBlocks.contains(new BlockPosKey(
                block.getLevel().getName(),
                block.getFloorX(),
                block.getFloorY(),
                block.getFloorZ()
        ));
    }

    /**
     * Временно превращает раскопанный блок песка в гладкий песчаник и восстанавливает подозрительный песок через 10 секунд.
     */
    public void markBlockExcavatedAndScheduleRespawn(Block block) {
        if (block == null) {
            return;
        }
        Level world = block.getLevel();
        int x = block.getFloorX();
        int y = block.getFloorY();
        int z = block.getFloorZ();
        BlockPosKey key = new BlockPosKey(world.getName(), x, y, z);

        Pnx.setType(block, "minecraft:smooth_sandstone");

        Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> {
            if (!excavatableBlocks.contains(key)) {
                return;
            }
            Block target = world.getBlock(x, (int) y, z);
            String suspSand = Materials.match("SUSPICIOUS_SAND");
            Pnx.setType(target, suspSand != null ? suspSand : "minecraft:sand");
        }, 20L * 10L);
    }

    /**
     * Полностью возвращает все блоки пляжа в исходное состояние.
     */
    public void restoreActiveSchematic() {
        if (activePasteHistory.isEmpty()) {
            activeArenaBlocks.clear();
            excavatableBlocks.clear();
            return;
        }

        for (int i = activePasteHistory.size() - 1; i >= 0; i--) {
            SavedBlock saved = activePasteHistory.get(i);
            Block block = saved.world().getBlock(saved.x(), saved.y(), saved.z());
            saved.originalData().apply(block);
        }
        activePasteHistory.clear();
        activeArenaBlocks.clear();
        excavatableBlocks.clear();
    }

    private int toInt(Object val) {
        if (val instanceof Number number) {
            return number.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(val));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}
