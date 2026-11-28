package ru.geyserevent.boss;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.Server;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Sound;
import org.powernukkitx.item.enchantment.Enchantment;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.Player;
import org.powernukkitx.math.Vector3;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.config.PluginConfig;
import ru.geyserevent.util.ColorUtil;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Контроллер способностей Большого Брутального Пиглина и его приспешников.
 * - Способности действуют в радиусе 15 блоков от босса.
 * - Приспешники появляются только когда игрок подходит ближе чем на 20 блоков (без сообщений в чат).
 */
public class BossAbilityController {

    private final GeyserEventPlugin plugin;
    private final NamespacedKey minionKey;
    private final List<UUID> activeMinions = new ArrayList<>();
    private int rotationIndex = 0;

    public BossAbilityController(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        this.minionKey = new NamespacedKey(plugin, "rift_minion");
    }

    public void castNextRotationAbility(EntityLiving boss) {
        if (boss == null || boss.isDead() || !boss.isValid()) {
            return;
        }
        PluginConfig cfg = plugin.getPluginConfig();
        List<BossAbilityType> enabled = new ArrayList<>();
        if (cfg.isPullEnabled()) enabled.add(BossAbilityType.PULL);
        if (cfg.isPushEnabled()) enabled.add(BossAbilityType.PUSH);
        if (cfg.isGatherEnabled()) enabled.add(BossAbilityType.GATHER);

        if (enabled.isEmpty()) {
            return;
        }

        List<Player> targets = getTargetPlayersInRadius(boss.getLocation(), cfg.getAbilityRadius());
        if (targets.isEmpty()) {
            return;
        }

        BossAbilityType chosen = enabled.get(rotationIndex % enabled.size());
        rotationIndex = (rotationIndex + 1) % enabled.size();
        executeAbility(boss, chosen);
    }

    public int executeAbility(EntityLiving boss, BossAbilityType type) {
        if (boss == null || boss.isDead() || !boss.isValid()) {
            return 0;
        }
        return switch (type) {
            case PULL -> castPullAbility(boss);
            case PUSH -> castPushAbility(boss);
            case GATHER -> castGatherAllAbility(boss);
            case SUMMON_MINIONS -> summonMinions(boss, true);
        };
    }

    /**
     * 1. СПОСОБНОСТЬ: ПРИТЯГИВАНИЕ (в радиусе 15 блоков от босса).
     */
    public int castPullAbility(EntityLiving boss) {
        PluginConfig cfg = plugin.getPluginConfig();
        Location bossLoc = boss.getLocation();
        Level world = bossLoc.getLevel();
        if (world == null) {
            return 0;
        }

        List<Player> targets = getTargetPlayersInRadius(bossLoc, cfg.getAbilityRadius());
        if (targets.isEmpty()) {
            return 0;
        }

        boss.swingMainHand();
        Pnx.play(bossLoc, Sound.ENTITY_PIGLIN_BRUTE_ANGRY);
        Pnx.play(bossLoc, Sound.BLOCK_CHAIN_BREAK);
        // FPS-оптимизация (v1.20.3): 22 -> 12 частиц
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, bossLoc.clone().add(0, 1.2, 0), 12, 0.8, 0.8, 0.8, 0.08);

        double horizStrength = cfg.getPullHorizontalStrength();
        double vertBoost = cfg.getPullVerticalBoost();
        double damage = cfg.getPullDamage();
        int slowTicks = cfg.getPullSlownessTicks();

        for (Player target : targets) {
            Location playerLoc = target.getLocation();
            drawParticleLineForPlayer(target, bossLoc.clone().add(0, 1.3, 0), playerLoc.clone().add(0, 1.0, 0), Particle.SOUL_FIRE_FLAME, 0.7);

            Vector toBoss = bossLoc.toVector().subtract(playerLoc.toVector());
            toBoss.setY(0);
            if (toBoss.lengthSquared() > 0.01) {
                toBoss.normalize().multiply(horizStrength);
            }
            toBoss.setY(vertBoost);
            target.setVelocity(toBoss);

            if (damage > 0) {
                target.damage(damage);
            }
            if (slowTicks > 0) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowTicks, 1, false, false, true));
            }
            Pnx.play(playerLoc, Sound.ITEM_TRIDENT_RIPTIDE_3);
            sendActionBar(target, "§6§l⚡ §eБосс притянул вас к себе!");
        }

        return targets.size();
    }

    /**
     * 2. СПОСОБНОСТЬ: ОТТАЛКИВАНИЕ (в радиусе 15 блоков от босса).
     */
    public int castPushAbility(EntityLiving boss) {
        PluginConfig cfg = plugin.getPluginConfig();
        Location bossLoc = boss.getLocation();
        Level world = bossLoc.getLevel();
        if (world == null) {
            return 0;
        }

        List<Player> targets = getTargetPlayersInRadius(bossLoc, cfg.getAbilityRadius());
        if (targets.isEmpty()) {
            return 0;
        }

        boss.swingMainHand();
        Pnx.play(bossLoc, Sound.ENTITY_GENERIC_EXPLODE);
        Pnx.play(bossLoc, Sound.ENTITY_PIGLIN_BRUTE_ANGRY);

        spawnShockwaveRing(bossLoc.clone().add(0, 0.3, 0), Math.min(cfg.getAbilityRadius(), 15.0));

        double horizStrength = cfg.getPushHorizontalStrength();
        double vertBoost = cfg.getPushVerticalBoost();
        double damage = cfg.getPushDamage();

        for (Player target : targets) {
            Location playerLoc = target.getLocation();
            Vector fromBoss = playerLoc.toVector().subtract(bossLoc.toVector());
            fromBoss.setY(0);
            if (fromBoss.lengthSquared() < 0.01) {
                fromBoss = new Vector3(
                        ThreadLocalRandom.current().nextDouble(-1.0, 1.0),
                        0,
                        ThreadLocalRandom.current().nextDouble(-1.0, 1.0)
                );
            }
            fromBoss.normalize().multiply(horizStrength).setY(vertBoost);
            target.setVelocity(fromBoss);

            if (damage > 0) {
                target.damage(damage);
            }
            world.spawnParticle(Particle.LAVA, playerLoc.clone().add(0, 1.0, 0), 10, 0.3, 0.3, 0.3, 0.05);
            sendActionBar(target, "§c§l✦ §eУдарная волна отбросила вас!");
        }

        return targets.size();
    }

    /**
     * 3. СПОСОБНОСТЬ: СОБРАТЬ ВСЕХ В ОДНО МЕСТО (в радиусе 15 блоков от босса).
     */
    public int castGatherAllAbility(EntityLiving boss) {
        PluginConfig cfg = plugin.getPluginConfig();
        Location bossLoc = boss.getLocation();
        Level world = bossLoc.getLevel();
        if (world == null) {
            return 0;
        }

        List<Player> targets = getTargetPlayersInRadius(bossLoc, cfg.getAbilityRadius());
        if (targets.isEmpty()) {
            return 0;
        }

        boss.swingMainHand();

        Vector lookDir = bossLoc.getDirection().setY(0);
        if (lookDir.lengthSquared() < 0.01) {
            lookDir = new Vector3(0, 0, 1);
        } else {
            lookDir.normalize();
        }

        Location gatherPoint = bossLoc.clone().add(lookDir.multiply(cfg.getGatherDistanceInFront()));
        gatherPoint.setY(bossLoc.getY());
        if (gatherPoint.getBlock().getType().isSolid()) {
            gatherPoint.add(0, 1.0, 0);
            if (gatherPoint.getBlock().getType().isSolid()) {
                gatherPoint = bossLoc.clone().add(0, 0.2, 0);
            }
        }

        Pnx.play(gatherPoint, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE);
        Pnx.play(gatherPoint, Sound.ENTITY_ENDERMAN_TELEPORT);
        // FPS-оптимизация (v1.20.3): 40 -> 20, 20 -> 10
        world.spawnParticle(Particle.PORTAL, gatherPoint.clone().add(0, 1.0, 0), 20, 0.6, 0.8, 0.6, 0.35);
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, gatherPoint.clone().add(0, 0.5, 0), 10, 0.4, 0.4, 0.4, 0.04);

        double damage = cfg.getGatherDamage();
        int slowTicks = cfg.getGatherSlownessTicks();

        for (Player target : targets) {
            Location oldLoc = target.getLocation();
            drawParticleLineForPlayer(target, oldLoc.clone().add(0, 1.0, 0), gatherPoint.clone().add(0, 1.0, 0), Particle.PORTAL, 0.7);

            Location destination = gatherPoint.clone();
            destination.setYaw(oldLoc.getYaw());
            destination.setPitch(oldLoc.getPitch());

            target.teleport(destination);
            target.setVelocity(new Vector3(0, -0.15, 0));

            if (damage > 0) {
                target.damage(damage);
            }
            if (slowTicks > 0) {
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, slowTicks, 2, false, false, true));
            }
            Pnx.play(destination, Sound.BLOCK_RESPAWN_ANCHOR_SET_SPAWN);
            sendActionBar(target, "§d§l✦ §fБосс стянул всех в одну точку!");
        }

        if (boss instanceof Mob mob && !targets.isEmpty()) {
            mob.setTarget(targets.get(0));
        }

        return targets.size();
    }

    /**
     * 4. СПОСОБНОСТЬ: ПРИЗЫВ ПРИСПЕШНИКОВ.
     * Срабатывает ТОЛЬКО если хотя бы один игрок подошёл ближе чем на 20 блоков к боссу (или если вызвано админом force=true).
     * Никаких сообщений в чат не отправляется!
     */
    public int summonMinions(EntityLiving boss, boolean force) {
        PluginConfig cfg = plugin.getPluginConfig();
        if (!cfg.isMinionsEnabled() || boss == null || boss.isDead()) {
            return 0;
        }

        Location bossLoc = boss.getLocation();
        Level world = bossLoc.getLevel();
        if (world == null) {
            return 0;
        }

        // Проверяем наличие игроков ближе чем на 20 блоков от босса
        List<Player> playersWithin20 = getTargetPlayersInRadius(bossLoc, cfg.getMinionTriggerRadius());
        if (!force && playersWithin20.isEmpty()) {
            return 0;
        }

        cleanupDeadMinions();
        int currentCount = activeMinions.size();
        int maxAllowed = cfg.getMaxActiveMinions();
        if (currentCount >= maxAllowed) {
            return 0;
        }

        int toSpawn = Math.min(cfg.getMinionCountPerWave(), maxAllowed - currentCount);
        int spawned = 0;

        for (int i = 0; i < toSpawn; i++) {
            double angle = (2 * Math.PI * i) / toSpawn;
            double offsetX = Math.cos(angle) * 2.5;
            double offsetZ = Math.sin(angle) * 2.5;
            Location spawnLoc = bossLoc.clone().add(offsetX, 0.2, offsetZ);

            Entity entity = Pnx.spawn(spawnLoc, cfg.getMinionEntityType());
            if (entity instanceof EntityLiving minion) {
                configureMinion(minion, playersWithin20);
                activeMinions.add(minion.getUniqueId());
                // FPS-оптимизация (v1.20.3): 12->6, 8->4
                world.spawnParticle(Particle.FLAME, spawnLoc.clone().add(0, 1.0, 0), 6, 0.3, 0.5, 0.3, 0.05);
                world.spawnParticle(Particle.LARGE_SMOKE, spawnLoc.clone().add(0, 1.0, 0), 4, 0.3, 0.5, 0.3, 0.02);
                spawned++;
            }
        }

        if (spawned > 0) {
            Pnx.play(bossLoc, Sound.BLOCK_PORTAL_TRAVEL);
            Pnx.play(bossLoc, Sound.ENTITY_PIGLIN_BRUTE_ANGRY);
        }

        return spawned;
    }

    private void configureMinion(EntityLiving minion, List<Player> nearbyPlayers) {
        PluginConfig cfg = plugin.getPluginConfig();
        configureMinion(minion, nearbyPlayers, cfg.getMinionHealth(), cfg.getMinionDamage(),
                cfg.getMinionScale(), cfg.getMinionName(), cfg.getMinionWeaponMaterial());
    }

    /**
     * Настраивает приспешника с явными параметрами (используется и Разломом,
     * и ивентом «Вторжение Пришельцев», у которого свои мобы и статы).
     */
    private void configureMinion(EntityLiving minion, List<Player> nearbyPlayers, double health,
                                 double damage, double scale, String nameFormat, String weapon) {
        configureMinion(minion, nearbyPlayers, health, damage, scale, nameFormat, weapon, null);
    }

    private void configureMinion(EntityLiving minion, List<Player> nearbyPlayers, double health,
                                 double damage, double scale, String nameFormat, String weapon,
                                 NamespacedKey extraTag) {
        minion.getPersistentDataContainer().set(minionKey, PersistentDataType.BYTE, (byte) 1);
        if (extraTag != null) {
            minion.getPersistentDataContainer().set(extraTag, PersistentDataType.BYTE, (byte) 1);
        }
        minion.setRemoveWhenFarAway(false);
        minion.setNameTagVisible(true);

        if (minion instanceof PiglinAbstract piglin) {
            piglin.setImmuneToZombification(true);
            piglin.setAdult();
        }

        setEntityAttribute(minion, "MAX_HEALTH", "generic.max_health", health);
        minion.setHealth(Math.min(health, minion.getMaxHealth()));
        setEntityAttribute(minion, "ATTACK_DAMAGE", "generic.attack_damage", damage);
        applyEntityScale(minion, scale);
        if (nameFormat != null) {
            minion.setNameTag(ColorUtil.color(nameFormat.replace("%hp%",
                    String.valueOf((int) Math.ceil(minion.getHealth())))));
        }

        disarmIllager(minion);
        EntityEquipment equip = minion.getEquipment();
        if (equip != null && weapon != null && weapon != "minecraft:air") {
            Item item = Pnx.item(weapon);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setUnbreakable(true);
                item.setItemMeta(meta);
            }
            equip.setItemInMainHand(item);
            equip.setItemInMainHandDropChance(0.0f);
        }

        if (minion instanceof Mob mob && !nearbyPlayers.isEmpty()) {
            mob.setTarget(nearbyPlayers.get(ThreadLocalRandom.current().nextInt(nearbyPlayers.size())));
        }
    }

    /**
     * Спавнит «малого пришельца» (ивент «Вторжение Пришельцев»): регистрирует его
     * в общем списке приспешников, поэтому isMinion(), очистка и удаление работают как обычно.
     *
     * @return созданный моб или null, если тип нельзя заспавнить
     */
    public EntityLiving spawnAlienMinion(String type, Location loc, double health, double damage,
                                         double scale, String nameFormat, String weapon,
                                         List<Player> nearbyPlayers, NamespacedKey extraTag) {
        if (type == null || loc == null || loc.getLevel() == null) {
            return null;
        }
        Entity entity = loc.getLevel().spawnEntity(loc, type);
        if (!(entity instanceof EntityLiving minion)) {
            return null;
        }
        configureMinion(minion, nearbyPlayers, health, damage, scale, nameFormat, weapon, extraTag);
        if (weapon == null || weapon == "minecraft:air") {
            disarmIllager(minion);
            Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> {
                if (minion.isValid() && !minion.isDead()) {
                    disarmIllager(minion);
                }
            }, (int) 1L);
        }
        activeMinions.add(minion.getUniqueId());
        return minion;
    }

    /** Снимает топор/флаг рейда с виндicator — на Bedrock это рисуется поверх модели пришельца. */
    public static void disarmIllager(EntityLiving entity) {
        if (entity == null) {
            return;
        }
        if (entity instanceof Raider raider) {
            raider.setCanJoinRaid(false);
            raider.setPatrolLeader(false);
            raider.setPatrolTarget(null);
        }
        EntityEquipment equip = entity.getEquipment();
        if (equip == null) {
            return;
        }
        Item air = Pnx.item("minecraft:air");
        equip.setItemInMainHand(air);
        equip.setItemInOffHand(air);
        equip.setHelmet(air);
        equip.setChestplate(air);
        equip.setLeggings(air);
        equip.setBoots(air);
        equip.setItemInMainHandDropChance(0.0f);
        equip.setItemInOffHandDropChance(0.0f);
        equip.setHelmetDropChance(0.0f);
        equip.setChestplateDropChance(0.0f);
        equip.setLeggingsDropChance(0.0f);
        equip.setBootsDropChance(0.0f);
    }

    public void updateMinionName(EntityLiving minion) {
        if (minion == null || minion.isDead()) {
            return;
        }
        String raw = plugin.getPluginConfig().getMinionName()
                .replace("%hp%", String.valueOf((int) Math.ceil(minion.getHealth())));
        minion.setNameTag(ColorUtil.color(raw));
    }

    public boolean isMinion(Entity entity) {
        if (entity == null) {
            return false;
        }
        return entity.getPersistentDataContainer().has(minionKey, PersistentDataType.BYTE);
    }

    public void cleanupDeadMinions() {
        Iterator<UUID> it = activeMinions.iterator();
        while (it.hasNext()) {
            UUID uuid = it.next();
            Entity entity = Bukkit.getEntity(uuid);
            if (entity == null || entity.isDead() || !entity.isValid()) {
                it.remove();
            }
        }
    }

    public void removeAllMinions() {
        for (UUID uuid : activeMinions) {
            Entity entity = Bukkit.getEntity(uuid);
            if (entity != null && entity.isValid()) {
                entity.remove();
            }
        }
        activeMinions.clear();
    }

    public int getActiveMinionCount() {
        cleanupDeadMinions();
        return activeMinions.size();
    }

    public List<Player> getTargetPlayersInRadius(Location center, double radius) {
        List<Player> list = new ArrayList<>();
        Level world = center.getLevel();
        if (world == null) {
            return list;
        }
        double radiusSq = radius * radius;
        for (Player player : world.getPlayers()) {
            if (player.isDead() || !player.isValid()) {
                continue;
            }
            GameMode gm = player.getGamemode();
            if (gm == Player.CREATIVE || gm == Player.SPECTATOR) {
                continue;
            }
            if (!plugin.getBedrockService().canParticipate(player)) {
                continue;
            }
            if (player.getLocation().distanceSquared(center) <= radiusSq) {
                list.add(player);
            }
        }
        return list;
    }

    /**
     * Невидимость НЕ работает на НПС «Адского Разлома».
     *
     * <p>Ванильный ИИ мобов физически не может навестись на игрока с зельем
     * невидимости, поэтому цель Боссу и Приспешникам выставляется принудительно
     * вручную — они всегда видят и атакуют ближайшего игрока.</p>
     */
    public void forceTargetPlayers(EntityLiving boss) {
        if (!plugin.getPluginConfig().isNpcsIgnoreInvisibility()) {
            return;
        }
        if (boss == null || boss.isDead() || !boss.isValid()) {
            return;
        }

        // Сам Босс тоже не должен становиться невидимым (сплэш/остаточные зелья)
        boss.removePotionEffect(PotionEffectType.INVISIBILITY);

        if (activeMinions.isEmpty()) {
            ensureMobTarget(boss, boss.getLocation(), Math.max(
                    plugin.getPluginConfig().getAbilityRadius(),
                    plugin.getPluginConfig().getMinionTriggerRadius()));
            return;
        }

        // Оптимизация: список кандидатов собираем ОДИН раз на все мобы (босс + приспешники),
        // вместо того чтобы перебирать игроков мира заново для каждого моба.
        PluginConfig cfg = plugin.getPluginConfig();
        double bossRadius = Math.max(cfg.getAbilityRadius(), cfg.getMinionTriggerRadius());
        List<Player> candidates = getTargetPlayersInRadius(boss.getLocation(), bossRadius);
        if (!candidates.isEmpty()) {
            ensureMobTarget(boss, candidates);
        }

        for (UUID uuid : activeMinions) {
            Entity entity = Bukkit.getEntity(uuid);
            if (!(entity instanceof EntityLiving minion) || minion.isDead() || !minion.isValid()) {
                continue;
            }
            minion.removePotionEffect(PotionEffectType.INVISIBILITY);
            if (!candidates.isEmpty()) {
                ensureMobTarget(minion, candidates);
            }
        }
    }

    /**
     * Выставляет мобу цель — ближайшего игрока (невидимого включительно).
     * Если у моба уже есть живая цель-игрок, она не меняется.
     */
    private void ensureMobTarget(EntityLiving mob, List<Player> players) {
        if (!(mob instanceof Mob bukkitMob)) {
            return;
        }
        EntityLiving current = bukkitMob.getTarget();
        if (current != null && current.isValid() && !current.isDead() && current instanceof Player) {
            // У моба уже есть живая цель-игрок (даже если он невидим — бей его!)
            return;
        }
        Player closest = null;
        double closestDistanceSq = Double.MAX_VALUE;
        Location mobLocation = mob.getLocation();
        for (Player player : players) {
            double distanceSq = player.getLocation().distanceSquared(mobLocation);
            if (distanceSq < closestDistanceSq) {
                closestDistanceSq = distanceSq;
                closest = player;
            }
        }
        if (closest != null && bukkitMob.getTarget() != closest) {
            bukkitMob.setTarget(closest);
        }
    }

    /**
     * Быстрый вариант для случая «приспешников нет»: ищет ближайшего игрока без
     * создания промежуточных списков.
     */
    private void ensureMobTarget(EntityLiving mob, Location center, double radius) {
        if (!(mob instanceof Mob bukkitMob)) {
            return;
        }
        EntityLiving current = bukkitMob.getTarget();
        if (current != null && current.isValid() && !current.isDead() && current instanceof Player) {
            return;
        }
        List<Player> players = getTargetPlayersInRadius(center, radius);
        if (players.isEmpty()) {
            return;
        }
        ensureMobTarget(mob, players);
    }

    private void drawParticleLine(Location start, Location end, Particle particle, double step) {
        // step уже подобран вызывающим кодом (0.7 — оптимально по FPS для Bedrock)
        Level world = start.getLevel();
        if (world == null || !world.equals(end.getLevel())) {
            return;
        }
        double distance = start.distance(end);
        if (distance <= 0.1) {
            return;
        }
        Vector dir = end.toVector().subtract(start.toVector()).normalize().multiply(step);
        Location cur = start.clone();
        int steps = (int) Math.min(40, distance / step);
        for (int i = 0; i < steps; i++) {
            world.spawnParticle(particle, cur, 1, 0.02, 0.02, 0.02, 0.0);
            cur.add(dir);
        }
    }

    /**
     * Оптимизация FPS (v1.9.8): линия частиц рисуется ТОЛЬКО для конкретного игрока.
     * При 10 игроках под боссом раньше все 10 линий видели все окружающие — теперь каждый
     * видит только свою, поэтому частиц на клиентах становится в разы меньше.
     */
    private void drawParticleLineForPlayer(Player viewer, Location start, Location end, Particle particle, double step) {
        if (viewer == null || start.getLevel() == null || !start.getLevel().equals(end.getLevel())) {
            return;
        }
        double distance = start.distance(end);
        if (distance <= 0.1) {
            return;
        }
        Vector dir = end.toVector().subtract(start.toVector()).normalize().multiply(step);
        Location cur = start.clone();
        // FPS-оптимизация: максимум 12 точек на линию (вместо 40)
        int steps = (int) Math.min(12, distance / step);
        for (int i = 0; i < steps; i++) {
            viewer.spawnParticle(particle, cur, 1, 0.02, 0.02, 0.02, 0.0);
            cur.add(dir);
        }
    }

    private void spawnShockwaveRing(Location center, double maxRadius) {
        Level world = center.getLevel();
        if (world == null) {
            return;
        }
        world.spawnParticle(Particle.EXPLOSION, center, 2, 0.5, 0.2, 0.5, 0.02);
        // FPS-оптимизация: кольца реже (шаг 6.0) и точек на кольцо меньше
        for (double r = 3.0; r <= maxRadius; r += 6.0) {
            int points = (int) (r * 2);
            for (int i = 0; i < points; i++) {
                double angle = 2 * Math.PI * i / points;
                double x = center.getX() + Math.cos(angle) * r;
                double z = center.getZ() + Math.sin(angle) * r;
                world.spawnParticle(Particle.FLAME, x, center.getY() + 0.2, z, 1, 0, 0, 0, 0);
            }
        }
    }

    @SuppressWarnings("deprecation")
    private void sendActionBar(Player player, String message) {
        try {
            player.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(message));
        } catch (Throwable ignored) {
        }
    }

    public static void applyEntityScale(EntityLiving entity, double scale) {
        setEntityAttribute(entity, "SCALE", "generic.scale", scale);
    }

    public static void setEntityAttribute(EntityLiving entity, String shortName, String registryKey, double value) {
        if (entity == null) {
            return;
        }
        try {
            Attribute attr = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(registryKey));
            if (attr == null && registryKey.startsWith("generic.")) {
                attr = Registry.ATTRIBUTE.get(NamespacedKey.minecraft(registryKey.substring("generic.".length())));
            }
            if (attr == null) {
                for (Attribute candidate : Registry.ATTRIBUTE) {
                    String key = candidate.getKey().getKey().toUpperCase();
                    if (key.equals(shortName) || key.equals("GENERIC_" + shortName)) {
                        attr = candidate;
                        break;
                    }
                }
            }
            if (attr != null) {
                AttributeInstance inst = entity.getAttribute(attr);
                if (inst != null) {
                    inst.setBaseValue(value);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static Item createBossAxe(PluginConfig cfg) {
        Item item = new Item(cfg.getBossWeaponMaterial());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(cfg.getBossWeaponName());
            meta.setUnbreakable(true);
            if (cfg.isBossWeaponGlow()) {
                Enchantment sharp = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("sharpness"));
                if (sharp != null) {
                    meta.addEnchant(sharp, 5, true);
                }
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ATTRIBUTES);
            }
            item.setItemMeta(meta);
        }
        return item;
    }
}
