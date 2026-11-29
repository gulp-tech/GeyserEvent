package ru.geyserevent.excavation;

import ru.geyserevent.shim.*;
import org.powernukkitx.utils.Config;
import org.powernukkitx.item.Item;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.Server;
import org.powernukkitx.level.Sound;
import org.powernukkitx.item.enchantment.Enchantment;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.Player;
import org.powernukkitx.inventory.HumanInventory;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.util.ColorUtil;
import ru.geyserevent.util.VanillaEventLoot;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Менеджер предметов и независимых таблиц лута для трёх ивентов:
 * 1) Кисточки «Пляжных Раскопок» (excavation.brushes.<tier>)
 * 2) Реагенты «Котла Алхимика» (cauldron.reagents.<tier>)
 * 3) Древние жеоды постоянного ивента «Шахта Древних» (mine.geodes.<tier>)
 * Полностью настраивается через GUI-меню (/rift menu, /cauldronmenu, /minemenu), команды и config.yml.
 */
public class BrushLootManager {

    public enum LootCategory {
        EXCAVATION("excavation.brushes."),
        CAULDRON("cauldron.reagents."),
        MINE("mine.geodes."),
        FISHING("fishing.rods.");

        private final String configPrefix;

        LootCategory(String configPrefix) {
            this.configPrefix = configPrefix;
        }

        public String getConfigPrefix() {
            return configPrefix;
        }
    }

    public record BrushLootEntry(Item item, double chance) {
    }

    private final GeyserEventPlugin plugin;
    private final NamespacedKey tierKey;
    private final NamespacedKey usesKey;
    private final NamespacedKey reagentKey;
    private final NamespacedKey geodeKey;
    private final NamespacedKey fishingKey;
    private final NamespacedKey fishingUsesKey;

    // 1. Таблицы лута и шансов для «Пляжных Раскопок» (Кисточки)
    private final Map<BrushTier, List<BrushLootEntry>> lootByTier = new EnumMap<>(BrushTier.class);
    private final Map<BrushTier, Double> brushWeights = new EnumMap<>(BrushTier.class);
    private final Map<BrushTier, Integer> brushUses = new EnumMap<>(BrushTier.class);

    // 2. Отдельные таблицы лута и шансов для «Котла Алхимика» (Реагенты)
    private final Map<BrushTier, List<BrushLootEntry>> cauldronLootByTier = new EnumMap<>(BrushTier.class);
    private final Map<BrushTier, Double> reagentWeights = new EnumMap<>(BrushTier.class);

    // 3. Отдельные таблицы лута и шансов для постоянного ивента «Шахта Древних» (Древние жеоды)
    private final Map<BrushTier, List<BrushLootEntry>> mineLootByTier = new EnumMap<>(BrushTier.class);
    private final Map<BrushTier, Double> geodeWeights = new EnumMap<>(BrushTier.class);
    private final Map<BrushTier, List<BrushLootEntry>> fishingLootByTier = new EnumMap<>(BrushTier.class);
    private final Map<BrushTier, Double> fishingWeights = new EnumMap<>(BrushTier.class);
    private final Map<BrushTier, Integer> fishingUses = new EnumMap<>(BrushTier.class);

    public BrushLootManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        this.tierKey = new NamespacedKey(plugin, "brush_tier");
        this.usesKey = new NamespacedKey(plugin, "brush_uses");
        this.reagentKey = new NamespacedKey(plugin, "alchemist_reagent");
        this.geodeKey = new NamespacedKey(plugin, "ancient_geode");
        this.fishingKey = new NamespacedKey(plugin, "fishing_rod");
        this.fishingUsesKey = new NamespacedKey(plugin, "fishing_uses");
        reload();
    }

    public final void reload() {
        Config cfg = plugin.getConfig();
        lootByTier.clear();
        cauldronLootByTier.clear();
        mineLootByTier.clear();
        fishingLootByTier.clear();

        // Авто-обновление старых шансов (65/25/10 -> 35/40/25)
        double cChance = cfg.getDouble("excavation.brushes.common.chance", 35.0);
        double eChance = cfg.getDouble("excavation.brushes.epic.chance", 40.0);
        double lChance = cfg.getDouble("excavation.brushes.legendary.chance", 25.0);
        if (Math.abs(cChance - 65.0) < 0.01 && Math.abs(eChance - 25.0) < 0.01 && Math.abs(lChance - 10.0) < 0.01) {
            cfg.set("excavation.brushes.common.chance", 35.0);
            cfg.set("excavation.brushes.epic.chance", 40.0);
            cfg.set("excavation.brushes.legendary.chance", 25.0);
            plugin.saveConfig();
        }

        for (BrushTier tier : BrushTier.values()) {
            double defaultWeight = switch (tier) {
                case COMMON -> 35.0;
                case EPIC -> 40.0;
                case LEGENDARY -> 25.0;
            };

            // 1. Загрузка лута Кисточек («Пляжные Раскопки»)
            String brushBasePath = "excavation.brushes." + tier.getConfigKey();
            brushWeights.put(tier, Math.max(1.0, cfg.getDouble(brushBasePath + ".chance", defaultWeight)));
            brushUses.put(tier, Math.max(1, cfg.getInt(brushBasePath + ".uses", tier.getDefaultUses())));

            List<BrushLootEntry> brushEntries = loadLootListFromConfig(cfg, brushBasePath + ".loot");
            if (fillOrMergeBrush(brushEntries, getDefaultExcavationLoot(tier))) {
                saveTierLootToConfig(tier, brushEntries, LootCategory.EXCAVATION);
            }
            lootByTier.put(tier, brushEntries);

            // 2. Загрузка отдельного лута Реагентов («Котёл Алхимика»)
            String reagentBasePath = "cauldron.reagents." + tier.getConfigKey();
            reagentWeights.put(tier, Math.max(1.0, cfg.getDouble(reagentBasePath + ".chance", defaultWeight)));

            List<BrushLootEntry> cauldronEntries = loadLootListFromConfig(cfg, reagentBasePath + ".loot");
            if (fillOrMergeBrush(cauldronEntries, getDefaultLootForTier(tier))) {
                saveTierLootToConfig(tier, cauldronEntries, LootCategory.CAULDRON);
            }
            cauldronLootByTier.put(tier, cauldronEntries);

            // 3. Загрузка отдельного лута Древних Жеод («Шахта Древних»)
            String geodeBasePath = "mine.geodes." + tier.getConfigKey();
            geodeWeights.put(tier, Math.max(1.0, cfg.getDouble(geodeBasePath + ".chance", defaultWeight)));

            List<BrushLootEntry> mineEntries = loadLootListFromConfig(cfg, geodeBasePath + ".loot");
            if (fillOrMergeBrush(mineEntries, getDefaultLootForTier(tier))) {
                saveTierLootToConfig(tier, mineEntries, LootCategory.MINE);
            }
            mineLootByTier.put(tier, mineEntries);

            String fishingBasePath = "fishing.rods." + tier.getConfigKey();
            fishingWeights.put(tier, Math.max(1.0, cfg.getDouble(fishingBasePath + ".chance", defaultWeight)));
            fishingUses.put(tier, Math.max(1, cfg.getInt(fishingBasePath + ".uses", tier.getDefaultUses() + 2)));
            List<BrushLootEntry> fishingEntries = loadLootListFromConfig(cfg, fishingBasePath + ".loot");
            if (fillOrMergeBrush(fishingEntries, getDefaultFishingLootForTier(tier))) {
                saveTierLootToConfig(tier, fishingEntries, LootCategory.FISHING);
            }
            fishingLootByTier.put(tier, fishingEntries);
        }
    }

    private List<BrushLootEntry> loadLootListFromConfig(Config cfg, String path) {
        List<BrushLootEntry> entries = new ArrayList<>();
        List<Map<?, ?>> rawList = cfg.getMapList(path);
        for (Map<?, ?> map : rawList) {
            double chance = toDouble(map.get("chance"), 25.0);
            Item stack = ru.geyserevent.pnx.Items.fromConfig(map);
            if (Pnx.isAir(stack)) {
                continue;
            }
            Object nameObj = map.get("name");
            Object loreObj = map.get("lore");
            List<String> lore = new ArrayList<>();
            if (loreObj instanceof List<?> loreList) {
                for (Object line : loreList) {
                    lore.add(ColorUtil.color(String.valueOf(line)));
                }
            }
            String name = nameObj != null ? ColorUtil.color(String.valueOf(nameObj)) : null;
            ru.geyserevent.util.LootStacks.apply(stack, name, lore, ru.geyserevent.util.LootStacks.readEnchants(map.get("enchants")));
            if (!Pnx.isAir(stack)) {
                entries.add(new BrushLootEntry(stack, chance));
            }
        }
        return entries;
    }

    private List<BrushLootEntry> getDefaultLootForTier(BrushTier tier) {
        List<BrushLootEntry> list = new ArrayList<>();
        for (VanillaEventLoot.Entry entry : VanillaEventLoot.threeTier(tier.getConfigKey())) {
            list.add(new BrushLootEntry(entry.item().clone(), entry.chance()));
        }
        return list;
    }

    private List<BrushLootEntry> getDefaultExcavationLoot(BrushTier tier) {
        List<BrushLootEntry> list = new ArrayList<>();
        switch (tier) {
            case COMMON -> {
                addStack(list, "GOLD_NUGGET", 16, 75.0);
                addStack(list, "IRON_NUGGET", 20, 75.0);
                addStack(list, "PRISMARINE_SHARD", 10, 60.0);
                addStack(list, "PRISMARINE_CRYSTALS", 8, 50.0);
                addStack(list, "GOLD_INGOT", 6, 55.0);
                addStack(list, "IRON_INGOT", 8, 55.0);
                addStack(list, "COPPER_INGOT", 10, 50.0);
                addStack(list, "EMERALD", 4, 40.0);
                addStack(list, "NAUTILUS_SHELL", 1, 20.0);
                addStack(list, "INK_SAC", 12, 45.0);
                addStack(list, "KELP", 16, 40.0);
                addStack(list, "TROPICAL_FISH", 8, 35.0);
                addStack(list, "EXPERIENCE_BOTTLE", 10, 45.0);
                addStack(list, "GOLDEN_APPLE", 1, 18.0);
            }
            case EPIC -> {
                addStack(list, "DIAMOND", 5, 55.0);
                addStack(list, "HEART_OF_THE_SEA", 1, 25.0);
                addStack(list, "TURTLE_SCUTE", 3, 32.0);
                addStack(list, "SCUTE", 3, 32.0);
                addStack(list, "GOLDEN_APPLE", 3, 40.0);
                addStack(list, "GOLD_BLOCK", 2, 30.0);
                addStack(list, "EMERALD_BLOCK", 1, 22.0);
                addStack(list, "TRIDENT", 1, 10.0);
                addGear(list, "DIAMOND_SWORD", 14.0, "sharpness", 4, "unbreaking", 3, "looting", 2);
                addGear(list, "DIAMOND_HELMET", 12.0, "protection", 4, "unbreaking", 3, "respiration", 2);
                addGear(list, "DIAMOND_CHESTPLATE", 12.0, "protection", 4, "unbreaking", 3);
                addGear(list, "DIAMOND_LEGGINGS", 12.0, "protection", 4, "unbreaking", 3);
                addGear(list, "DIAMOND_BOOTS", 12.0, "protection", 4, "unbreaking", 3, "feather_falling", 4, "depth_strider", 2);
                addGear(list, "BOW", 16.0, "power", 4, "unbreaking", 3, "punch", 1);
                addStack(list, "EXPERIENCE_BOTTLE", 20, 40.0);
                addStack(list, "TOTEM_OF_UNDYING", 1, 12.0);
            }
            case LEGENDARY -> {
                addStack(list, "NETHERITE_INGOT", 1, 22.0);
                addStack(list, "CONDUIT", 1, 18.0);
                addStack(list, "ENCHANTED_GOLDEN_APPLE", 1, 14.0);
                addStack(list, "TOTEM_OF_UNDYING", 1, 28.0);
                addGear(list, "TRIDENT", 16.0, "loyalty", 3, "impaling", 5, "unbreaking", 3, "mending", 1);
                addStack(list, "HEART_OF_THE_SEA", 1, 30.0);
                addStack(list, "NETHERITE_UPGRADE_SMITHING_TEMPLATE", 1, 20.0);
                addGear(list, "NETHERITE_HELMET", 10.0, "protection", 4, "unbreaking", 3, "mending", 1);
                addGear(list, "NETHERITE_CHESTPLATE", 10.0, "protection", 4, "unbreaking", 3, "mending", 1);
                addGear(list, "NETHERITE_LEGGINGS", 10.0, "protection", 4, "unbreaking", 3, "mending", 1);
                addGear(list, "NETHERITE_BOOTS", 10.0, "protection", 4, "unbreaking", 3, "mending", 1, "feather_falling", 4);
                addGear(list, "NETHERITE_SWORD", 10.0, "sharpness", 5, "unbreaking", 3, "mending", 1, "looting", 3, "fire_aspect", 2);
                addGear(list, "DIAMOND_HELMET", 16.0, "protection", 4, "unbreaking", 3, "mending", 1);
                addGear(list, "DIAMOND_CHESTPLATE", 16.0, "protection", 4, "unbreaking", 3, "mending", 1);
                addGear(list, "DIAMOND_LEGGINGS", 16.0, "protection", 4, "unbreaking", 3, "mending", 1);
                addGear(list, "DIAMOND_BOOTS", 16.0, "protection", 4, "unbreaking", 3, "mending", 1, "feather_falling", 4);
                addGear(list, "DIAMOND_SWORD", 16.0, "sharpness", 5, "unbreaking", 3, "mending", 1, "looting", 3, "fire_aspect", 2);
            }
        }
        return list;
    }

    private void addStack(List<BrushLootEntry> list, String material, int amount, double chance) {
        String mat = Materials.match(material);
        if (mat == null || Pnx.isAir(mat)) {
            return;
        }
        Item created = Pnx.item(mat, Math.max(1, amount));
        if (Pnx.isAir(created)) {
            return;
        }
        String sign = VanillaEventLoot.signature(created);
        for (BrushLootEntry existing : list) {
            if (sign.equals(VanillaEventLoot.signature(existing.item()))) {
                return;
            }
        }
        list.add(new BrushLootEntry(created, chance));
    }

    private void addGear(List<BrushLootEntry> list, String material, double chance, Object... enchPairs) {
        String mat = Materials.match(material);
        if (mat == null || Pnx.isAir(mat)) {
            return;
        }
        java.util.Map<String, Integer> enchants = new LinkedHashMap<>();
        for (int i = 0; i + 1 < enchPairs.length; i += 2) {
            if (enchPairs[i] instanceof String key && enchPairs[i + 1] instanceof Integer level) {
                enchants.put(key, level);
            }
        }
        Item stack = ru.geyserevent.util.LootStacks.build(mat, 1, null, List.of(), enchants);
        list.add(new BrushLootEntry(stack, chance));
    }

    private boolean fillOrMergeBrush(List<BrushLootEntry> current, List<BrushLootEntry> defaults) {
        boolean stripped = current.removeIf(entry ->
                entry.item() == null || Pnx.isAir(entry.item())
                        || VanillaEventLoot.isStarterJunk(entry.item().getId()));
        if (current.isEmpty()) {
            current.addAll(defaults);
            return true;
        }
        Set<String> have = new HashSet<>();
        for (BrushLootEntry entry : current) {
            String sign = VanillaEventLoot.signature(entry.item());
            if (!sign.isEmpty()) {
                have.add(sign);
            }
        }
        boolean changed = stripped;
        for (BrushLootEntry extra : defaults) {
            if (current.size() >= VanillaEventLoot.MAX_SLOTS) {
                break;
            }
            String sign = VanillaEventLoot.signature(extra.item());
            if (sign.isEmpty() || have.contains(sign)) {
                continue;
            }
            current.add(new BrushLootEntry(extra.item().clone(), extra.chance()));
            have.add(sign);
            changed = true;
        }
        return changed;
    }

    public BrushTier rollRandomBrushTier() {
        return rollRandomTierFromMap(brushWeights);
    }

    public BrushTier rollRandomReagentTier() {
        return rollRandomTierFromMap(reagentWeights);
    }

    public BrushTier rollRandomGeodeTier() {
        return rollRandomTierFromMap(geodeWeights);
    }

    private BrushTier rollRandomTierFromMap(Map<BrushTier, Double> weights) {
        double wCommon = weights.getOrDefault(BrushTier.COMMON, 35.0);
        double wEpic = weights.getOrDefault(BrushTier.EPIC, 40.0);
        double wLeg = weights.getOrDefault(BrushTier.LEGENDARY, 25.0);
        double total = wCommon + wEpic + wLeg;

        double roll = ThreadLocalRandom.current().nextDouble(0.0, total);
        if (roll < wCommon) {
            return BrushTier.COMMON;
        } else if (roll < wCommon + wEpic) {
            return BrushTier.EPIC;
        } else {
            return BrushTier.LEGENDARY;
        }
    }

    private Map<BrushTier, List<BrushLootEntry>> getLootMap(LootCategory cat) {
        return switch (cat) {
            case EXCAVATION -> lootByTier;
            case CAULDRON -> cauldronLootByTier;
            case MINE -> mineLootByTier;
            case FISHING -> fishingLootByTier;
        };
    }

    private Map<BrushTier, Double> getWeightsMap(LootCategory cat) {
        return switch (cat) {
            case EXCAVATION -> brushWeights;
            case CAULDRON -> reagentWeights;
            case MINE -> geodeWeights;
            case FISHING -> fishingWeights;
        };
    }

    public double getBrushWeight(BrushTier tier) {
        return getTierWeight(tier, LootCategory.EXCAVATION);
    }

    public double getTierWeight(BrushTier tier, boolean cauldron) {
        return getTierWeight(tier, cauldron ? LootCategory.CAULDRON : LootCategory.EXCAVATION);
    }

    public double getTierWeight(BrushTier tier, LootCategory category) {
        return getWeightsMap(category).getOrDefault(tier, 35.0);
    }

    public void setBrushWeight(BrushTier tier, double weight) {
        setTierWeight(tier, weight, LootCategory.EXCAVATION);
    }

    public void setTierWeight(BrushTier tier, double weight, boolean cauldron) {
        setTierWeight(tier, weight, cauldron ? LootCategory.CAULDRON : LootCategory.EXCAVATION);
    }

    public void setTierWeight(BrushTier tier, double weight, LootCategory category) {
        double clamped = Math.max(1.0, Math.min(500.0, Math.round(weight * 10.0) / 10.0));
        getWeightsMap(category).put(tier, clamped);
        plugin.getConfig().set(category.getConfigPrefix() + tier.getConfigKey() + ".chance", clamped);
        plugin.saveConfig();
    }

    /**
     * Создаёт предмет кисточки указанной редкости для ивента «Пляжные Раскопки».
     */
    @SuppressWarnings("deprecation")
    public Item createBrushItem(BrushTier tier) {
        String mat = Materials.match("BRUSH");
        Item stack = Pnx.item(mat, 1);
        if (Pnx.isAir(stack)) {
            stack = Pnx.item("minecraft:feather", 1);
        }
        ItemMeta meta = ItemMeta.of(stack);
        if (meta != null) {
            int uses = brushUses.getOrDefault(tier, tier.getDefaultUses());
            String title = plugin.getConfig().getString(
                    "excavation.brushes." + tier.getConfigKey() + ".name",
                    tier.getItemTitle()
            );
            meta.setDisplayName(ColorUtil.color(title));

            List<String> lore = List.of(
                    ColorUtil.color("&7Редкость: " + tier.getItemTitle()),
                    ColorUtil.color("&7Зарядов раскопок: &e" + uses),
                    ColorUtil.color("&8Нажмите по песку на пляже")
            );
            meta.setLore(lore);

            if (tier == BrushTier.EPIC || tier == BrushTier.LEGENDARY) {
                Enchantment unb = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("unbreaking"));
                if (unb != null) {
                    meta.addEnchant(unb, 1, true);
                }
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }

            PersistentDataContainer pdc = PersistentDataContainer.ofEntity(meta);
            pdc.set(tierKey, PersistentDataType.STRING, tier.name());
            pdc.set(usesKey, PersistentDataType.INTEGER, uses);
            meta.apply();
        }
        return stack;
    }

    /**
     * Создаёт нестабильный Алхимический Реагент указанной редкости для ивента «Котёл Алхимика».
     */
    @SuppressWarnings("deprecation")
    public Item createReagentItem(BrushTier tier) {
        String mat = switch (tier) {
            case COMMON -> "minecraft:slime_ball";
            case EPIC -> "minecraft:amethyst_shard";
            case LEGENDARY -> "minecraft:blaze_powder";
        };
        String title = getReagentDisplayName(tier);

        Item stack = Pnx.item(mat, 1);
        ItemMeta meta = ItemMeta.of(stack);
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(title));
            List<String> lore = List.of(
                    ColorUtil.color("&7Ивент: &dКотёл Алхимика"),
                    ColorUtil.color("&8Нажмите по Алхимику или Котлу в центре,"),
                    ColorUtil.color("&8чтобы сварить предмет этой редкости!")
            );
            meta.setLore(lore);

            Enchantment unb = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("unbreaking"));
            if (unb != null) {
                meta.addEnchant(unb, 1, true);
            }
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);

            PersistentDataContainer pdc = PersistentDataContainer.ofEntity(meta);
            pdc.set(tierKey, PersistentDataType.STRING, tier.name());
            pdc.set(reagentKey, PersistentDataType.BYTE, (byte) 1);
            pdc.set(usesKey, PersistentDataType.INTEGER, 1);
            meta.apply();
        }
        return stack;
    }

    /**
     * Создаёт Древнюю Жеоду указанной редкости для постоянного ивента «Шахта Древних».
     */
    @SuppressWarnings("deprecation")
    public Item createGeodeItem(BrushTier tier) {
        String mat = switch (tier) {
            case COMMON -> "minecraft:quartz";
            case EPIC -> {
                String echo = Materials.match("ECHO_SHARD");
                yield echo != null ? echo : "minecraft:prismarine_shard";
            }
            case LEGENDARY -> "minecraft:magma_cream";
        };
        String title = getGeodeDisplayName(tier);

        Item stack = Pnx.item(mat, 1);
        ItemMeta meta = ItemMeta.of(stack);
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color(title));
            List<String> lore = List.of(
                    ColorUtil.color("&7Ивент: &#FFB81CШахта Древних (0 ~ 0)"),
                    ColorUtil.color("&8Нажмите по Древнему Кузнецу или наковальне,"),
                    ColorUtil.color("&8чтобы расколоть жеоду и забрать артефакт!")
            );
            meta.setLore(lore);

            Enchantment unb = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("unbreaking"));
            if (unb != null) {
                meta.addEnchant(unb, 1, true);
            }
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);

            PersistentDataContainer pdc = PersistentDataContainer.ofEntity(meta);
            pdc.set(tierKey, PersistentDataType.STRING, tier.name());
            pdc.set(geodeKey, PersistentDataType.BYTE, (byte) 1);
            pdc.set(usesKey, PersistentDataType.INTEGER, 1);
            meta.apply();
        }
        return stack;
    }

    public String getReagentDisplayName(BrushTier tier) {
        return switch (tier) {
            case COMMON -> "&aОбычный реагент &7(Болотный Спороцвет)";
            case EPIC -> "&dЭпический реагент &7(Кристалл Бездны)";
            case LEGENDARY -> "&6Легендарный реагент &7(Сердце Пламени)";
        };
    }

    public String getGeodeDisplayName(BrushTier tier) {
        return switch (tier) {
            case COMMON -> "&aОбычная жеода &7(Кварцевая жеода)";
            case EPIC -> "&dЭпическая жеода &7(Аметистовая жеода)";
            case LEGENDARY -> "&6Легендарная жеода &7(Магмовая жеода)";
        };
    }

    public String getCategoryItemTitle(BrushTier tier, LootCategory category) {
        return switch (category) {
            case EXCAVATION -> tier.getItemTitle();
            case CAULDRON -> getReagentDisplayName(tier);
            case MINE -> getGeodeDisplayName(tier);
            case FISHING -> getFishingRodTitle(tier);
        };
    }

    public static final int FISHING_ROD_CMD_COMMON = 27101;
    public static final int FISHING_ROD_CMD_EPIC = 27102;
    public static final int FISHING_ROD_CMD_LEGENDARY = 27103;

    public String getFishingRodTitle(BrushTier tier) {
        return switch (tier) {
            case COMMON -> "&aМедная удочка удачи";
            case EPIC -> "&dЗолотая удочка удачи";
            case LEGENDARY -> "&6Кристальная удочка удачи";
        };
    }

    public int fishingRodCustomModelData(BrushTier tier) {
        return switch (tier) {
            case COMMON -> FISHING_ROD_CMD_COMMON;
            case EPIC -> FISHING_ROD_CMD_EPIC;
            case LEGENDARY -> FISHING_ROD_CMD_LEGENDARY;
        };
    }

    public BrushTier rollRandomFishingRodTier() {
        return rollRandomTierFromMap(fishingWeights);
    }

    /**
     * Ванильная удочка + PDC. Модель не подменяется: обычная удочка без метки остаётся ванильной.
     */
    @SuppressWarnings("deprecation")
    public Item createFishingRod(BrushTier tier) {
        Item stack = Pnx.item("minecraft:fishing_rod", 1);
        ItemMeta meta = ItemMeta.of(stack);
        if (meta != null) {
            int uses = fishingUses.getOrDefault(tier, tier.getDefaultUses() + 2);
            String title = plugin.getConfig().getString(
                    "fishing.rods." + tier.getConfigKey() + ".name",
                    getFishingRodTitle(tier)
            );
            meta.setDisplayName(ColorUtil.color(title));
            int lure = fishingLureLevel(tier);
            meta.setLore(List.of(
                    ColorUtil.color("&7Редкость: " + getFishingRodTitle(tier)),
                    ColorUtil.color("&7Поклёвок: &e" + uses),
                    ColorUtil.color("&7Поклёвка: " + fishingBiteLabel(tier)),
                    ColorUtil.color("&8Ловите в пруду ивента")
            ));
            PersistentDataContainer pdc = PersistentDataContainer.ofEntity(meta);
            pdc.set(fishingKey, PersistentDataType.STRING, tier.name());
            pdc.set(fishingUsesKey, PersistentDataType.INTEGER, uses);
            try {
                meta.setCustomModelData(fishingRodCustomModelData(tier));
            } catch (Throwable ignored) {
            }
            meta.addEnchant(Enchantment.getEnchantment("lure"), lure, true);
            meta.addEnchant(Enchantment.getEnchantment("luck_of_the_sea"), lure, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            meta.apply();
        }
        return stack;
    }

    private int fishingLureLevel(BrushTier tier) {
        return switch (tier) {
            case COMMON -> 1;
            case EPIC -> 2;
            case LEGENDARY -> 3;
        };
    }

    private String fishingBiteLabel(BrushTier tier) {
        return switch (tier) {
            case COMMON -> "&aобычная";
            case EPIC -> "&dбыстрая";
            case LEGENDARY -> "&6очень быстрая";
        };
    }

    public boolean isFishingRod(Item item) {
        if (item == null || !Pnx.idEq(item, "minecraft:fishing_rod") || !ItemMeta.has(item)) {
            return false;
        }
        ItemMeta meta = ItemMeta.of(item);
        return meta != null && PersistentDataContainer.ofEntity(meta).has(fishingKey, PersistentDataType.STRING);
    }

    public BrushTier getFishingRodTier(Item item) {
        if (!isFishingRod(item)) {
            return null;
        }
        String raw = ItemMeta.of(item).getPersistentDataContainer().get(fishingKey, PersistentDataType.STRING);
        if (raw == null) {
            return null;
        }
        try {
            return BrushTier.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    public int countPlayerFishingRods(Player player) {
        if (player == null) {
            return 0;
        }
        int count = 0;
        HumanInventory inv = player.getInventory();
        for (Item item : inv.getContents().values()) {
            if (isFishingRod(item)) {
                count += item.getCount();
            }
        }
        if (isFishingRod(inv.getItemInOffhand())) {
            count += inv.getItemInOffhand().getCount();
        }
        if (isFishingRod(Pnx.cursorItem(player))) {
            count += Pnx.cursorItem(player).getCount();
        }
        return count;
    }

    public boolean removeAllFishingRods(Player player) {
        if (player == null) {
            return false;
        }
        boolean removed = false;
        HumanInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (isFishingRod(inv.getItem(i))) {
                inv.setItem(i, Item.AIR);
                removed = true;
            }
        }
        if (isFishingRod(inv.getItemInOffhand())) {
            inv.setItemInOffhand(Item.AIR);
            removed = true;
        }
        if (isFishingRod(Pnx.cursorItem(player))) {
            Pnx.clearCursor(player);
            removed = true;
        }
        return removed;
    }

    public void removeAllFishingRodsFromOnlinePlayers() {
        for (Player player : Pnx.players()) {
            removeAllFishingRods(player);
        }
    }

    @SuppressWarnings("deprecation")
    public void consumeFishingRodUse(Player player, Item rod) {
        if (rod == null || !ItemMeta.has(rod)) {
            return;
        }
        ItemMeta meta = ItemMeta.of(rod);
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = PersistentDataContainer.ofEntity(meta);
        int remaining = pdc.getOrDefault(fishingUsesKey, PersistentDataType.INTEGER, 1) - 1;
        BrushTier tier = getFishingRodTier(rod);
        if (remaining <= 0) {
            rod.setCount(rod.getCount() - 1);
            Pnx.play(player.getLocation(), Sound.RANDOM_BREAK);
        } else {
            pdc.set(fishingUsesKey, PersistentDataType.INTEGER, remaining);
            if (tier != null) {
                meta.setLore(List.of(
                        ColorUtil.color("&7Редкость: " + getFishingRodTitle(tier)),
                        ColorUtil.color("&7Поклёвок: &e" + remaining),
                        ColorUtil.color("&8Ловите в пруду ивента")
                ));
            }
            meta.apply();
        }
    }

    public Item rollLootForFishing(BrushTier tier) {
        return rollLootFromList(fishingLootByTier.get(tier));
    }

    private List<BrushLootEntry> getDefaultFishingLootForTier(BrushTier tier) {
        List<BrushLootEntry> list = new ArrayList<>();
        for (VanillaEventLoot.Entry entry : VanillaEventLoot.threeTier(tier.getConfigKey())) {
            list.add(new BrushLootEntry(entry.item().clone(), entry.chance()));
        }
        if (tier == BrushTier.COMMON) {
            list.add(new BrushLootEntry(Pnx.item("minecraft:cod", 8), 30.0));
            list.add(new BrushLootEntry(Pnx.item("minecraft:salmon", 6), 25.0));
        } else if (tier == BrushTier.EPIC) {
            list.add(new BrushLootEntry(Pnx.item("minecraft:nautilus_shell", 1), 14.0));
            list.add(new BrushLootEntry(Pnx.item("minecraft:prismarine_crystals", 8), 22.0));
        } else {
            list.add(new BrushLootEntry(Pnx.item("minecraft:heart_of_the_sea", 1), 12.0));
            list.add(new BrushLootEntry(Pnx.item("minecraft:trident", 1), 8.0));
        }
        return list;
    }

    public boolean isReagentItem(Item item) {
        if (item == null || Pnx.isAir(item)) {
            return false;
        }
        if (PersistentDataContainer.ofItem(item).has(reagentKey, PersistentDataType.BYTE)) {
            return true;
        }
        String name = item.getCustomName();
        return name != null && name.toLowerCase().contains("реагент");
    }

    public boolean isGeodeItem(Item item) {
        if (item == null || Pnx.isAir(item)) {
            return false;
        }
        if (PersistentDataContainer.ofItem(item).has(geodeKey, PersistentDataType.BYTE)) {
            return true;
        }
        String name = item.getCustomName();
        return name != null && name.toLowerCase().contains("жеод");
    }

    public BrushTier getGeodeTier(Item item) {
        if (!isGeodeItem(item)) {
            return null;
        }
        return getBrushTier(item);
    }

    public boolean hasAnyReagent(Player player) {
        if (player == null) {
            return false;
        }
        for (Item item : player.getInventory().getContents().values()) {
            if (isReagentItem(item)) {
                return true;
            }
        }
        return isReagentItem(player.getInventory().getItemInOffhand());
    }

    public BrushTier findAndConsumeReagent(Player player) {
        if (player == null) {
            return null;
        }
        HumanInventory inv = player.getInventory();

        Item main = inv.getItemInMainHand();
        if (isReagentItem(main)) {
            BrushTier tier = getBrushTier(main);
            main.setCount(main.getCount() - 1);
            return tier;
        }

        Item off = inv.getItemInOffhand();
        if (isReagentItem(off)) {
            BrushTier tier = getBrushTier(off);
            off.setCount(off.getCount() - 1);
            return tier;
        }

        BrushTier[] priority = {BrushTier.LEGENDARY, BrushTier.EPIC, BrushTier.COMMON};
        java.util.Collection<Item> contentList = inv.getContents().values();
        Item[] contents = contentList.toArray(new Item[0]);
        for (BrushTier targetTier : priority) {
            for (int i = 0; i < contents.length; i++) {
                Item st = contents[i];
                if (isReagentItem(st) && getBrushTier(st) == targetTier) {
                    if (st.getCount() <= 1) {
                        inv.setItem(i, null);
                    } else {
                        st.setCount(st.getCount() - 1);
                    }
                    return targetTier;
                }
            }
        }
        return null;
    }

    /**
     * Определяет редкость кисточки, реагента или древней жеоды (или null, если это обычный предмет).
     */
    public BrushTier getBrushTier(Item item) {
        if (item == null || Pnx.isAir(item)) {
            return null;
        }
        String raw = PersistentDataContainer.ofItem(item).get(tierKey, PersistentDataType.STRING);
        if (raw != null) {
            try {
                return BrushTier.valueOf(raw);
            } catch (IllegalArgumentException ignored) {
            }
        }
        String name = item.getCustomName();
        if (name == null || name.isBlank()) {
            return null;
        }
        String n = name.toLowerCase();
        boolean eventItem = n.contains("кисточ") || n.contains("реагент") || n.contains("жеод") || n.contains("удочк");
        if (!eventItem) {
            return null;
        }
        if (n.contains("легендар")) {
            return BrushTier.LEGENDARY;
        }
        if (n.contains("эпическ")) {
            return BrushTier.EPIC;
        }
        if (n.contains("обычн")) {
            return BrushTier.COMMON;
        }
        return null;
    }

    /**
     * Проверяет, относится ли предмет к временному ивенту (Кисточка или Реагент, но не Жеода Шахты).
     */
    public boolean isTemporaryEventItem(Item item) {
        return (getBrushTier(item) != null && !isGeodeItem(item)) || isFishingRod(item);
    }

    /**
     * Подсчитывает общее количество ивентовых предметов в инвентаре игрока (максимум разрешено держать 3 шт.).
     */
    public int countPlayerBrushes(Player player) {
        if (player == null) {
            return 0;
        }
        int count = 0;
        HumanInventory inv = player.getInventory();
        for (Item item : inv.getContents().values()) {
            if (getBrushTier(item) != null) {
                count += item.getCount();
            }
        }
        Item off = inv.getItemInOffhand();
        if (getBrushTier(off) != null) {
            count += off.getCount();
        }
        Item cursor = Pnx.cursorItem(player);
        if (getBrushTier(cursor) != null) {
            count += cursor.getCount();
        }
        return count;
    }

    public boolean hasAnyEventBrush(Player player) {
        return countPlayerBrushes(player) > 0;
    }

    /**
     * Удаляет только предметы временного ивента (Кисточки и Реагенты), когда игрок покидает зону временного ивента.
     */
    public boolean removeAllTemporaryEventItems(Player player) {
        if (player == null) {
            return false;
        }
        boolean removed = false;
        HumanInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (isTemporaryEventItem(inv.getItem(i))) {
                inv.setItem(i, Item.AIR);
                removed = true;
            }
        }
        if (isTemporaryEventItem(inv.getItemInOffhand())) {
            inv.setItemInOffhand(Item.AIR);
            removed = true;
        }
        if (isTemporaryEventItem(Pnx.cursorItem(player))) {
            Pnx.clearCursor(player);
            removed = true;
        }
        return removed;
    }

    /**
     * Удаляет все Древние жеоды, когда игрок покидает зону «Шахты Древних» (0 ~ 0).
     */
    public boolean removeAllPlayerGeodes(Player player) {
        if (player == null) {
            return false;
        }
        boolean removed = false;
        HumanInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (isGeodeItem(inv.getItem(i))) {
                inv.setItem(i, Item.AIR);
                removed = true;
            }
        }
        if (isGeodeItem(inv.getItemInOffhand())) {
            inv.setItemInOffhand(Item.AIR);
            removed = true;
        }
        if (isGeodeItem(Pnx.cursorItem(player))) {
            Pnx.clearCursor(player);
            removed = true;
        }
        return removed;
    }

    /**
     * Удаляет абсолютно все ивентовые предметы (Кисточки, Реагенты, Жеоды) — например, при выходе с сервера.
     */
    public boolean removeAllEventBrushes(Player player) {
        if (player == null) {
            return false;
        }
        boolean removed = false;
        HumanInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            if (getBrushTier(inv.getItem(i)) != null) {
                inv.setItem(i, Item.AIR);
                removed = true;
            }
        }
        if (getBrushTier(inv.getItemInOffhand()) != null) {
            inv.setItemInOffhand(Item.AIR);
            removed = true;
        }
        if (getBrushTier(Pnx.cursorItem(player)) != null) {
            Pnx.clearCursor(player);
            removed = true;
        }
        return removed;
    }

    /**
     * Удаляет кисточки и реагенты из инвентарей всех игроков онлайн.
     *
     * <p><b>Оптимизация (v1.9.7):</b> раньше здесь дополнительно перебирались ВСЕ предметы
     * ВО ВСЕХ мирах сервера (с копией ItemMeta на каждый — большая просадка при окончании ивента).
     * Предметы на земле теперь чистятся через реестр отслеживаемых ивентовых предметов
     * ({@code InfernalRiftManager#purgeTrackedEventItems(boolean)}), а инвентарь игрока
     * и так проверяется каждые полсекунды.</p>
     */
    public void removeAllEventBrushesFromOnlinePlayers() {
        for (Player player : Pnx.players()) {
            removeAllTemporaryEventItems(player);
        }
    }

    @SuppressWarnings("deprecation")
    public void consumeBrushUse(Player player, Item brush) {
        if (brush == null || !ItemMeta.has(brush)) {
            return;
        }
        ItemMeta meta = ItemMeta.of(brush);
        if (meta == null) {
            return;
        }
        PersistentDataContainer pdc = PersistentDataContainer.ofEntity(meta);
        int remaining = pdc.getOrDefault(usesKey, PersistentDataType.INTEGER, 1) - 1;
        BrushTier tier = getBrushTier(brush);

        if (remaining <= 0) {
            brush.setCount(brush.getCount() - 1);
            Pnx.play(player.getLocation(), Sound.RANDOM_BREAK);
        } else {
            pdc.set(usesKey, PersistentDataType.INTEGER, remaining);
            if (tier != null) {
                meta.setLore(List.of(
                        ColorUtil.color("&7Редкость: " + tier.getItemTitle()),
                        ColorUtil.color("&7Зарядов раскопок: &e" + remaining),
                        ColorUtil.color("&8Нажмите по песку на пляже")
                ));
            }
            meta.apply();
        }
    }

    public Item rollLootForBrush(BrushTier tier) {
        return rollLootFromList(lootByTier.get(tier));
    }

    public Item rollLootForCauldron(BrushTier tier) {
        return rollLootFromList(cauldronLootByTier.get(tier));
    }

    public Item rollLootForMine(BrushTier tier) {
        return rollLootFromList(mineLootByTier.get(tier));
    }

    private Item rollLootFromList(List<BrushLootEntry> list) {
        if (list == null || list.isEmpty()) {
            return Pnx.item("minecraft:gold_ingot", 2);
        }

        double totalWeight = 0.0;
        for (BrushLootEntry entry : list) {
            if (entry.item() == null || Pnx.isAir(entry.item())) {
                continue;
            }
            totalWeight += Math.max(0.1, entry.chance());
        }
        if (totalWeight <= 0.0) {
            return Pnx.item("minecraft:gold_ingot", 2);
        }

        double roll = ThreadLocalRandom.current().nextDouble(0.0, totalWeight);
        double current = 0.0;
        for (BrushLootEntry entry : list) {
            if (entry.item() == null || Pnx.isAir(entry.item())) {
                continue;
            }
            current += Math.max(0.1, entry.chance());
            if (roll <= current) {
                return entry.item().clone();
            }
        }
        for (BrushLootEntry entry : list) {
            if (entry.item() != null && !Pnx.isAir(entry.item())) {
                return entry.item().clone();
            }
        }
        return Pnx.item("minecraft:gold_ingot", 2);
    }

    public void addLootItem(BrushTier tier, Item item, double chance) {
        addLootItem(tier, item, chance, LootCategory.EXCAVATION);
    }

    public void addLootItem(BrushTier tier, Item item, double chance, boolean cauldron) {
        addLootItem(tier, item, chance, cauldron ? LootCategory.CAULDRON : LootCategory.EXCAVATION);
    }

    public void addLootItem(BrushTier tier, Item item, double chance, LootCategory category) {
        List<BrushLootEntry> list = getLootMap(category).computeIfAbsent(tier, k -> new ArrayList<>());
        list.add(new BrushLootEntry(item.clone(), Math.max(0.5, chance)));
        saveTierLootToConfig(tier, list, category);
    }

    public void updateLootEntryChance(BrushTier tier, int index0Based, double newChance) {
        updateLootEntryChance(tier, index0Based, newChance, LootCategory.EXCAVATION);
    }

    public void updateLootEntryChance(BrushTier tier, int index0Based, double newChance, boolean cauldron) {
        updateLootEntryChance(tier, index0Based, newChance, cauldron ? LootCategory.CAULDRON : LootCategory.EXCAVATION);
    }

    public void updateLootEntryChance(BrushTier tier, int index0Based, double newChance, LootCategory category) {
        List<BrushLootEntry> list = getLootMap(category).get(tier);
        if (list == null || index0Based < 0 || index0Based >= list.size()) {
            return;
        }
        double clamped = Math.max(0.5, Math.min(100.0, Math.round(newChance * 10.0) / 10.0));
        BrushLootEntry old = list.get(index0Based);
        list.set(index0Based, new BrushLootEntry(old.item(), clamped));
        saveTierLootToConfig(tier, list, category);
    }

    public boolean removeLootItem(BrushTier tier, int index1Based) {
        return removeLootItem(tier, index1Based, LootCategory.EXCAVATION);
    }

    public boolean removeLootItem(BrushTier tier, int index1Based, boolean cauldron) {
        return removeLootItem(tier, index1Based, cauldron ? LootCategory.CAULDRON : LootCategory.EXCAVATION);
    }

    public boolean removeLootItem(BrushTier tier, int index1Based, LootCategory category) {
        List<BrushLootEntry> list = getLootMap(category).get(tier);
        if (list == null || index1Based < 1 || index1Based > list.size()) {
            return false;
        }
        list.remove(index1Based - 1);
        saveTierLootToConfig(tier, list, category);
        return true;
    }

    public void clearLoot(BrushTier tier) {
        clearLoot(tier, LootCategory.EXCAVATION);
    }

    public void clearLoot(BrushTier tier, boolean cauldron) {
        clearLoot(tier, cauldron ? LootCategory.CAULDRON : LootCategory.EXCAVATION);
    }

    public void clearLoot(BrushTier tier, LootCategory category) {
        List<BrushLootEntry> list = getLootMap(category).computeIfAbsent(tier, k -> new ArrayList<>());
        list.clear();
        saveTierLootToConfig(tier, list, category);
    }

    public List<BrushLootEntry> getLootEntries(BrushTier tier) {
        return getLootEntries(tier, LootCategory.EXCAVATION);
    }

    public List<BrushLootEntry> getLootEntries(BrushTier tier, boolean cauldron) {
        return getLootEntries(tier, cauldron ? LootCategory.CAULDRON : LootCategory.EXCAVATION);
    }

    public List<BrushLootEntry> getLootEntries(BrushTier tier, LootCategory category) {
        return getLootMap(category).getOrDefault(tier, List.of());
    }

    /**
     * Копирует таблицу лута с одного ивента на другой (предметы и шансы).
     * {@code onlyTier == null} — все три редкости.
     * @return сколько предметов записано, или -1 если from == to
     */
    public int copyLoot(LootCategory from, LootCategory to, BrushTier onlyTier) {
        if (from == null || to == null || from == to) {
            return -1;
        }
        int copied = 0;
        BrushTier[] tiers = onlyTier != null ? new BrushTier[]{onlyTier} : BrushTier.values();
        for (BrushTier tier : tiers) {
            List<BrushLootEntry> dest = new ArrayList<>();
            for (BrushLootEntry entry : getLootEntries(tier, from)) {
                dest.add(new BrushLootEntry(entry.item().clone(), entry.chance()));
            }
            getLootMap(to).put(tier, dest);
            saveTierLootToConfig(tier, dest, to);
            copied += dest.size();
        }
        return copied;
    }

    private void saveTierLootToConfig(BrushTier tier, List<BrushLootEntry> entries, LootCategory category) {
        List<Map<String, Object>> serialized = new ArrayList<>();
        for (BrushLootEntry e : entries) {
            if (e.item() == null || Pnx.isAir(e.item())) {
                continue;
            }
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("chance", e.chance());
            map.put("material", e.item().getId());
            map.put("amount", e.item().getCount());
            if (ItemMeta.has(e.item())) {
                ItemMeta meta = ItemMeta.of(e.item());
                String name = meta.getDisplayName();
                if (name != null && !name.isEmpty()) {
                    map.put("name", name);
                }
                if (!meta.getLore().isEmpty()) {
                    map.put("lore", new ArrayList<>(meta.getLore()));
                }
            }
            serialized.add(map);
        }
        String path = category.getConfigPrefix() + tier.getConfigKey() + ".loot";
        plugin.getConfig().set(path, serialized);
        plugin.saveConfig();
    }

    private int toInt(Object obj, int def) {
        if (obj instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(obj));
        } catch (Exception ex) {
            return def;
        }
    }

    private double toDouble(Object obj, double def) {
        if (obj instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(String.valueOf(obj));
        } catch (Exception ex) {
            return def;
        }
    }
}
