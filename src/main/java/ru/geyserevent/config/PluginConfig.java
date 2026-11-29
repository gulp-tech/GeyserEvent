package ru.geyserevent.config;

import ru.geyserevent.shim.*;

import org.powernukkitx.utils.ConfigSection;
import org.powernukkitx.utils.Config;
import org.powernukkitx.item.Item;
import ru.geyserevent.pnx.Ids;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.event.EventType;
import ru.geyserevent.util.ColorUtil;
import ru.geyserevent.util.VanillaEventLoot;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Конфигурация плагина GeyserEvent v1.4.0 («Адский Разлом» и «Пляжные Раскопки»).
 */
public class PluginConfig {

    public record LootItemConfig(
            String key,
            String material,
            double chancePercent,
            int minAmount,
            int maxAmount,
            boolean rare
    ) {
    }

    private final GeyserEventPlugin plugin;

    // ResourcePack & Top-Right HUD
    private boolean autoInstallResourcePackToPnx;
    private boolean topRightHudEnabled;
    private String topRightHudTitle;
    private String topRightEventDisplayName;
    private String topRightExcavationDisplayName;
    private String topRightCauldronDisplayName;
    private String topRightRarityDisplay;
    // Иконки ивентов (рисуются шрифтом клиента, работают и на Java, и на Bedrock)
    private String iconInfernalRift;
    private String iconExcavation;
    private String iconCauldron;
    private String iconMine;

    // Event
    private String worldName;
    private String lootRarity;
    private boolean autoStart;
    private int intervalMinutes;
    private int durationMinutes;
    private int minBedrockPlayers;
    private final EnumMap<EventType, Integer> autoMinPlayers = new EnumMap<>(EventType.class);
    private int cleanupDelaySeconds;
    private double gpsArrivalDistance;
    private boolean gpsParticleTrail;
    private int centerX;
    private int centerZ;
    private int minRadius;
    private int maxRadius;
    private int maxSpawnAttempts;

    // Schematic
    private String schematicFile;
    private boolean restoreBlocksOnEnd;
    private boolean protectRegion;
    private int protectionRadius;
    private boolean disablePortalTeleport;

    // Boss (Адский Разлом)
    private String bossName;
    private double bossHealth;
    private double bossDamage;
    private double bossHeightMeters;
    private double bossScale;
    private String bossWeaponMaterial;
    private String bossWeaponName;
    private boolean bossWeaponGlow;
    private double bossMovementSpeed;
    private double bossKnockbackResistance;
    private double bossLeashRadius;
    private double maxRangedAttackDistance;

    // Minions & Minion Loot
    private boolean minionsEnabled;
    private double minionTriggerRadius;
    private int minionSummonIntervalSeconds;
    private int minionCountPerWave;
    private int maxActiveMinions;
    private String minionEntityType;
    private String minionName;
    private double minionHealth;
    private double minionDamage;
    private double minionScale;
    private String minionWeaponMaterial;
    private boolean minionLootEnabled;
    private int minionMinExp;
    private int minionMaxExp;
    private final List<LootItemConfig> minionLootItems = new ArrayList<>();

    // Призывные ивенты (алтарь призыва Адского Разлома)
    private boolean summonEnabled;
    private String summonWorldName;
    private int summonWaitSeconds;
    private double summonPlayerRadius;
    private int summonIdleNoPlayersSeconds;
    private int summonIdleNoDamageSeconds;
    private int summonBossTimeoutSeconds;
    private String summonTimeoutMessage;
    private boolean summonDropAltarOnFail;
    private String summonAltarBlock;
    private String summonPylonBlock1;
    private String summonPylonBlock2;
    private String summonPylonBlock3;
    private String summonPylonBlock4;

    // Alien Invasion («Вторжение Пришельцев») — v1.20.0
    private boolean alienEnabled;
    private int alienDurationMinutes;
    private int alienProtectionRadius;
    private String alienBossType;
    private String alienBossName;
    private double alienBossHealth;
    private double alienBossDamage;
    private double alienBossScale;
    private double alienBossMovementSpeed;
    private double alienBossKnockbackResistance;
    private double alienBossChaseRange;
    private String alienBossWeapon;
    private boolean alienBossArmorEnabled;
    private boolean alienMinionsEnabled;
    private String alienMinionType;
    private String alienMinionName;
    private double alienMinionHealth;
    private double alienMinionDamage;
    private double alienMinionScale;
    private String alienMinionWeapon;
    private int alienMinionIntervalSeconds;
    private int alienMinionCountPerWave;
    private int alienMaxActiveAlienMinions;
    private double alienMinionTriggerRadius;
    private int alienAbilityIntervalSeconds;
    private boolean alienUfoEnabled;
    private String alienUfoType;
    private double alienUfoHeight;
    private double alienUfoScale;
    private boolean alienChestsEnabled;
    private int alienChestItemsPerChest;
    private int alienChestLootSeconds;
    private final List<int[]> alienChestOffsets = new ArrayList<>();
    private final List<AlienLootItem> alienChestLoot = new ArrayList<>();
    private final List<AlienLootItem> alienChestBaseLoot = new ArrayList<>();
    private boolean alienRewardsEnabled;
    private final List<String> alienSpawnLines = new ArrayList<>();
    private final List<String> alienDelayActiveLines = new ArrayList<>();
    private final List<String> alienDefeatedLines = new ArrayList<>();
    private String alienChestsLine;
    private String alienTimeoutLine;
    private final List<AlienLootItem> skibidiLoot = new ArrayList<>();
    private final List<AlienLootItem> windLoot = new ArrayList<>();
    private final Map<String, List<AlienLootItem>> windLootTiers = new java.util.LinkedHashMap<>();
    private final List<AlienLootItem> ronaldoLoot = new ArrayList<>();
    private final Map<String, List<AlienLootItem>> newyearLootTiers = new java.util.LinkedHashMap<>();

    /** Предмет лута в сундуках пришельцев (ключ, материал, количество, шанс, rare, оформление). */
    public record AlienLootItem(
            String key,
            String material,
            int minAmount,
            int maxAmount,
            double chancePercent,
            boolean rare,
            String displayName,
            List<String> lore,
            Map<String, Integer> enchants,
            Item customItem
    ) {
        public AlienLootItem {
            lore = lore == null ? List.of() : lore;
            enchants = enchants == null ? Map.of() : enchants;
        }

        public AlienLootItem(
                String key,
                String material,
                int minAmount,
                int maxAmount,
                double chancePercent,
                boolean rare,
                String displayName,
                List<String> lore,
                Map<String, Integer> enchants
        ) {
            this(key, material, minAmount, maxAmount, chancePercent, rare, displayName, lore, enchants, null);
        }
    }

    // Abilities (Radius 15 blocks)
    private double abilityRadius;
    private int abilityCastIntervalSeconds;

    // 1. Притягивание (Pull)
    private boolean pullEnabled;
    private double pullHorizontalStrength;
    private double pullVerticalBoost;
    private double pullDamage;
    private int pullSlownessTicks;

    // 2. Отталкивание (Push)
    private boolean pushEnabled;
    private double pushHorizontalStrength;
    private double pushVerticalBoost;
    private double pushDamage;

    // 3. Стяжка всех в одно место (Gather)
    private boolean gatherEnabled;
    private double gatherDistanceInFront;
    private double gatherDamage;
    private int gatherSlownessTicks;

    // Rewards (PlayerPoints)
    private String currencyName;
    private boolean usePlayerPointsApi;
    private String fallbackCommand;
    private int rewardFirstPlace;
    private int rewardSecondPlace;
    private int rewardThirdPlace;

    // Excavation (Пляжные Раскопки)
    private String excavationVillagerName;
    private String excavationVillagerWaitingName;
    private double excavationVillagerScale;
    private int excavationBrushIntervalSeconds;
    private double excavationBrushHandoutRadius;
    private double excavationBrushRemoveDistance;

    // NPCs & Invisibility (невидимость НЕ работает на НПС ивентов)
    private boolean npcsIgnoreInvisibility;
    private boolean npcsStripInvisibilityInEvents;
    private boolean npcsStripInvisibilityInMine;

    // Messages
    private String prefix;
    private String msgOnlyBedrock;
    private String msgPortalNoTeleport;
    private String msgRegionProtected;
    private List<String> spawnBroadcastLines;
    private List<String> excavationSpawnBroadcastLines;
    private List<String> cauldronSpawnBroadcastLines;
    private List<String> delayWaitingLines;
    private List<String> delayActiveLines;
    private List<String> excavationDelayActiveLines;
    private List<String> cauldronDelayActiveLines;

    public PluginConfig(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    /**
     * PNX ConfigSection keys must be strings. Unquoted YAML keys {@code 1:} parse as Integer
     * and crash ConfigSection with ClassCastException.
     */
    private static void stringifyNumericYamlKeys(File file) {
        if (file == null || !file.isFile()) {
            return;
        }
        try {
            String text = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            String updated = text.replaceAll("(?m)^(\\s+)(\\d+)(\\s*:)", "$1\"$2\"$3");
            if (!updated.equals(text)) {
                Files.writeString(file.toPath(), updated, StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {
        }
    }

    private static ConfigSection section(Config parent, String key) {
        return parent != null && parent.isSection(key) ? parent.getSection(key) : null;
    }

    private static ConfigSection section(ConfigSection parent, String key) {
        return parent != null && parent.isSection(key) ? parent.getSection(key) : null;
    }

    public final void reload() {
        plugin.saveDefaultConfig();
        stringifyNumericYamlKeys(new File(plugin.getDataFolder(), "config.yml"));
        plugin.reloadConfig();
        Config cfg = plugin.getConfig();

        // ResourcePack & Top-Right HUD
        this.autoInstallResourcePackToPnx = cfg.getBoolean("resourcepack.auto-install-to-pnx",
                cfg.getBoolean("resourcepack.auto-install-to-geyser", true));
        this.topRightHudEnabled = cfg.getBoolean("resourcepack.top-right-hud.enabled", true);
        this.topRightHudTitle = ColorUtil.color(cfg.getString("resourcepack.top-right-hud.title", "&#FF2E2E&lАДСКИЙ РАЗЛОМ"));
        this.topRightEventDisplayName = ColorUtil.color(cfg.getString("resourcepack.top-right-hud.event-display-name", "&#34D711Адский-Разлом"));
        this.topRightExcavationDisplayName = ColorUtil.color(cfg.getString("resourcepack.top-right-hud.excavation-display-name", "&#34D711Пляжные-Раскопки"));
        this.topRightCauldronDisplayName = ColorUtil.color(cfg.getString("resourcepack.top-right-hud.cauldron-display-name", "&#34D711Котёл-Алхимика"));
        this.topRightRarityDisplay = ColorUtil.color(cfg.getString("resourcepack.top-right-hud.rarity-display",
                "&#FF2E2EМ&#F64620и&#ED5E12ф&#E47604и&#EB8E08ч&#F2A60Cе&#F9BE10с&#FFD614к&#FFE042и&#FFEA70й"));
        // Своя иконка у каждого ивента (отображается в BossBar, в углу экрана у Bedrock и в чате)
        this.iconInfernalRift = cfg.getString("resourcepack.top-right-hud.icon-infernal-rift", "☠");
        this.iconExcavation = cfg.getString("resourcepack.top-right-hud.icon-excavation", "⚓");
        this.iconCauldron = cfg.getString("resourcepack.top-right-hud.icon-cauldron", "⚗");
        this.iconMine = cfg.getString("resourcepack.top-right-hud.icon-mine", "⛏");

        // Event
        this.worldName = cfg.getString("event.world", "world2");
        this.lootRarity = ColorUtil.color(cfg.getString("event.loot-rarity",
                "&#FF2E2EМ&#F64620и&#ED5E12ф&#E47604и&#EB8E08ч&#F2A60Cе&#F9BE10с&#FFD614к&#FFE042и&#FFEA70й"));
        this.autoStart = cfg.getBoolean("event.auto-start", true);
        this.intervalMinutes = Math.max(1, cfg.getInt("event.interval-minutes", 40));
        this.durationMinutes = Math.max(1, cfg.getInt("event.duration-minutes", 20));
        this.minBedrockPlayers = Math.max(0, cfg.getInt("event.min-bedrock-players", 5));
        this.autoMinPlayers.clear();
        ConfigSection minSec = section(cfg, "event.auto-min-players");
        for (EventType type : EventType.values()) {
            int fallback = this.minBedrockPlayers;
            int value = minSec != null && minSec.getKeys(false).contains(type.getId())
                    ? minSec.getInt(type.getId(), fallback)
                    : fallback;
            this.autoMinPlayers.put(type, Math.max(0, value));
        }
        this.cleanupDelaySeconds = Math.max(1, cfg.getInt("event.cleanup-delay-seconds", 15));
        this.gpsArrivalDistance = Math.max(2.0, cfg.getDouble("event.gps.arrival-distance", 10.0));
        this.gpsParticleTrail = cfg.getBoolean("event.gps.particle-trail", true);
        this.centerX = cfg.getInt("event.spawn.center-x", 0);
        this.centerZ = cfg.getInt("event.spawn.center-z", 0);
        this.minRadius = Math.max(10, cfg.getInt("event.spawn.min-radius", 100));
        this.maxRadius = Math.max(this.minRadius + 20, cfg.getInt("event.spawn.max-radius", 1000));
        this.maxSpawnAttempts = Math.max(5, cfg.getInt("event.spawn.max-attempts", 35));

        // Schematic
        this.schematicFile = cfg.getString("schematic.file", "infernal_citadel_25.schem.yml");
        this.restoreBlocksOnEnd = cfg.getBoolean("schematic.restore-blocks-on-end", true);
        this.protectRegion = cfg.getBoolean("schematic.protect-region", true);
        this.protectionRadius = Math.max(5, cfg.getInt("schematic.protection-radius", 12));
        this.disablePortalTeleport = cfg.getBoolean("schematic.disable-portal-teleport", true);

        // Boss
        this.bossName = cfg.getString("boss.name", "&4&lБрутальный Владыка Разлома &8[&c%hp%&7/&c%max_hp% ❤&8]");
        this.bossHealth = Math.max(10.0, cfg.getDouble("boss.health", 3500.0));
        this.bossDamage = Math.max(1.0, cfg.getDouble("boss.damage", 8.0));
        this.bossHeightMeters = Math.max(1.0, cfg.getDouble("boss.height-meters", 2.0));
        this.bossScale = Math.max(0.5, cfg.getDouble("boss.scale", 1.22));
        this.bossWeaponMaterial = parseMaterial(cfg.getString("boss.weapon.material", "NETHERITE_AXE"), "minecraft:netherite_axe");
        this.bossWeaponName = ColorUtil.color(cfg.getString("boss.weapon.name", "&4&lСекира Адского Разлома"));
        this.bossWeaponGlow = cfg.getBoolean("boss.weapon.enchanted-glow", true);
        this.bossMovementSpeed = cfg.getDouble("boss.movement-speed", 0.35);
        this.bossKnockbackResistance = cfg.getDouble("boss.knockback-resistance", 0.85);
        this.bossLeashRadius = Math.max(12.0, cfg.getDouble("boss.leash-radius", 35.0));
        this.maxRangedAttackDistance = Math.max(10.0, cfg.getDouble("boss.max-ranged-attack-distance", 28.0));

        // Minions
        this.minionsEnabled = cfg.getBoolean("minions.enabled", true);
        this.minionTriggerRadius = Math.max(5.0, cfg.getDouble("minions.trigger-radius", 20.0));
        this.minionSummonIntervalSeconds = Math.max(5, cfg.getInt("minions.summon-interval-seconds", 25));
        this.minionCountPerWave = Math.max(1, cfg.getInt("minions.count-per-wave", 3));
        this.maxActiveMinions = Math.max(1, cfg.getInt("minions.max-active", 8));
        this.minionEntityType = parseEntityType(cfg.getString("minions.entity-type", "PIGLIN_BRUTE"), "minecraft:piglin_brute");
        this.minionName = cfg.getString("minions.name", "&cПриспешник Разлома &7[%hp% ❤]");
        this.minionHealth = Math.max(5.0, cfg.getDouble("minions.health", 60.0));
        this.minionDamage = Math.max(1.0, cfg.getDouble("minions.damage", 7.0));
        this.minionScale = Math.max(0.5, cfg.getDouble("minions.scale", 0.92));
        this.minionWeaponMaterial = parseMaterial(cfg.getString("minions.weapon", "GOLDEN_AXE"), "minecraft:golden_axe");

        // Minion Loot
        this.minionLootEnabled = cfg.getBoolean("minions.loot.enabled", true);
        this.minionMinExp = Math.max(0, cfg.getInt("minions.loot.min-exp", 50));
        this.minionMaxExp = Math.max(this.minionMinExp, cfg.getInt("minions.loot.max-exp", 120));
        loadMinionLootTable(section(cfg, "minions.loot.items"));

    // Abilities (Radius 15 blocks)
        this.abilityRadius = Math.max(3.0, cfg.getDouble("abilities.radius", 15.0));
        this.abilityCastIntervalSeconds = Math.max(4, cfg.getInt("abilities.cast-interval-seconds", 14));

        this.pullEnabled = cfg.getBoolean("abilities.pull.enabled", true);
        this.pullHorizontalStrength = cfg.getDouble("abilities.pull.horizontal-strength", 1.65);
        this.pullVerticalBoost = cfg.getDouble("abilities.pull.vertical-boost", 0.42);
        this.pullDamage = cfg.getDouble("abilities.pull.damage", 4.0);
        this.pullSlownessTicks = cfg.getInt("abilities.pull.slowness-ticks", 40);

        this.pushEnabled = cfg.getBoolean("abilities.push.enabled", true);
        this.pushHorizontalStrength = cfg.getDouble("abilities.push.horizontal-strength", 2.05);
        this.pushVerticalBoost = cfg.getDouble("abilities.push.vertical-boost", 0.65);
        this.pushDamage = cfg.getDouble("abilities.push.damage", 6.0);

        this.gatherEnabled = cfg.getBoolean("abilities.gather.enabled", true);
        this.gatherDistanceInFront = cfg.getDouble("abilities.gather.distance-in-front", 3.5);
        this.gatherDamage = cfg.getDouble("abilities.gather.damage", 5.0);
        this.gatherSlownessTicks = cfg.getInt("abilities.gather.slowness-ticks", 60);

        // Rewards (осколки за топ-3 по урону боссу Адского Разлома)
        this.currencyName = cfg.getString("rewards.currency-name", "осколков");
        this.usePlayerPointsApi = cfg.getBoolean("rewards.use-playerpoints-api", true);
        this.fallbackCommand = cfg.getString("rewards.fallback-command", "points give %player% %amount%");
        this.rewardFirstPlace = Math.max(0, cfg.getInt("rewards.places.1", 720));
        this.rewardSecondPlace = Math.max(0, cfg.getInt("rewards.places.2", 480));
        this.rewardThirdPlace = Math.max(0, cfg.getInt("rewards.places.3", 240));

        // Excavation (Пляжные Раскопки)
        this.excavationVillagerName = cfg.getString("excavation.villager-name", "&e&lАрхеолог &8[&fКисточка: &#E0C912%sec%с&8]");
        this.excavationVillagerWaitingName = cfg.getString("excavation.villager-waiting-name", "&e&lАрхеолог &8[&6Ожидание&8]");
        this.excavationVillagerScale = Math.max(0.8, cfg.getDouble("excavation.villager-scale", 1.10));
        this.excavationBrushIntervalSeconds = Math.max(5, cfg.getInt("excavation.brush-interval-seconds", 30));
        this.excavationBrushHandoutRadius = Math.max(3.0, cfg.getDouble("excavation.brush-handout-radius", 14.0));
        double rawRemoveDist = cfg.getDouble("excavation.brush-remove-distance", 16.5);
        if (Math.abs(rawRemoveDist - 22.0) < 0.01 || Math.abs(rawRemoveDist - 30.0) < 0.01) {
            rawRemoveDist = 16.5;
            cfg.set("excavation.brush-remove-distance", 16.5);
            plugin.saveConfig();
        }
        this.excavationBrushRemoveDistance = Math.max(15.5, rawRemoveDist);

        // Призывные ивенты (алтарь призыва Адского Разлома)
        this.summonEnabled = cfg.getBoolean("summon.enabled", true);
        this.summonWorldName = cfg.getString("summon.world", "pvp");
        this.summonWaitSeconds = Math.max(5, cfg.getInt("summon.wait-seconds", 120));
        this.summonPlayerRadius = Math.max(4.0, cfg.getDouble("summon.player-radius", 40.0));
        this.summonIdleNoPlayersSeconds = Math.max(5, cfg.getInt("summon.idle-no-players-seconds", 60));
        this.summonIdleNoDamageSeconds = Math.max(5, cfg.getInt("summon.idle-no-damage-seconds", 90));
        this.summonBossTimeoutSeconds = Math.max(30, cfg.getInt("summon.boss-timeout-seconds", 300));
        this.summonTimeoutMessage = ColorUtil.color(cfg.getString("summon.timeout-message",
                "&e┼ &cПризванный босс вернулся в Разлом — его не успели убить!"));
        this.summonDropAltarOnFail = cfg.getBoolean("summon.drop-altar-on-fail", false);
        this.summonAltarBlock = material(cfg.getString("summon.altar-block", "REINFORCED_DEEPSLATE"), "minecraft:reinforced_deepslate");
        this.summonPylonBlock1 = material(cfg.getString("summon.pylon-1-block", "OCHRE_FROGLIGHT"), "minecraft:ochre_froglight");
        this.summonPylonBlock2 = material(cfg.getString("summon.pylon-2-block", "VERDANT_FROGLIGHT"), "minecraft:verdant_froglight");
        this.summonPylonBlock3 = material(cfg.getString("summon.pylon-3-block", "PEARLESCENT_FROGLIGHT"), "minecraft:pearlescent_froglight");
        this.summonPylonBlock4 = material(cfg.getString("summon.pylon-4-block", "BUDDING_AMETHYST"), "minecraft:budding_amethyst");

        loadAlienConfig(cfg);
        loadSkibidiLoot(cfg);
        loadWindLoot(cfg);
        loadRonaldoLoot(cfg);
        loadNewyearLoot(cfg);

        // NPCs & Invisibility (невидимость НЕ работает на НПС ивентов)
        this.npcsIgnoreInvisibility = cfg.getBoolean("npcs.ignore-invisibility", true);
        this.npcsStripInvisibilityInEvents = cfg.getBoolean("npcs.strip-invisibility-in-events", true);
        this.npcsStripInvisibilityInMine = cfg.getBoolean("npcs.strip-invisibility-in-mine", false);

        // Messages
        this.prefix = ColorUtil.color(cfg.getString("messages.prefix", "&e┠ &r"));
        this.msgOnlyBedrock = ColorUtil.color(cfg.getString("messages.only-bedrock",
                "&e┠ &cДоступно только для игроков с Bedrock Edition."));
        this.msgPortalNoTeleport = ColorUtil.color(cfg.getString("messages.portal-no-teleport",
                "&e┠ &cТелепортация через этот портал отключена."));
        this.msgRegionProtected = ColorUtil.color(cfg.getString("messages.region-protected",
                "&e┠ &cЗдесь нельзя ломать или ставить блоки."));

        this.spawnBroadcastLines = cfg.getStringList("messages.spawn-broadcast");
        if (this.spawnBroadcastLines.isEmpty()) {
            this.spawnBroadcastLines = List.of(
                    "&e┠ &#34D711А&#41CF10д&#4EC80Eс&#5BC00Dк&#68B90Bи&#75B10Aй&#81A909-&#8EA207Р&#9B9A06а&#A89304з&#B58B03л&#C28402о&#CF7C00м &fпоявился на карте.",
                    "&e┠ &fЗдоровье: &c%hp% ❤",
                    "&e┠ &fКоординаты: &#E0C912%x% %y% %z%"
            );
        }

        this.excavationSpawnBroadcastLines = cfg.getStringList("messages.excavation-spawn-broadcast");
        if (this.excavationSpawnBroadcastLines.isEmpty()) {
            this.excavationSpawnBroadcastLines = List.of(
                    "&e┠ &#34D711П&#40CE10л&#4CC50Eя&#58BC0Dж&#64B30Bн&#70AA0Aы&#7CA109е-&#889807Р&#948F06а&#A08605с&#AC7D03к&#B87402о&#C46B01п&#CF7C00к&#DB8500и &fпоявились на карте.",
                    "&e┠ &fЖитель выдаёт кисточку: &#E0C912каждые 30 сек.",
                    "&e┠ &fКоординаты: &#E0C912%x% %y% %z%"
            );
        }

        this.cauldronSpawnBroadcastLines = cfg.getStringList("messages.cauldron-spawn-broadcast");
        if (this.cauldronSpawnBroadcastLines.isEmpty()) {
            this.cauldronSpawnBroadcastLines = List.of(
                    "&e┠ &#34D711К&#42CE0Fо&#50C50Eт&#5EBC0Cё&#6CB30Bл-&#7AAA09А&#88A108л&#969806х&#A48F05и&#B28603м&#C07D02и&#CE7400к&#DC6B00а &fпоявился на карте.",
                    "&e┠ &fСобирайте реагенты на болоте и сдавайте Алхимику!",
                    "&e┠ &fКоординаты: &#E0C912%x% %y% %z%"
            );
        }

        this.delayWaitingLines = cfg.getStringList("messages.delay-waiting");
        if (this.delayWaitingLines.isEmpty()) {
            this.delayWaitingLines = List.of(
                    "&e┠ &fДо появления следующего ивента: &#E0C912%time%"
            );
        }

        this.delayActiveLines = cfg.getStringList("messages.delay-active");
        if (this.delayActiveLines.isEmpty()) {
            this.delayActiveLines = List.of(
                    "&e┠ &#34D711А&#41CF10д&#4EC80Eс&#5BC00Dк&#68B90Bи&#75B10Aй&#81A909-&#8EA207Р&#9B9A06а&#A89304з&#B58B03л&#C28402о&#CF7C00м &fактивен на карте.",
                    "&e┠ &fЗдоровье: &c%hp%/%max_hp% ❤",
                    "&e┠ &fКоординаты: &#E0C912%x% %y% %z%"
            );
        }

        this.excavationDelayActiveLines = cfg.getStringList("messages.excavation-delay-active");
        if (this.excavationDelayActiveLines.isEmpty()) {
            this.excavationDelayActiveLines = List.of(
                    "&e┠ &#34D711П&#40CE10л&#4CC50Eя&#58BC0Dж&#64B30Bн&#70AA0Aы&#7CA109е-&#889807Р&#948F06а&#A08605с&#AC7D03к&#B87402о&#C46B01п&#CF7C00к&#DB8500и &fактивны на карте.",
                    "&e┠ &fДо конца раскопок: &#E0C912%remaining%",
                    "&e┠ &fКоординаты: &#E0C912%x% %y% %z%"
            );
        }

        this.cauldronDelayActiveLines = cfg.getStringList("messages.cauldron-delay-active");
        if (this.cauldronDelayActiveLines.isEmpty()) {
            this.cauldronDelayActiveLines = List.of(
                    "&e┠ &#34D711К&#42CE0Fо&#50C50Eт&#5EBC0Cё&#6CB30Bл-&#7AAA09А&#88A108л&#969806х&#A48F05и&#B28603м&#C07D02и&#CE7400к&#DC6B00а &fактивен на карте.",
                    "&e┠ &fДо конца ивента: &#E0C912%remaining%",
                    "&e┠ &fКоординаты: &#E0C912%x% %y% %z%"
            );
        }
    }

    private void loadMinionLootTable(ConfigSection sec) {
        minionLootItems.clear();
        if (sec != null) {
            for (String key : sec.getKeys(false)) {
                ConfigSection itemSec = section(sec, key);
                if (itemSec == null) continue;
                String mat = Ids.id(itemSec.getString("material", ""));
                if (Ids.isAir(mat)) continue;
                double chance = itemSec.getDouble("chance", 25.0);
                int min = Math.max(1, itemSec.getInt("min", 1));
                int max = Math.max(min, itemSec.getInt("max", min));
                boolean rare = itemSec.getBoolean("rare", false);
                minionLootItems.add(new LootItemConfig(key, mat, chance, min, max, rare));
            }
        }
    }

    private String parseMaterial(String name, String fallback) {
        if (name == null) return fallback;
        String mat = Ids.id(name.trim().toUpperCase());
        return mat != null ? mat : fallback;
    }

    private String parseEntityType(String name, String fallback) {
        if (name == null) return fallback;
        try {
            return String.valueOf(name.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    public void setWorldNameAndSave(String newWorldName) {
        this.worldName = newWorldName;
        plugin.getConfig().set("event.world", newWorldName);
        plugin.saveConfig();
    }

    public int getRewardForPlace(int place) {
        return switch (place) {
            case 1 -> rewardFirstPlace;
            case 2 -> rewardSecondPlace;
            case 3 -> rewardThirdPlace;
            default -> 0;
        };
    }

    public boolean isAutoInstallResourcePackToPnx() { return autoInstallResourcePackToPnx; }
    public boolean isAutoInstallResourcePackToGeyser() { return autoInstallResourcePackToPnx; }
    public String getGeyserPacksDir() { return null; }
    public String getJavaPackUrl() { return ""; }
    public boolean isTopRightHudEnabled() { return topRightHudEnabled; }
    public String getTopRightHudTitle() { return topRightHudTitle; }
    public String getTopRightEventDisplayName() { return topRightEventDisplayName; }
    public String getTopRightExcavationDisplayName() { return topRightExcavationDisplayName; }
    public String getTopRightCauldronDisplayName() { return topRightCauldronDisplayName; }
    public String getTopRightRarityDisplay() { return topRightRarityDisplay; }
    public String getIconInfernalRift() { return iconInfernalRift; }
    public String getIconExcavation() { return iconExcavation; }
    public String getIconCauldron() { return iconCauldron; }
    public String getIconMine() { return iconMine; }

    public String getWorldName() { return worldName; }
    public String getLootRarity() { return lootRarity; }
    public boolean isAutoStart() { return autoStart; }
    public int getIntervalMinutes() { return intervalMinutes; }
    public int getDurationMinutes() { return durationMinutes; }
    public int getMinBedrockPlayers() { return minBedrockPlayers; }

    public static boolean isBossEvent(EventType type) {
        return type == EventType.INFERNAL_RIFT
                || type == EventType.SKIBIDI
                || type == EventType.RONALDO;
    }

    public int getAutoMinPlayers(EventType type) {
        if (type == null) {
            return minBedrockPlayers;
        }
        return autoMinPlayers.getOrDefault(type, minBedrockPlayers);
    }

    public void setAutoMinPlayers(EventType type, int amount) {
        int clamped = Math.max(0, amount);
        if (type == null) {
            this.minBedrockPlayers = clamped;
            plugin.getConfig().set("event.min-bedrock-players", clamped);
            for (EventType each : EventType.values()) {
                this.autoMinPlayers.put(each, clamped);
                plugin.getConfig().set("event.auto-min-players." + each.getId(), clamped);
            }
        } else {
            this.autoMinPlayers.put(type, clamped);
            plugin.getConfig().set("event.auto-min-players." + type.getId(), clamped);
        }
        plugin.saveConfig();
    }
    public int getCleanupDelaySeconds() { return cleanupDelaySeconds; }
    public double getGpsArrivalDistance() { return gpsArrivalDistance; }
    public boolean isGpsParticleTrail() { return gpsParticleTrail; }
    public int getCenterX() { return centerX; }
    public int getCenterZ() { return centerZ; }
    public int getMinRadius() { return minRadius; }
    public int getMaxRadius() { return maxRadius; }
    public int getMaxSpawnAttempts() { return maxSpawnAttempts; }

    public String getSchematicFile() { return schematicFile; }
    public boolean isRestoreBlocksOnEnd() { return restoreBlocksOnEnd; }
    public boolean isProtectRegion() { return protectRegion; }
    public int getProtectionRadius() { return protectionRadius; }
    public boolean isDisablePortalTeleport() { return disablePortalTeleport; }

    public String getBossName() { return bossName; }
    public double getBossHealth() { return bossHealth; }
    public double getBossDamage() { return bossDamage; }
    public double getBossHeightMeters() { return bossHeightMeters; }
    public double getBossScale() { return bossScale; }
    public String getBossWeaponMaterial() { return bossWeaponMaterial; }
    public String getBossWeaponName() { return bossWeaponName; }
    public boolean isBossWeaponGlow() { return bossWeaponGlow; }
    public double getBossMovementSpeed() { return bossMovementSpeed; }
    public double getBossKnockbackResistance() { return bossKnockbackResistance; }
    public double getBossLeashRadius() { return bossLeashRadius; }
    public double getMaxRangedAttackDistance() { return maxRangedAttackDistance; }

    public boolean isMinionsEnabled() { return minionsEnabled; }
    public double getMinionTriggerRadius() { return minionTriggerRadius; }
    public int getMinionSummonIntervalSeconds() { return minionSummonIntervalSeconds; }
    public int getMinionCountPerWave() { return minionCountPerWave; }
    public int getMaxActiveMinions() { return maxActiveMinions; }
    public String getMinionEntityType() { return minionEntityType; }
    public String getMinionName() { return minionName; }
    public double getMinionHealth() { return minionHealth; }
    public double getMinionDamage() { return minionDamage; }
    public double getMinionScale() { return minionScale; }
    public String getMinionWeaponMaterial() { return minionWeaponMaterial; }
    public boolean isMinionLootEnabled() { return minionLootEnabled; }
    public int getMinionMinExp() { return minionMinExp; }
    public int getMinionMaxExp() { return minionMaxExp; }
    public List<LootItemConfig> getMinionLootItems() { return minionLootItems; }

    public double getAbilityRadius() { return abilityRadius; }
    public int getAbilityCastIntervalSeconds() { return abilityCastIntervalSeconds; }

    public boolean isPullEnabled() { return pullEnabled; }
    public double getPullHorizontalStrength() { return pullHorizontalStrength; }
    public double getPullVerticalBoost() { return pullVerticalBoost; }
    public double getPullDamage() { return pullDamage; }
    public int getPullSlownessTicks() { return pullSlownessTicks; }

    public boolean isPushEnabled() { return pushEnabled; }
    public double getPushHorizontalStrength() { return pushHorizontalStrength; }
    public double getPushVerticalBoost() { return pushVerticalBoost; }
    public double getPushDamage() { return pushDamage; }

    public boolean isGatherEnabled() { return gatherEnabled; }
    public double getGatherDistanceInFront() { return gatherDistanceInFront; }
    public double getGatherDamage() { return gatherDamage; }
    public int getGatherSlownessTicks() { return gatherSlownessTicks; }

    public String getCurrencyName() { return currencyName; }
    public boolean isUsePlayerPointsApi() { return usePlayerPointsApi; }
    public String getFallbackCommand() { return fallbackCommand; }
    public int getRewardFirstPlace() { return rewardFirstPlace; }
    public int getRewardSecondPlace() { return rewardSecondPlace; }
    public int getRewardThirdPlace() { return rewardThirdPlace; }

    public String getExcavationVillagerName() { return excavationVillagerName; }
    public String getExcavationVillagerWaitingName() { return excavationVillagerWaitingName; }
    public double getExcavationVillagerScale() { return excavationVillagerScale; }
    public int getExcavationBrushIntervalSeconds() { return excavationBrushIntervalSeconds; }
    public double getExcavationBrushHandoutRadius() { return excavationBrushHandoutRadius; }
    public double getExcavationBrushRemoveDistance() { return excavationBrushRemoveDistance; }

    public boolean isSummonEnabled() { return summonEnabled; }
    public String getSummonWorldName() { return summonWorldName; }
    public int getSummonWaitSeconds() { return summonWaitSeconds; }
    public double getSummonPlayerRadius() { return summonPlayerRadius; }
    public int getSummonIdleNoPlayersSeconds() { return summonIdleNoPlayersSeconds; }
    public int getSummonIdleNoDamageSeconds() { return summonIdleNoDamageSeconds; }
    public int getSummonBossTimeoutSeconds() { return summonBossTimeoutSeconds; }
    public String getSummonTimeoutMessage() { return summonTimeoutMessage; }
    public boolean isSummonDropAltarOnFail() { return summonDropAltarOnFail; }
    public String getSummonAltarBlock() { return summonAltarBlock; }
    public String getSummonPylonBlock1() { return summonPylonBlock1; }
    public String getSummonPylonBlock2() { return summonPylonBlock2; }
    public String getSummonPylonBlock3() { return summonPylonBlock3; }
    public String getSummonPylonBlock4() { return summonPylonBlock4; }

    /**
     * Ивент «Вторжение Пришельцев» (v1.20.0): кастомный босс-пришелец с кастомной
     * текстурой, малые пришельцы-приспешники и 4 сундука с ресурсами после убийства.
     */
    private void loadAlienConfig(Config cfg) {
        this.alienEnabled = cfg.getBoolean("alien.enabled", true);
        this.alienDurationMinutes = Math.max(1, cfg.getInt("alien.duration-minutes", 15));
        this.alienProtectionRadius = Math.max(6, cfg.getInt("alien.protection-radius", 13));

        this.alienBossType = "minecraft:vindicator";
        this.alienBossName = ColorUtil.color(cfg.getString("alien.boss-name",
                "&5&lПришелец-Владыка &8[&d%hp%&7/&d%max_hp% ❤&8]"));
        this.alienBossHealth = Math.max(50.0, cfg.getDouble("alien.boss-health", 12000.0));
        this.alienBossDamage = Math.max(1.0, cfg.getDouble("alien.boss-damage", 18.0));
        this.alienBossScale = 1.12;
        this.alienBossMovementSpeed = Math.max(0.05, cfg.getDouble("alien.boss-movement-speed", 0.32));
        this.alienBossKnockbackResistance = Math.min(1.0, Math.max(0.0, cfg.getDouble("alien.boss-knockback-resistance", 1.0)));
        this.alienBossChaseRange = Math.max(5.0, cfg.getDouble("alien.boss-chase-range", 25.0));
        this.alienBossArmorEnabled = cfg.getBoolean("alien.boss-armor", false);
        this.alienBossWeapon = material(cfg.getString("alien.boss-weapon", "AIR"), "minecraft:air");

        ConfigSection minions = section(cfg, "alien.minions");
        this.alienMinionsEnabled = minions == null || minions.getBoolean("enabled", true);
        this.alienMinionType = "minecraft:vindicator";
        this.alienMinionName = ColorUtil.color(minions != null ? minions.getString("name",
                "&a&lМалый пришелец &7[%hp% ❤]") : "&a&lМалый пришелец &7[%hp% ❤]");
        this.alienMinionHealth = minions != null ? Math.max(1.0, minions.getDouble("health", 120.0)) : 120.0;
        this.alienMinionDamage = minions != null ? Math.max(0.0, minions.getDouble("damage", 12.0)) : 12.0;
        this.alienMinionScale = 0.65;
        this.alienMinionWeapon = material(minions != null ? minions.getString("weapon", "AIR") : "AIR", "minecraft:air");
        this.alienMinionIntervalSeconds = minions != null ? Math.max(20, minions.getInt("interval-seconds", 25)) : 25;
        this.alienMinionCountPerWave = minions != null ? Math.max(1, Math.min(2, minions.getInt("count-per-wave", 2))) : 2;
        this.alienMaxActiveAlienMinions = minions != null ? Math.max(1, Math.min(4, minions.getInt("max-active", 4))) : 4;
        this.alienMinionTriggerRadius = minions != null ? Math.max(4.0, minions.getDouble("trigger-radius", 20.0)) : 20.0;

        this.alienAbilityIntervalSeconds = Math.max(3, cfg.getInt("alien.ability-interval-seconds", 14));

        ConfigSection ufo = section(cfg, "alien.ufo");
        this.alienUfoEnabled = false;
        this.alienUfoType = remapAlienUfo(entityType(ufo != null ? ufo.getString("type", "GHAST") : "GHAST", "minecraft:ghast"));
        this.alienUfoHeight = ufo != null ? Math.max(3.0, ufo.getDouble("height", 10.0)) : 10.0;
        this.alienUfoScale = 0.45;

        ConfigSection chests = section(cfg, "alien.chests");
        this.alienChestsEnabled = chests == null || chests.getBoolean("enabled", true);
        this.alienChestItemsPerChest = chests != null ? Math.max(1, chests.getInt("rolls-per-chest", 8)) : 8;
        this.alienChestLootSeconds = toInt(cfg.get("alien.chests.loot-time-seconds"), 180);
        this.alienChestOffsets.clear();
        if (chests != null) {
            for (String raw : chests.getStringList("offsets")) {
                int[] xyz = parseOffsets(raw);
                if (xyz != null) {
                    this.alienChestOffsets.add(xyz);
                }
            }
        }
        if (this.alienChestOffsets.isEmpty()) {
            this.alienChestOffsets.add(new int[]{0, 2, 9});
            this.alienChestOffsets.add(new int[]{9, 2, 0});
            this.alienChestOffsets.add(new int[]{0, 2, -9});
            this.alienChestOffsets.add(new int[]{-9, 2, 0});
        }
        this.alienChestBaseLoot.clear();
        if (chests != null) {
            ConfigSection baseLootSec = section(chests, "base-loot");
            if (baseLootSec != null) {
                for (String key : baseLootSec.getKeys(false)) {
                    ConfigSection itemSec = section(baseLootSec, key);
                    if (itemSec == null) continue;
                    String mat = material(itemSec.getString("material", "IRON_INGOT"), "minecraft:iron_ingot");
                    int min = Math.max(1, itemSec.getInt("min", 1));
                    int max = Math.max(min, itemSec.getInt("max", min));
                    String name = itemSec.getString("name") != null ? ColorUtil.color(itemSec.getString("name")) : null;
                    List<String> lore = new ArrayList<>();
                    for (String loreLine : itemSec.getStringList("lore")) {
                        lore.add(ColorUtil.color(loreLine));
                    }
                    this.alienChestBaseLoot.add(new AlienLootItem(key, mat, min, max, 100.0, false, name, lore, Map.of()));
                }
            }
        }
        if (this.alienChestBaseLoot.isEmpty()) {
            this.alienChestBaseLoot.add(new AlienLootItem("iron", "minecraft:iron_ingot", 3, 6, 100.0, false, null, List.of(), Map.of()));
            this.alienChestBaseLoot.add(new AlienLootItem("gold", "minecraft:gold_ingot", 2, 4, 100.0, false, null, List.of(), Map.of()));
            this.alienChestBaseLoot.add(new AlienLootItem("emerald", "minecraft:emerald", 2, 4, 100.0, false, null, List.of(), Map.of()));
            this.alienChestBaseLoot.add(new AlienLootItem("diamond", "minecraft:diamond", 1, 2, 100.0, false, null, List.of(), Map.of()));
        }
        this.alienChestLoot.clear();
        if (chests != null) {
            ConfigSection lootSec = section(chests, "loot");
            if (lootSec != null) {
                for (String key : lootSec.getKeys(false)) {
                    ConfigSection itemSec = section(lootSec, key);
                    if (itemSec == null) continue;
                    String mat = material(itemSec.getString("material", "DIAMOND"), "minecraft:diamond");
                    if (mat == null || Ids.isAir(mat)) continue;
                    int min = Math.max(1, itemSec.getInt("min", 1));
                    int max = Math.max(min, itemSec.getInt("max", min));
                    double chance = Math.max(0.0, Math.min(100.0, itemSec.getDouble("chance", 25.0)));
                    boolean rare = itemSec.getBoolean("rare", false);
                    String name = itemSec.getString("name") != null ? ColorUtil.color(itemSec.getString("name")) : null;
                    List<String> lore = new ArrayList<>();
                    for (String loreLine : itemSec.getStringList("lore")) {
                        lore.add(ColorUtil.color(loreLine));
                    }
                    this.alienChestLoot.add(new AlienLootItem(key, mat, min, max, chance, rare, name, lore, ru.geyserevent.util.LootStacks.readEnchants(itemSec.get("enchants"))));
                }
            }
        }
        if (fillOrMergeVanilla(cfg, "alien.chests.loot", this.alienChestLoot, VanillaEventLoot.epic())) {
            plugin.saveConfig();
        }

        this.alienRewardsEnabled = cfg.getBoolean("alien.rewards.enabled", true);
        this.alienSpawnLines.clear();
        for (String line : cfg.getStringList("alien.messages.spawn")) {
            this.alienSpawnLines.add(ColorUtil.color(line));
        }
        if (this.alienSpawnLines.isEmpty()) {
            this.alienSpawnLines.add(ColorUtil.color(
                    "&e┼ &#34D711Вторжение Пришельцев &fна карте!"));
            this.alienSpawnLines.add(ColorUtil.color(
                    "&e┠ &fНа посадочной площади появился Пришелец-Владыка &8(&d%hp% ❤&8)"));
            this.alienSpawnLines.add(ColorUtil.color(
                    "&e┠ &fУбейте его — откроются 4 сундука с ресурсами"));
            this.alienSpawnLines.add(ColorUtil.color(
                    "&e┠ &fКоординаты: &#E0C912%x% %y% %z%"));
        }
        this.alienDefeatedLines.clear();
        for (String line : cfg.getStringList("alien.messages.defeated")) {
            this.alienDefeatedLines.add(ColorUtil.color(line));
        }
        if (this.alienDefeatedLines.isEmpty()) {
            this.alienDefeatedLines.add(ColorUtil.color(
                    "&e┼ &#34D711Пришелец-Владыка повержен! &fЭкипаж судна открыл хранилища."));
        }
        this.alienChestsLine = ColorUtil.color(cfg.getString("alien.messages.chests",
                "&e┼ &#34D711Пришелец повержен! &fОткрылись 4 сундука с ресурсами — ищите их на пьедесталах!"));
        this.alienTimeoutLine = ColorUtil.color(cfg.getString("alien.messages.timeout",
                "&e┼ &cПришелец вернулся на корабль — его не успели убить!"));
        this.alienDelayActiveLines.clear();
        for (String line : cfg.getStringList("alien.messages.delay-active")) {
            this.alienDelayActiveLines.add(ColorUtil.color(line));
        }
        if (this.alienDelayActiveLines.isEmpty()) {
            this.alienDelayActiveLines.add(ColorUtil.color(
                    "&e┼ &#34D711Вторжение Пришельцев &fактивно на карте."));
            this.alienDelayActiveLines.add(ColorUtil.color(
                    "&e┠ &fЗдоровье пришельца: &c%hp%/%max_hp% ❤"));
            this.alienDelayActiveLines.add(ColorUtil.color(
                    "&e┠ &fДо конца ивента: &#E0C912%remaining%"));
            this.alienDelayActiveLines.add(ColorUtil.color(
                    "&e┠ &fКоординаты: &#E0C912%x% %y% %z%"));
        }
    }

    private static String NetheriteIngot() {
        String mat = Ids.id("NETHERITE_INGOT");
        return mat != null ? mat : "minecraft:diamond";
    }

    /** Смещение «x y z» из конфига; null — если строка битая. */
    private static int[] parseOffsets(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String[] parts = raw.trim().split("[ ,;]+");
        if (parts.length < 3) {
            return null;
        }
        try {
            return new int[]{Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2])};
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String entityType(String raw, String fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Ids.id(raw);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    private static String remapAlienUfo(String type) {
        if ("minecraft:vindicator".equals(type) || "minecraft:evoker".equals(type) || "minecraft:armor_stand".equals(type)) {
            return "minecraft:ghast";
        }
        return type == null ? "minecraft:ghast" : type;
    }

    private static int toInt(Object obj, int def) {
        if (obj instanceof Number num) {
            return num.intValue();
        }
        try {
            return Integer.parseInt(String.valueOf(obj));
        } catch (Exception ex) {
            return def;
        }
    }

    public boolean isAlienEnabled() { return alienEnabled; }
    public int getAlienDurationMinutes() { return alienDurationMinutes; }
    public int getAlienProtectionRadius() { return alienProtectionRadius; }
    public String getAlienBossType() { return alienBossType; }
    public String getAlienBossName() { return alienBossName; }
    public double getAlienBossHealth() { return alienBossHealth; }
    public double getAlienBossDamage() { return alienBossDamage; }
    public double getAlienBossScale() { return alienBossScale; }
    public double getAlienBossMovementSpeed() { return alienBossMovementSpeed; }
    public double getAlienBossKnockbackResistance() { return alienBossKnockbackResistance; }
    public double getAlienBossChaseRange() { return alienBossChaseRange; }
    public String getAlienBossWeapon() { return alienBossWeapon; }
    public boolean isAlienBossArmorEnabled() { return alienBossArmorEnabled; }
    public boolean isAlienMinionsEnabled() { return alienMinionsEnabled; }
    public String getAlienMinionType() { return alienMinionType; }
    public String getAlienMinionName() { return alienMinionName; }
    public double getAlienMinionHealth() { return alienMinionHealth; }
    public double getAlienMinionDamage() { return alienMinionDamage; }
    public double getAlienMinionScale() { return alienMinionScale; }
    public String getAlienMinionWeapon() { return alienMinionWeapon; }
    public int getAlienMinionIntervalSeconds() { return alienMinionIntervalSeconds; }
    public int getAlienMinionCountPerWave() { return alienMinionCountPerWave; }
    public int getAlienMaxActiveAlienMinions() { return alienMaxActiveAlienMinions; }
    public double getAlienMinionTriggerRadius() { return alienMinionTriggerRadius; }
    public int getAlienAbilityIntervalSeconds() { return alienAbilityIntervalSeconds; }
    public boolean isAlienUfoEnabled() { return alienUfoEnabled; }
    public String getAlienUfoType() { return alienUfoType; }
    public double getAlienUfoHeight() { return alienUfoHeight; }
    public double getAlienUfoScale() { return alienUfoScale; }
    public boolean isAlienChestsEnabled() { return alienChestsEnabled; }
    public int getAlienChestItemsPerChest() { return alienChestItemsPerChest; }
    public int getAlienChestLootSeconds() { return alienChestLootSeconds; }
    public List<int[]> getAlienChestOffsets() { return alienChestOffsets; }
    public List<AlienLootItem> getAlienChestLoot() { return alienChestLoot; }
    public List<AlienLootItem> getAlienChestBaseLoot() { return alienChestBaseLoot; }
    public boolean isAlienRewardsEnabled() { return alienRewardsEnabled; }
    public List<String> getAlienSpawnLines() { return alienSpawnLines; }
    public List<String> getAlienDelayActiveLines() { return alienDelayActiveLines; }
    public List<String> getAlienDefeatedLines() { return alienDefeatedLines; }
    public String getAlienChestsLine() { return alienChestsLine; }
    public String getAlienTimeoutLine() { return alienTimeoutLine; }
    public List<AlienLootItem> getSkibidiLoot() { return skibidiLoot; }
    public List<AlienLootItem> getWindLoot() { return windLoot; }
    public List<AlienLootItem> getWindLoot(String tier) {
        return windLootTiers.getOrDefault(tier == null ? "" : tier.toLowerCase(Locale.ROOT), List.of());
    }
    public List<AlienLootItem> getRonaldoLoot() { return ronaldoLoot; }
    public List<AlienLootItem> getNewyearLoot(String tier) {
        return newyearLootTiers.getOrDefault(tier == null ? "" : tier.toLowerCase(Locale.ROOT), List.of());
    }

    private void loadSkibidiLoot(Config cfg) {
        this.skibidiLoot.clear();
        this.skibidiLoot.addAll(readChanceLoot(section(cfg, "skibidi.loot")));
        if (fillOrMergeVanilla(cfg, "skibidi.loot", this.skibidiLoot, VanillaEventLoot.epic())) {
            plugin.saveConfig();
        }
    }

    private void loadWindLoot(Config cfg) {
        this.windLoot.clear();
        this.windLootTiers.clear();
        ConfigSection loot = section(cfg, "wind.loot");
        boolean tiered = loot != null && (loot.isSection("common")
                || loot.isSection("rare")
                || loot.isSection("epic")
                || loot.isSection("legendary"));
        boolean wrote = false;
        if (tiered) {
            for (String tier : List.of("common", "rare", "epic", "legendary")) {
                List<AlienLootItem> items = new ArrayList<>(readChanceLoot(section(loot, tier)));
                if (fillOrMergeVanilla(cfg, "wind.loot." + tier, items, VanillaEventLoot.fourTier(tier))) {
                    wrote = true;
                }
                this.windLootTiers.put(tier, items);
                this.windLoot.addAll(items);
            }
        } else {
            List<AlienLootItem> items = new ArrayList<>(readChanceLoot(loot));
            if (fillOrMergeVanilla(cfg, "wind.loot", items, VanillaEventLoot.epic())) {
                wrote = true;
            }
            this.windLootTiers.put("common", items);
            this.windLoot.addAll(items);
        }
        if (wrote) {
            plugin.saveConfig();
        }
    }

    private void loadNewyearLoot(Config cfg) {
        this.newyearLootTiers.clear();
        ConfigSection loot = section(cfg, "newyear.loot");
        if (loot != null) {
            for (String tier : List.of("common", "rare", "epic", "legendary")) {
                this.newyearLootTiers.put(tier, new ArrayList<>(readChanceLoot(section(loot, tier))));
            }
        }
        boolean wrote = false;
        for (String tier : List.of("common", "rare", "epic", "legendary")) {
            List<AlienLootItem> items = new ArrayList<>(this.newyearLootTiers.getOrDefault(tier, List.of()));
            if (fillOrMergeVanilla(cfg, "newyear.loot." + tier, items, VanillaEventLoot.fourTier(tier))) {
                wrote = true;
            }
            this.newyearLootTiers.put(tier, items);
        }
        if (wrote) {
            plugin.saveConfig();
        }
    }

    private void loadRonaldoLoot(Config cfg) {
        this.ronaldoLoot.clear();
        this.ronaldoLoot.addAll(readChanceLoot(section(cfg, "ronaldo.loot")));
        if (fillOrMergeVanilla(cfg, "ronaldo.loot", this.ronaldoLoot, VanillaEventLoot.epic())) {
            plugin.saveConfig();
        }
    }

    private boolean fillOrMergeVanilla(Config cfg, String path, List<AlienLootItem> current, List<VanillaEventLoot.Entry> vanilla) {
        boolean stripped = false;
        List<AlienLootItem> kept = new ArrayList<>();
        for (AlienLootItem item : current) {
            boolean seed = VanillaEventLoot.isPluginSeedKey(item.key());
            boolean junk = VanillaEventLoot.isStarterJunk(item.material());
            if (seed || junk) {
                cfg.set(path + "." + item.key(), null);
                stripped = true;
                continue;
            }
            kept.add(item);
        }
        current.clear();
        current.addAll(kept);
        if (current.isEmpty()) {
            current.addAll(seedVanillaSection(cfg, path, vanilla));
            return true;
        }
        return mergeVanillaSection(cfg, path, current, vanilla) || stripped;
    }

    private List<AlienLootItem> seedVanillaSection(Config cfg, String path, List<VanillaEventLoot.Entry> entries) {
        List<AlienLootItem> list = new ArrayList<>();
        int i = 0;
        for (VanillaEventLoot.Entry entry : entries) {
            i++;
            appendVanillaItem(cfg, path, "v" + i, entry, list);
        }
        return list;
    }

    private boolean mergeVanillaSection(Config cfg, String path, List<AlienLootItem> current, List<VanillaEventLoot.Entry> vanilla) {
        Set<String> have = new HashSet<>();
        for (AlienLootItem item : current) {
            if (item.customItem() != null && !Ids.isAir(item.customItem().getId())) {
                have.add(VanillaEventLoot.signature(item.customItem()));
            } else if (item.material() != null) {
                have.add(Ids.bukkitName(item.material()));
            }
        }
        boolean wrote = false;
        int i = 0;
        for (VanillaEventLoot.Entry entry : vanilla) {
            if (current.size() >= VanillaEventLoot.MAX_SLOTS) {
                break;
            }
            String sign = VanillaEventLoot.signature(entry.item());
            if (sign.isEmpty() || have.contains(sign)) {
                continue;
            }
            i++;
            String mat = entry.item().getId();
            appendVanillaItem(cfg, path, "g_" + Ids.bukkitName(mat).toLowerCase(Locale.ROOT) + "_" + i, entry, current);
            have.add(sign);
            wrote = true;
        }
        return wrote;
    }

    private void appendVanillaItem(Config cfg, String path, String key, VanillaEventLoot.Entry entry, List<AlienLootItem> list) {
        Item stack = entry.item().clone();
        int amount = Math.max(1, stack.getCount());
        cfg.set(path + "." + key + ".material", Ids.bukkitName(stack.getId()));
        cfg.set(path + "." + key + ".min", amount);
        cfg.set(path + "." + key + ".max", amount);
        cfg.set(path + "." + key + ".chance", entry.chance());
        list.add(new AlienLootItem(key, stack.getId(), amount, amount, entry.chance(), false, null, List.of(), Map.of(), stack));
    }

    private List<AlienLootItem> readChanceLoot(ConfigSection lootSec) {
        List<AlienLootItem> list = new ArrayList<>();
        if (lootSec == null) {
            return list;
        }
        for (String key : lootSec.getKeys(false)) {
            ConfigSection itemSec = section(lootSec, key);
            if (itemSec == null) {
                continue;
            }
            Item custom = null;
            String mat = material(itemSec.getString("material", "IRON_INGOT"), "minecraft:iron_ingot");
            if (Ids.isAir(mat)) {
                continue;
            }
            int min = Math.max(1, itemSec.getInt("min", 1));
            int max = Math.max(min, itemSec.getInt("max", min));
            double chance = Math.max(0.0, Math.min(100.0, itemSec.getDouble("chance", 25.0)));
            boolean rare = itemSec.getBoolean("rare", false);
            String name = itemSec.getString("name") != null ? ColorUtil.color(itemSec.getString("name")) : null;
            List<String> lore = new ArrayList<>();
            for (String loreLine : itemSec.getStringList("lore")) {
                lore.add(ColorUtil.color(loreLine));
            }
            Map<String, Integer> enchants = ru.geyserevent.util.LootStacks.readEnchants(itemSec.get("enchants"));
            list.add(new AlienLootItem(key, mat, min, max, chance, rare, name, lore, enchants, custom));
        }
        return list;
    }

    /** Материал из конфига: если ошиблись названием — берём запасной вариант. */
    private static String material(String raw, String fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Ids.id(raw);
        } catch (IllegalArgumentException ex) {
            return fallback;
        }
    }

    public boolean isNpcsIgnoreInvisibility() { return npcsIgnoreInvisibility; }

    public boolean isNpcsStripInvisibilityInEvents() { return npcsStripInvisibilityInEvents; }

    public boolean isNpcsStripInvisibilityInMine() { return npcsStripInvisibilityInMine; }


    public String getPrefix() { return prefix; }
    public String getMsgOnlyBedrock() { return msgOnlyBedrock; }
    public String getMsgPortalNoTeleport() { return msgPortalNoTeleport; }
    public String getMsgRegionProtected() { return msgRegionProtected; }
    public List<String> getSpawnBroadcastLines() { return spawnBroadcastLines; }
    public List<String> getExcavationSpawnBroadcastLines() { return excavationSpawnBroadcastLines; }
    public List<String> getCauldronSpawnBroadcastLines() { return cauldronSpawnBroadcastLines; }
    public List<String> getDelayWaitingLines() { return delayWaitingLines; }
    public List<String> getDelayActiveLines() { return delayActiveLines; }
    public List<String> getExcavationDelayActiveLines() { return excavationDelayActiveLines; }
    public List<String> getCauldronDelayActiveLines() { return cauldronDelayActiveLines; }
}
