package ru.geyserevent.mine;

import ru.geyserevent.shim.*;
import org.powernukkitx.utils.Config;
import org.powernukkitx.utils.ConfigSection;
import org.powernukkitx.scheduler.TaskHandler;
import org.powernukkitx.level.Level;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.Server;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Sound;
import org.powernukkitx.item.enchantment.Enchantment;
import org.powernukkitx.entity.item.EntityArmorStand;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.Player;
import org.powernukkitx.item.Item;
import org.powernukkitx.inventory.fake.FakeInventory;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.excavation.BrushTier;
import ru.geyserevent.util.ColorUtil;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Менеджер 3D-Рюкзака Шахтёра, его прокачки (Уровни 1..6) и кастомной руды
 * для постоянного ивента «Шахта Древних (Жила Жеод)» на 0 ~ 0.
 *
 * Ключевые механики:
 * 1) Когда игрок заходит в радиус ивента «Шахта Древних», на его спине появляется
 *    кастомный 3D-рюкзак (через ресурс-пак GeyserEvent-Pack.mcpack), который НЕ трогает
 *    и НЕ занимает слоты брони игрока! При выходе из зоны рюкзак мгновенно исчезает.
 * 2) Все старые/забаганные стойки с рюкзаками автоматически удаляются при загрузке плагина
 *    и каждую секунду при проверке мира.
 * 3) Вместимость рюкзака определяет, сколько руды и жеод игрок может нести одновременно:
 *    Уровень 1: 15 руды | Уровень 2: 30 | Уровень 3: 50 | Уровень 4: 75 | Уровень 5: 110 | Уровень 6: 160.
 * 4) Когда игрок ломает руду или жеоду в шахте, предмет падает НА ПОЛ, а не сразу в инвентарь.
 * 5) Если игрок умирает, вся его добытая руда и жеоды выпадают НА ПОЛ на месте смерти.
 */
public class MinerBackpackManager {

    public static final int MAX_BACKPACK_LEVEL = 6;

    private static final int[] LEVEL_CAPACITIES = {0, 15, 30, 50, 75, 110, 160};
    private static final int[] LEVEL_UPGRADE_COSTS = {0, 0, 150, 400, 900, 1800, 3500};
    private static final int[] LEVEL_GEODE_BONUS_PCT = {0, 0, 5, 10, 15, 20, 25};
    private static final String[] LEVEL_NAMES = {
            "",
            "&7Походный кожаный мешок",
            "&aУкреплённый рюкзак рудокопа",
            "&bКованый шахтёрский ранец",
            "&dАметистовый горный короб",
            "&6Королевский ранец кузнеца",
            "&#FFB81C&lДревний Ковчег Титанов"
    };

    private final GeyserEventPlugin plugin;
    private final NamespacedKey mineOreKey;
    private final NamespacedKey visualBackpackKey;
    private final NamespacedKey visualBackpackOwnerKey;
    private final File dataFile;

    private final Map<UUID, Integer> playerLevels = new HashMap<>();
    private final Map<UUID, Integer> playerForgePoints = new HashMap<>();
    private final Map<UUID, Integer> playerTotalMined = new HashMap<>();
    private final Map<UUID, EntityArmorStand> visualBackpackStands = new HashMap<>();
    private final Map<UUID, Float> lastSyncedYaw = new HashMap<>();
    private final Map<UUID, Long> fullBackpackWarnCooldown = new HashMap<>();

    private TaskHandler backpackSyncTask;

    /**
     * Троттлинг синхронизации рюкзака из PlayerMoveEvent (мс -> время последней синхронизации).
     */
    private final Map<UUID, Long> moveSyncCooldown = new HashMap<>();

    public enum MineOreType {
        COPPER("COPPER", "&6Древняя медная руда", "minecraft:raw_copper", "minecraft:copper_ingot", 2, 3, 1),
        IRON("IRON", "&fДревняя железная руда", "minecraft:raw_iron", "minecraft:iron_ingot", 4, 2, 2),
        GOLD("GOLD", "&eДревняя золотая руда", "minecraft:raw_gold", "minecraft:gold_ingot", 7, 2, 4),
        EMERALD("EMERALD", "&aДревний кристалл изумруда", "minecraft:emerald", "minecraft:emerald", 12, 2, 8),
        DIAMOND("DIAMOND", "&bДревний алмазный осколок", "minecraft:diamond", "minecraft:diamond", 18, 1, 14),
        ANCIENT_DEBRIS("ANCIENT_DEBRIS", "&#FF8C00Осколок древних обломков", "minecraft:netherite_scrap", "minecraft:netherite_scrap", 35, 1, 30);

        private final String id;
        private final String displayName;
        private final String dropMaterial;
        private final String smeltedMaterial;
        private final int forgePoints;
        private final int smeltedAmount;
        private final int bonusShards;

        MineOreType(String id, String displayName, String dropMaterial, String smeltedMaterial,
                    int forgePoints, int smeltedAmount, int bonusShards) {
            this.id = id;
            this.displayName = displayName;
            this.dropMaterial = dropMaterial;
            this.smeltedMaterial = smeltedMaterial;
            this.forgePoints = forgePoints;
            this.smeltedAmount = smeltedAmount;
            this.bonusShards = bonusShards;
        }

        public String getId() {
            return id;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDropMaterial() {
            return dropMaterial;
        }

        public String getSmeltedMaterial() {
            return smeltedMaterial;
        }

        public int getForgePoints() {
            return forgePoints;
        }

        public int getSmeltedAmount() {
            return smeltedAmount;
        }

        public int getBonusShards() {
            return bonusShards;
        }

        public static MineOreType fromBlockMaterial(String blockMat) {
            if (blockMat == null) {
                return null;
            }
            String name = ru.geyserevent.pnx.Ids.bukkitName(blockMat);
            return switch (name) {
                case "DEEPSLATE_COPPER_ORE", "COPPER_ORE", "RAW_COPPER_BLOCK" -> COPPER;
                case "DEEPSLATE_IRON_ORE", "IRON_ORE", "RAW_IRON_BLOCK" -> IRON;
                case "DEEPSLATE_GOLD_ORE", "GOLD_ORE", "NETHER_GOLD_ORE", "GILDED_BLACKSTONE", "RAW_GOLD_BLOCK" -> GOLD;
                case "DEEPSLATE_EMERALD_ORE", "EMERALD_ORE" -> EMERALD;
                case "DEEPSLATE_DIAMOND_ORE", "DIAMOND_ORE" -> DIAMOND;
                case "ANCIENT_DEBRIS" -> ANCIENT_DEBRIS;
                default -> null;
            };
        }

        public static MineOreType fromId(String raw) {
            if (raw == null) {
                return null;
            }
            for (MineOreType t : values()) {
                if (t.id.equalsIgnoreCase(raw.trim())) {
                    return t;
                }
            }
            return null;
        }
    }

    public MinerBackpackManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        this.mineOreKey = new NamespacedKey(plugin, "mine_ore_type");
        this.visualBackpackKey = new NamespacedKey(plugin, "visual_backpack");
        this.visualBackpackOwnerKey = new NamespacedKey(plugin, "visual_backpack_owner");
        this.dataFile = new File(plugin.getDataFolder(), "backpacks.yml");
        loadData();
        // При старте сразу очищаем любые старые стойки рюкзаков в мире
        Bukkit.getScheduler().scheduleDelayedTask(plugin, this::purgeOrphanedBackpackStands, (int) 5L);
        startVisualBackpackSyncTask();
    }

    public final void loadData() {
        playerLevels.clear();
        playerForgePoints.clear();
        playerTotalMined.clear();
        if (!dataFile.exists()) {
            return;
        }
        Config yml = Pnx.yaml(dataFile);
        ConfigSection sec = yml.getSection("players");
        if (sec == null) {
            return;
        }
        for (String key : sec.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                int lvl = Math.max(1, Math.min(MAX_BACKPACK_LEVEL, sec.getInt(key + ".level", 1)));
                int pts = Math.max(0, sec.getInt(key + ".points", 0));
                int mined = Math.max(0, sec.getInt(key + ".mined", 0));
                playerLevels.put(uuid, lvl);
                playerForgePoints.put(uuid, pts);
                playerTotalMined.put(uuid, mined);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public synchronized void saveData() {
        Config yml = new org.powernukkitx.utils.Config();
        Set<UUID> allUuids = new HashSet<>();
        allUuids.addAll(playerLevels.keySet());
        allUuids.addAll(playerForgePoints.keySet());
        allUuids.addAll(playerTotalMined.keySet());

        for (UUID uuid : allUuids) {
            String path = "players." + uuid;
            yml.set(path + ".level", getBackpackLevel(uuid));
            yml.set(path + ".points", getForgePoints(uuid));
            yml.set(path + ".mined", getTotalMined(uuid));
        }
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            yml.save(dataFile);
        } catch (Throwable e) {
            plugin.getLogger().warning("Не удалось сохранить backpacks.yml: " + e.getMessage());
        }
    }

    // =========================================================================
    // 3D-РЮКЗАК НА СПИНЕ ИГРОКА (БЕЗ ЗАТРАГИВАНИЯ БРОНИ, С АВТО-ОЧИСТКОЙ)
    // =========================================================================

    private void startVisualBackpackSyncTask() {
        if (backpackSyncTask != null) {
            backpackSyncTask.cancel();
        }
        backpackSyncTask = Bukkit.getScheduler().scheduleDelayedRepeatingTask(plugin, this::syncVisualBackpacks, (int) 15L, (int) 15L);
    }

    /**
     * Обновляет позицию 3D-рюкзака за спиной каждого игрока внутри «Шахты Древних»
     * и мгновенно убирает его, если игрок вышел за пределы территории ивента.
     */
    public void syncVisualBackpacks() {
        AncientMineManager mineMgr = plugin.getAncientMineManager();
        if (mineMgr == null || !mineMgr.isMineActive()) {
            despawnAllVisualBackpacks(false);
            return;
        }

        // Чистим кулдауны ушедших игроков (маленькая карта, поэтому дешево)
        moveSyncCooldown.keySet().removeIf(uuid -> Bukkit.getPlayer(uuid) == null);

        Set<UUID> activeInside = new HashSet<>();
        for (Player player : Pnx.players()) {
            if (!player.isOnline() || player.isAlive() == false || player.getGamemode() == Player.SPECTATOR) {
                continue;
            }
            if (mineMgr.isPlayerInsideMineZone(player.getLocation())) {
                activeInside.add(player.getUniqueId());
                syncSinglePlayerBackpack(player);
            }
        }

        // Удаляем визуальный рюкзак у всех, кто вышел из зоны шахты или вышел с сервера
        var it = visualBackpackStands.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (!activeInside.contains(entry.getKey())) {
                lastSyncedYaw.remove(entry.getKey());
                EntityArmorStand stand = entry.getValue();
                Player p = Bukkit.getPlayer(entry.getKey());
                if (stand != null) {
                    if (p != null) {
                        p.dismountEntity(stand);
                    }
                    if ((!stand.isClosed())) {
                        Pnx.remove(stand);
                    }
                }
                it.remove();
                if (p != null && p.isOnline()) {
                    p.sendMessage(ColorUtil.color("&e┠ &7Рюкзак шахтёра снят со спины (вы покинули Шахту Древних)."));
                }
            }
        }
    }

    /**
     * Вызывается также при движении/телепортации игрока для мгновенного обновления без задержки.
     */
    public void onPlayerMovedOrTeleported(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        boolean hasStand = visualBackpackStands.containsKey(uuid);
        long now = System.currentTimeMillis();
        Long last = moveSyncCooldown.get(uuid);
        if (last != null && now - last < 150L && hasStand) {
            return;
        }
        moveSyncCooldown.put(uuid, now);
        AncientMineManager mineMgr = plugin.getAncientMineManager();
        if (mineMgr == null || !mineMgr.isMineActive() || player.isAlive() == false || player.getGamemode() == Player.SPECTATOR) {
            // Оптимизация: раньше removeVisualBackpack вызывался на КАЖДОЕ движение игрока,
            // даже когда снимать было нечего
            if (hasStand) {
                removeVisualBackpack(player);
            }
            return;
        }
        if (mineMgr.isPlayerInsideMineZone(player.getLocation())) {
            syncSinglePlayerBackpack(player);
        } else if (hasStand) {
            removeVisualBackpack(player);
            player.sendMessage(ColorUtil.color("&e┠ &7Рюкзак шахтёра снят со спины (вы покинули Шахту Древних)."));
        }
    }

    private void syncSinglePlayerBackpack(Player player) {
        UUID uuid = player.getUniqueId();

        // Оптимизация FPS (v1.9.9): 3D-рюкзак — награда шахтёра. Раньше стойка с кастомной
        // моделью создавалась КАЖДОМУ игроку в зоне шахты (на людном спавне это десятки
        // дополнительных сущностей с 3D-моделями — прямое падение FPS у всех вокруг).
        // Теперь рюкзак виден только тем, кто реально добыл руду или жеоду.
        if (getTotalMined(uuid) <= 0) {
            if (visualBackpackStands.containsKey(uuid)) {
                removeVisualBackpack(player);
            }
            return;
        }

        Location pLoc = player.getLocation();
        if (pLoc.getLevel() == null) {
            return;
        }
        EntityArmorStand stand = visualBackpackStands.get(uuid);
        if (stand == null || (stand.isClosed()) || !stand.getLevel().equals(pLoc.getLevel())) {
            if (stand != null) {
                if (stand.getRiding() != null) {
                    stand.getRiding().dismountEntity(stand);
                }
                Pnx.remove(stand);
            }
            Item backpackModelItem = createVisualBackpackModelItem(getBackpackLevel(uuid));
            Location spawnLoc = Pnx.copy(pLoc);
            Entity spawned = Pnx.spawn(spawnLoc, "armor_stand");
            if (!(spawned instanceof EntityArmorStand created)) {
                if (spawned != null) {
                    spawned.close();
                }
                return;
            }
            stand = created;
            stand.setNameTag("");
            stand.setNameTagVisible(false);
            stand.setNameTagAlwaysVisible(false);
            stand.setImmobile(true);
            stand.setGravity(0.0f);
            Pnx.setInvisible(stand, true);
            PersistentDataContainer.ofEntity(stand).set(visualBackpackKey, PersistentDataType.BYTE, (byte) 1);
            PersistentDataContainer.ofEntity(stand).set(visualBackpackOwnerKey, PersistentDataType.STRING, uuid.toString());
            if (stand.getArmorInventory() != null) {
                stand.getArmorInventory().setHelmet(backpackModelItem);
            }
            stand.spawnToAll();
            player.mountEntity(stand);
            player.setNameTagAlwaysVisible(true);
            visualBackpackStands.put(uuid, stand);

            int lvl = getBackpackLevel(uuid);
            int cap = getBackpackCapacity(uuid);
            int carried = countCarriedMineItems(player);
            player.sendMessage(ColorUtil.color(
                    "&e┠ &63D-Рюкзак шахтёра &8(&eУр. " + lvl + " &7| &a" + carried + "&7/&a" + cap + " руды&8) &fнадет на спину!"
            ));
        } else if (stand.getRiding() != player) {
            player.mountEntity(stand);
            player.setNameTagAlwaysVisible(true);
        }
    }

    private static float wrapAngleDelta(float delta) {
        float d = delta % 360.0f;
        if (d >= 180.0f) d -= 360.0f;
        if (d < -180.0f) d += 360.0f;
        return d;
    }

    /**
     * Очищает все старые/забаганные стойки с черепашьим шлемом (3D-рюкзаком) во всех мирах,
     * которые остались после рестарта или отсоединились от игрока.
     */
    public void purgeOrphanedBackpackStands() {
        AncientMineManager mineMgr = plugin.getAncientMineManager();
        for (Level world : Bukkit.getWorlds()) {
            Entity[] entities = world.getEntities();
            if (entities == null) {
                continue;
            }
            for (Entity entity : entities) {
                if (!(entity instanceof EntityArmorStand stand)) {
                    continue;
                }
                boolean isBackpackStand = PersistentDataContainer.ofEntity(stand).has(visualBackpackKey, PersistentDataType.BYTE);
                if (!isBackpackStand) {
                    var armor = stand.getArmorInventory();
                    Item helmet = armor == null ? null : armor.getHelmet();
                    if (Pnx.idEq(helmet, "minecraft:turtle_helmet")) {
                        isBackpackStand = true;
                    }
                }
                if (!isBackpackStand) {
                    continue;
                }

                // Проверяем, принадлежит ли эта стойка активному игроку внутри зоны шахты
                boolean keep = false;
                for (Map.Entry<UUID, EntityArmorStand> entry : visualBackpackStands.entrySet()) {
                    if (entry.getValue() != null && entry.getValue().getUniqueId().equals(stand.getUniqueId())) {
                        Player owner = Bukkit.getPlayer(entry.getKey());
                        if (owner != null && owner.isOnline() && !owner.isAlive() == false
                                && mineMgr != null && mineMgr.isMineActive()
                                && mineMgr.isPlayerInsideMineZone(owner.getLocation())) {
                            keep = true;
                        }
                        break;
                    }
                }

                if (!keep) {
                    Pnx.remove(stand);
                }
            }
        }
    }

    public boolean isActiveMountedBackpackStand(EntityArmorStand stand) {
        if (stand == null || (stand.isClosed())) {
            return false;
        }
        for (EntityArmorStand active : visualBackpackStands.values()) {
            if (active != null && active.getUniqueId().equals(stand.getUniqueId())) {
                return true;
            }
        }
        return false;
    }

    public boolean isVisualBackpackEntity(Entity entity) {
        if (!(entity instanceof EntityArmorStand stand)) {
            return false;
        }
        if (PersistentDataContainer.ofEntity(stand).has(visualBackpackKey, PersistentDataType.BYTE)) {
            return true;
        }
        var armor = stand.getArmorInventory();
        Item helmet = armor == null ? null : armor.getHelmet();
        return Pnx.idEq(helmet, "minecraft:turtle_helmet");
    }

    private Item createVisualBackpackModelItem(int level) {
        Item item = Pnx.item("minecraft:turtle_helmet", 1);
        ItemMeta meta = ItemMeta.of(item);
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color("&6Рюкзак Шахтёра &7(Ур. " + level + ")"));
            meta.setCustomModelData(7100 + level);
            meta.apply();
        }
        return item;
    }

    public void refreshVisualBackpackModel(Player player) {
        if (player == null) {
            return;
        }
        EntityArmorStand stand = visualBackpackStands.get(player.getUniqueId());
        if (stand != null && (!stand.isClosed())) {
            if (stand.getArmorInventory() != null) {
                stand.getArmorInventory().setHelmet(createVisualBackpackModelItem(getBackpackLevel(player.getUniqueId())));
            }
        }
    }

    public void removeVisualBackpack(Player player) {
        if (player == null) {
            return;
        }
        lastSyncedYaw.remove(player.getUniqueId());
        moveSyncCooldown.remove(player.getUniqueId());
        EntityArmorStand stand = visualBackpackStands.remove(player.getUniqueId());
        if (stand != null) {
            player.dismountEntity(stand);
            if ((!stand.isClosed())) {
                Pnx.remove(stand);
            }
        }
    }

    public void clearAllVisualBackpacks() {
        despawnAllVisualBackpacks(true);
    }

    public void shutdownVisualBackpacks() {
        if (backpackSyncTask != null) {
            backpackSyncTask.cancel();
            backpackSyncTask = null;
        }
        despawnAllVisualBackpacks(true);
    }

    private void despawnAllVisualBackpacks(boolean purgeOrphans) {
        for (Map.Entry<UUID, EntityArmorStand> entry : visualBackpackStands.entrySet()) {
            EntityArmorStand stand = entry.getValue();
            Player owner = Bukkit.getPlayer(entry.getKey());
            if (stand != null && (!stand.isClosed())) {
                if (owner != null) {
                    try {
                        owner.dismountEntity(stand);
                    } catch (Throwable ignored) {
                    }
                }
                Pnx.remove(stand);
            }
        }
        visualBackpackStands.clear();
        lastSyncedYaw.clear();
        if (purgeOrphans) {
            purgeOrphanedBackpackStands();
        }
    }

    // =========================================================================
    // КАСТОМНЫЕ РУДЫ И ВМЕСТИМОСТЬ РЮКЗАКА
    // =========================================================================

    public Item createMineOreItem(MineOreType type, int amount) {
        Item item = Pnx.item(type.getDropMaterial(), Math.max(1, amount));
        ItemMeta meta = ItemMeta.of(item);
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(type.getDisplayName()));
            List<String> lore = new ArrayList<>();
            lore.add(ColorUtil.color("&8Ресурс ивента «Шахта Древних»"));
            lore.add("");
            lore.add(ColorUtil.color("&e┠ &fПереплавьте у &6Древнего Кузнеца &fна &e0 ~ 0&f:"));
            lore.add(ColorUtil.color("&e┠ &a+" + type.getForgePoints() + " очков кузни &7(для прокачки рюкзака)"));
            lore.add(ColorUtil.color("&e┠ &e+" + type.getSmeltedAmount() + "x слитков/кристаллов"));
            lore.add("");
            lore.add(ColorUtil.color("&cВыпадает на пол при смерти! Пропадает вне шахты."));
            meta.setLore(lore);
            meta.addEnchant(Enchantment.getEnchantment("unbreaking"), 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
            PersistentDataContainer.ofEntity(meta).set(mineOreKey, PersistentDataType.STRING, type.getId());
            meta.apply();
        }
        return item;
    }

    public MineOreType getMineOreType(Item item) {
        if (item == null || Pnx.isAir(item) || !ItemMeta.has(item)) {
            return null;
        }
        ItemMeta meta = ItemMeta.of(item);
        if (meta == null) {
            return null;
        }
        String raw = PersistentDataContainer.ofEntity(meta).get(mineOreKey, PersistentDataType.STRING);
        return MineOreType.fromId(raw);
    }

    public boolean isMineOreItem(Item item) {
        return getMineOreType(item) != null;
    }

    /**
     * Проверяет, является ли предмет добытой в шахте рудой ИЛИ древней жеодой.
     */
    public boolean isMineOreOrGeode(Item item) {
        return isMineOreItem(item) || plugin.getBrushLootManager().isGeodeItem(item);
    }

    /**
     * Считает общее количество единиц руды и древних жеод, которые сейчас несёт игрок.
     */
    public int countCarriedMineItems(Player player) {
        if (player == null) {
            return 0;
        }
        int total = 0;
        Map<Integer, Item> carried = player.getInventory().getContents();
        if (carried != null) {
            for (Item item : carried.values()) {
                if (isMineOreOrGeode(item)) {
                    total += item.getCount();
                }
            }
        }
        Item cursor = Pnx.cursorItem(player);
        if (isMineOreOrGeode(cursor)) {
            total += cursor.getCount();
        }
        return total;
    }

    /**
     * Удаляет все непереплавленные руды и жеоды из инвентаря игрока (при выходе из зоны шахты).
     */
    public boolean removeAllMineOresAndGeodes(Player player) {
        if (player == null) {
            return false;
        }
        boolean removed = false;
        Map<Integer, Item> contents = player.getInventory().getContents();
        if (contents != null) {
            for (Map.Entry<Integer, Item> entry : contents.entrySet()) {
                if (isMineOreOrGeode(entry.getValue())) {
                    player.getInventory().clear(entry.getKey(), true);
                    removed = true;
                }
            }
        }
        if (isMineOreOrGeode(player.getInventory().getItemInOffhand())) {
            player.getInventory().setItemInOffhand(Item.AIR);
            removed = true;
        }
        if (isMineOreOrGeode(Pnx.cursorItem(player))) {
            Pnx.clearCursor(player);
            removed = true;
        }
        return removed;
    }

    /**
     * Выбрасывает все руды и жеоды игрока НА ПОЛ при его смерти (даже если на сервере включён keepInventory!).
     */
    public void dropAllMineItemsOnDeath(Player player, List<Item> drops) {
        if (player == null) {
            return;
        }
        Location deathLoc = player.getLocation();
        Level world = deathLoc.getLevel();
        if (world == null) {
            return;
        }

        // 1. Если сервер положил их в event.getDrops(), оставляем их в дропах (они упадут на пол сами)
        boolean dropsManagedByInventory = false;
        if (drops != null && !drops.isEmpty()) {
            for (Item d : drops) {
                if (isMineOreOrGeode(d)) {
                    dropsManagedByInventory = true;
                    break;
                }
            }
        }

        // 2. Если keepInventory=true (или дропы пустые), вручную вынимаем из инвентаря и кидаем на пол!
        if (!dropsManagedByInventory) {
            Map<Integer, Item> contents = player.getInventory().getContents();
            if (contents != null) {
                for (Map.Entry<Integer, Item> entry : contents.entrySet()) {
                    Item item = entry.getValue();
                    if (isMineOreOrGeode(item)) {
                        Item clone = item.clone();
                        player.getInventory().clear(entry.getKey(), true);
                        Pnx.drop(deathLoc, clone);
                    }
                }
            }
            Item off = player.getInventory().getItemInOffhand();
            if (isMineOreOrGeode(off)) {
                Item clone = off.clone();
                player.getInventory().setItemInOffhand(Item.AIR);
                Pnx.drop(deathLoc, clone);
            }
        }
    }

    /**
     * Проверяет, помещается ли предмет с пола в рюкзак игрока.
     */
    public boolean canPickupMineItem(Player player, Item stackToPickup) {
        int level = getBackpackLevel(player.getUniqueId());
        int maxCap = getBackpackCapacity(player.getUniqueId());
        int current = countCarriedMineItems(player);
        if (current + stackToPickup.getCount() > maxCap) {
            long now = System.currentTimeMillis();
            long lastWarn = fullBackpackWarnCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - lastWarn >= 2000L) {
                fullBackpackWarnCooldown.put(player.getUniqueId(), now);
                Pnx.actionBar(player, ColorUtil.color("&cРюкзак шахтёра переполнен!"));
                Pnx.play(player.getLocation(), Sound.NOTE_BASS);
            }
            return false;
        }
        return true;
    }

    public void notifyMineItemPickedUp(Player player, int addedAmount) {
        Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            int current = countCarriedMineItems(player);
            int maxCap = getBackpackCapacity(player.getUniqueId());
            int level = getBackpackLevel(player.getUniqueId());
            Pnx.actionBar(player, ColorUtil.color("&aРюкзак: " + current + "/" + maxCap));
        }, 1L);
    }

    // =========================================================================
    // УРОВНИ, ПРОКАЧКА И ГЕТТЕРЫ
    // =========================================================================

    public int getBackpackLevel(UUID uuid) {
        return playerLevels.getOrDefault(uuid, 1);
    }

    public int getBackpackCapacity(UUID uuid) {
        int lvl = Math.max(1, Math.min(MAX_BACKPACK_LEVEL, getBackpackLevel(uuid)));
        return LEVEL_CAPACITIES[lvl];
    }

    public int getGeodeBonusPercent(UUID uuid) {
        int lvl = Math.max(1, Math.min(MAX_BACKPACK_LEVEL, getBackpackLevel(uuid)));
        return LEVEL_GEODE_BONUS_PCT[lvl];
    }

    public String getBackpackLevelTitle(int level) {
        int lvl = Math.max(1, Math.min(MAX_BACKPACK_LEVEL, level));
        return LEVEL_NAMES[lvl];
    }

    public int getForgePoints(UUID uuid) {
        return playerForgePoints.getOrDefault(uuid, 0);
    }

    public void addForgePoints(UUID uuid, int delta) {
        int current = getForgePoints(uuid);
        playerForgePoints.put(uuid, Math.max(0, current + delta));
    }

    public int getTotalMined(UUID uuid) {
        return playerTotalMined.getOrDefault(uuid, 0);
    }

    public void incrementTotalMined(UUID uuid, int delta) {
        playerTotalMined.put(uuid, getTotalMined(uuid) + Math.max(1, delta));
    }

    // =========================================================================
    // GUI-МЕНЮ КУЗНИЦЫ ДРЕВНИХ И ПРОКАЧКИ РЮКЗАКА
    // =========================================================================

    public static final class ForgeMenuHolder {
    }

    public void openForgeAndBackpackMenu(Player player) {
        openForgeAndBackpackMenuForm(player);
        try {
            player.sendMessage(ColorUtil.color("&e┠ &fКузница: выберите действие на форме."));
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("unused")
    private void openForgeAndBackpackMenuForm(Player player) {
        UUID uuid = player.getUniqueId();
        int level = getBackpackLevel(uuid);
        int cap = getBackpackCapacity(uuid);
        int carried = countCarriedMineItems(player);
        int points = getForgePoints(uuid);
        int mined = getTotalMined(uuid);
        ru.geyserevent.pnx.PnxForms.menu(player, "&8Кузница Древних и Рюкзак",
                "&fРюкзак ур. " + level + "  &7вместимость " + carried + "/" + cap
                        + "\n&fОчки кузни: &6" + points + "  &7вскопано " + mined,
                java.util.List.of(
                        ru.geyserevent.pnx.PnxForms.btn("&6Переплавить всю руду", () -> {
                            smeltAllPlayerOres(player);
                            openForgeAndBackpackMenu(player);
                        }),
                        ru.geyserevent.pnx.PnxForms.btn("&dРасколоть Древние Жеоды", () -> {
                            crackAllPlayerGeodes(player);
                            openForgeAndBackpackMenu(player);
                        }),
                        ru.geyserevent.pnx.PnxForms.btn("&eПрокачать рюкзак", () -> {
                            upgradePlayerBackpack(player);
                            openForgeAndBackpackMenu(player);
                        })
                ));
    }

    public void openForgeAndBackpackMenuChest(Player player) {
        UUID uuid = player.getUniqueId();
        int level = getBackpackLevel(uuid);
        int cap = getBackpackCapacity(uuid);
        int carried = countCarriedMineItems(player);
        int points = getForgePoints(uuid);
        int mined = getTotalMined(uuid);

        FakeInventory inv = Pnx.menu(ColorUtil.color("&8Кузница Древних и Рюкзак"), 27, (clicker, slot, incoming) -> {
            if (slot == 11) {
                smeltAllPlayerOres(clicker);
                openForgeAndBackpackMenu(clicker);
            } else if (slot == 13) {
                crackAllPlayerGeodes(clicker);
                openForgeAndBackpackMenu(clicker);
            } else if (slot == 15) {
                upgradePlayerBackpack(clicker);
                openForgeAndBackpackMenu(clicker);
            }
        });

        Item filler = Pnx.button("minecraft:black_stained_glass_pane", " ", List.of());
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, filler);
        }

        inv.setItem(11, Pnx.button("minecraft:blast_furnace", "&#FFB81C&lПереплавить всю руду из рюкзака", List.of(
                "&8Кузнечный горн Древних",
                "",
                "&e┠ &fСейчас в рюкзаке: &a" + carried + " &7/ &a" + cap + " ед.",
                "&e┠ &fВаши очки кузни: &6" + points + " очк.",
                "",
                "&6При переплавке вы получите:",
                "&e┠ &fВанильные слитки, алмазы, изумруды и незеритовый лом",
                "&e┠ &6+Очки кузни &fдля прокачки вместимости рюкзака",
                "",
                "&#34D711» Нажмите, чтобы переплавить всю руду!"
        )));

        inv.setItem(13, Pnx.button("minecraft:amethyst_cluster", "&d&lРасколоть Древние Жеоды", List.of(
                "&8Наковальня Древнего Кузнеца",
                "",
                "&e┠ &fРаскалывает все жеоды из вашего рюкзака",
                "&e┠ &fи выдаёт редкие награды из таблицы лута!",
                "&e┠ &fБонус от вашего рюкзака: &a+" + getGeodeBonusPercent(uuid) + "% к удаче",
                "",
                "&#34D711» Нажмите, чтобы расколоть все жеоды!"
        )));

        List<String> packLore = new ArrayList<>();
        packLore.add(getBackpackLevelTitle(level));
        packLore.add("");
        packLore.add("&e┠ &fТекущая вместимость: &a" + cap + " руды/жеод");
        packLore.add("&e┠ &fБонус удачи жеод: &a+" + getGeodeBonusPercent(uuid) + "%");
        packLore.add("&e┠ &fВсего вскопано в шахте: &e" + mined + " блоков");
        packLore.add("&e┠ &fОчки кузни: &6" + points + " очк.");
        packLore.add("");
        if (level < MAX_BACKPACK_LEVEL) {
            int nextLvl = level + 1;
            packLore.add("&6Следующий уровень (" + nextLvl + "):");
            packLore.add("&e┠ &fНовая вместимость: &a" + cap + " &7-> &a&l" + LEVEL_CAPACITIES[nextLvl] + " руды");
            packLore.add("&e┠ &fБонус удачи жеод: &a+" + LEVEL_GEODE_BONUS_PCT[nextLvl] + "%");
            packLore.add("&e┠ &fСтоимость прокачки: &6" + LEVEL_UPGRADE_COSTS[nextLvl] + " очков кузни");
            packLore.add("");
            if (points >= LEVEL_UPGRADE_COSTS[nextLvl]) {
                packLore.add("&#34D711» Нажмите, чтобы прокачать рюкзак до Ур. " + nextLvl + "!");
            } else {
                packLore.add("&c» Не хватает ещё " + (LEVEL_UPGRADE_COSTS[nextLvl] - points) + " очков кузни!");
            }
        } else {
            packLore.add("&#FFB81C&l» Ваш рюкзак прокачан до МАКСИМАЛЬНОГО уровня!");
        }
        inv.setItem(15, Pnx.button("minecraft:turtle_helmet",
                "&6&l3D-Рюкзак Шахтёра &8[&eУровень " + level + "/" + MAX_BACKPACK_LEVEL + "&8]", packLore));
        Pnx.open(player, inv);
    }

    public boolean handleForgeMenuClick(Object ignored) {
        return false;
    }

    public boolean handleForgeMenuDrag(Object ignored) {
        return true;
    }

    /**
     * Переплавляет все кастомные руды из рюкзака игрока в слитки + очки кузни (без выдачи осколков).
     */
    public void smeltAllPlayerOres(Player player) {
        int totalOres = 0;
        int totalPoints = 0;

        Map<Integer, Item> contents = player.getInventory().getContents();
        if (contents != null) {
            for (Map.Entry<Integer, Item> entry : new ArrayList<>(contents.entrySet())) {
                Item stack = entry.getValue();
                MineOreType oreType = getMineOreType(stack);
                if (oreType == null) {
                    continue;
                }
                int amt = stack.getCount();
                player.getInventory().clear(entry.getKey(), true);

                totalOres += amt;
                totalPoints += oreType.getForgePoints() * amt;

                Item reward = Pnx.item(oreType.getSmeltedMaterial(), oreType.getSmeltedAmount() * amt);
                Item[] leftovers = player.getInventory().addItem(reward);
                if (leftovers != null) {
                    for (Item left : leftovers) {
                        Pnx.drop(player.getLocation(), left);
                    }
                }
            }
        }

        if (totalOres <= 0) {
            player.sendMessage(ColorUtil.color("&e┠ &cВ вашем рюкзаке нет непереплавленной руды! Вскопайте руду в карьере."));
            Pnx.play(player.getLocation(), Sound.NOTE_BASS);
            return;
        }

        UUID uuid = player.getUniqueId();
        addForgePoints(uuid, totalPoints);
        saveData();

        Pnx.play(player.getLocation(), Sound.BLOCK_BLASTFURNACE_FIRE_CRACKLE);
        Pnx.play(player.getLocation(), Sound.RANDOM_ORB);
        player.sendMessage(ColorUtil.color(
                "&e┠ &6Древний Кузнец &8» &fПереплавлено &a" + totalOres + " шт. руды&f! Получено: &6+"
                        + totalPoints + " очков кузни&f!"
        ));
    }

    /**
     * Раскалывает все древние жеоды из инвентаря игрока с учётом бонуса удачи от уровня рюкзака.
     */
    public void crackAllPlayerGeodes(Player player) {
        int cracked = 0;
        UUID uuid = player.getUniqueId();
        int bonusPct = getGeodeBonusPercent(uuid);

        Map<Integer, Item> contents = player.getInventory().getContents();
        if (contents != null) {
            for (Map.Entry<Integer, Item> entry : new ArrayList<>(contents.entrySet())) {
                Item stack = entry.getValue();
                if (!plugin.getBrushLootManager().isGeodeItem(stack)) {
                    continue;
                }
                BrushTier tier = plugin.getBrushLootManager().getBrushTier(stack);
                if (tier == null) {
                    continue;
                }
                int amt = stack.getCount();
                player.getInventory().clear(entry.getKey(), true);

                for (int c = 0; c < amt; c++) {
                    cracked++;
                    addForgePoints(uuid, switch (tier) {
                        case COMMON -> 10;
                        case EPIC -> 20;
                        case LEGENDARY -> 35;
                    });
                    Item reward = plugin.getBrushLootManager().rollLootForMine(tier);
                    if (reward != null && !Pnx.idEq(reward, "minecraft:air")) {
                        Item[] left = player.getInventory().addItem(reward);
                        if (left != null) {
                            for (Item l : left) {
                                Pnx.drop(player.getLocation(), l);
                            }
                        }
                    }
                    if (bonusPct > 0 && java.util.concurrent.ThreadLocalRandom.current().nextInt(100) < bonusPct) {
                        Item extra = plugin.getBrushLootManager().rollLootForMine(tier);
                        if (extra != null && !Pnx.idEq(extra, "minecraft:air")) {
                            Item[] left = player.getInventory().addItem(extra);
                            if (left != null) {
                                for (Item l : left) {
                                    Pnx.drop(player.getLocation(), l);
                                }
                            }
                        }
                    }
                }
            }
        }

        if (cracked <= 0) {
            player.sendMessage(ColorUtil.color("&e┠ &cВ вашем рюкзаке нет Древних жеод! Ищите светящиеся аметисты и кристаллы в шахте."));
            Pnx.play(player.getLocation(), Sound.NOTE_BASS);
            return;
        }

        saveData();
        Pnx.play(player.getLocation(), Sound.RANDOM_ANVIL_USE);
        Pnx.play(player.getLocation(), Sound.BREAK_AMETHYST_CLUSTER);
        player.sendMessage(ColorUtil.color(
                "&e┠ &6Древний Кузнец &8» &fРасколото &d" + cracked + " древних жеод&f! Награды выданы в инвентарь."
        ));
    }

    /**
     * Повышает уровень рюкзака игрока за Очки Кузни.
     */
    public void upgradePlayerBackpack(Player player) {
        UUID uuid = player.getUniqueId();
        int level = getBackpackLevel(uuid);
        if (level >= MAX_BACKPACK_LEVEL) {
            player.sendMessage(ColorUtil.color("&e┠ &6Ваш 3D-Рюкзак Шахтёра уже прокачан до максимального 6-го уровня!"));
            Pnx.play(player.getLocation(), Sound.MOB_VILLAGER_YES);
            return;
        }

        int nextLvl = level + 1;
        int cost = LEVEL_UPGRADE_COSTS[nextLvl];
        int points = getForgePoints(uuid);
        if (points < cost) {
            player.sendMessage(ColorUtil.color(
                    "&e┠ &cНедостаточно очков кузни для прокачки! Нужно: &6" + cost + "&c, у вас: &e" + points + " &7(переплавляйте руду у Кузнеца)."
            ));
            Pnx.play(player.getLocation(), Sound.NOTE_BASS);
            return;
        }

        playerForgePoints.put(uuid, points - cost);
        playerLevels.put(uuid, nextLvl);
        saveData();
        refreshVisualBackpackModel(player);

        int newCap = getBackpackCapacity(uuid);
        Pnx.play(player.getLocation(), Sound.RANDOM_TOAST);
        Pnx.play(player.getLocation(), Sound.SMITHING_TABLE_USE);
        player.sendMessage(ColorUtil.color(
                "&e┠ &#34D711&lПРОКАЧКА РЮКЗАКА! &fВаш рюкзак улучшен до &eУровня " + nextLvl
                        + " &8(" + getBackpackLevelTitle(nextLvl) + "&8)&f! Вместимость: &a&l" + newCap + " руды&f!"
        ));
    }
}
