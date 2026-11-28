package ru.geyserevent.ronaldo;

import ru.geyserevent.shim.*;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.entity.EntityLiving;

import ru.geyserevent.pnx.Pnx;

import org.powernukkitx.Server;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Sound;
import org.powernukkitx.block.Block;
import org.powernukkitx.entity.item.EntityArmorStand;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.Player;
import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.math.Vector3;
import ru.geyserevent.GeyserEventPlugin;
import ru.geyserevent.boss.BossAbilityController;
import ru.geyserevent.config.PluginConfig;
import ru.geyserevent.event.DamageLeaderboard;
import ru.geyserevent.event.EventType;
import ru.geyserevent.event.InfernalRiftManager;
import ru.geyserevent.schematic.RiftSchematicManager;
import ru.geyserevent.util.ColorUtil;

import java.io.File;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * Ивент «Роналду SIUU»: стадион, один босс CR7 (illusioner → скин только на нём),
 * прыжки, файерболы, SIUU + голос. Варп на старте, удаление в конце.
 */
public final class RonaldoEventManager {

    public static final String REGION_ID = "geyserevent_ronaldo";
    public static final String SCHEMATIC_FILE = "ronaldo_stadium.schem.yml";
    public static final int ARENA_RADIUS = 19;

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm");

    private final GeyserEventPlugin plugin;
    private final RiftSchematicManager schematicManager;
    private final NamespacedKey cloneKey;
    private final Random random = new Random();

    private boolean active;
    private Location center;
    private long eventEndEpochSeconds;
    private long eventStartEpochSeconds;
    private String openedAtClock = "--:--";
    private int siuuTicks;
    private int talkTicks;
    private int jumpTicks;
    private int shootTicks;
    private int dashTicks;
    private int celebrateTicks;
    private int stepTicks;
    private int freeKickTicks;
    private int trapTicks;
    private long lastKickMs;
    private boolean jumping;
    private boolean chargingFreeKick;
    private BossBar bossBar;
    private NukkitRunnable tickTask;
    private final List<UUID> hologramIds = new ArrayList<>();
    private UUID bossUuid;
    private boolean bossDefeated;
    private final Set<UUID> cloneIds = new HashSet<>();
    private final DamageLeaderboard leaderboard = new DamageLeaderboard();
    private String activeWarpName;

    public RonaldoEventManager(GeyserEventPlugin plugin) {
        this.plugin = plugin;
        this.schematicManager = new RiftSchematicManager(plugin, SCHEMATIC_FILE);
        this.cloneKey = new NamespacedKey(plugin, "ronaldo_clone");
    }

    public boolean startEvent(Location targetCenter, Integer durationSecondsOverride) {
        if (InfernalRiftManager.isTemporarilyDisabled(EventType.RONALDO)) {
            plugin.getLogger().warning("Ивент «Роналду SIUU» временно выключен в коде.");
            return false;
        }
        if (targetCenter == null || targetCenter.getLevel() == null) {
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
        if (plugin.getFishingEventManager() != null && plugin.getFishingEventManager().isActive()) {
            plugin.getFishingEventManager().stopEvent();
        }
        stopEvent(false);

        targetCenter.getChunk().load(true);
        this.active = true;
        this.center = snapToSurface(targetCenter);
        this.cloneIds.clear();
        this.bossUuid = null;
        this.bossDefeated = false;
        this.eventStartEpochSeconds = System.currentTimeMillis() / 1000L;
        this.openedAtClock = LocalTime.now().format(CLOCK);

        int duration = (durationSecondsOverride != null && durationSecondsOverride > 0)
                ? durationSecondsOverride
                : Math.max(60, plugin.getConfig().getInt("ronaldo.duration-minutes", 8) * 60);
        this.eventEndEpochSeconds = this.eventStartEpochSeconds + duration;
        this.siuuTicks = 0;
        this.talkTicks = 4;
        this.jumpTicks = 3;
        this.shootTicks = 2;
        this.dashTicks = 5;
        this.celebrateTicks = 10;
        this.stepTicks = 2;
        this.freeKickTicks = 8;
        this.trapTicks = 3;
        this.lastKickMs = 0L;
        this.jumping = false;
        this.chargingFreeKick = false;

        setChunksForceLoaded(this.center, true);
        schematicManager.pasteSchematic(this.center, 19, 5);
        schematicManager.persistRestoreState(restoreSnapshotFile());
        spawnHologram();
        createBossBar();
        createEventWarp();
        broadcastSpawn();
        spawnBoss();
        EntityLiving boss = livingBoss();
        if (boss != null) {
            playKeyed(boss.getLocation(), "ronaldo_siuu", 2.2f, 1.0f);
        }


        startTickLoop();
        return true;
    }

    public void stopEvent() {
        stopEvent(true);
    }

    private void stopEvent(boolean clearWarp) {
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        if (clearWarp) {
            deleteEventWarp();
        }
        stopCustomSounds();
        removeClones();
        removeHologram();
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
        this.center = null;
        this.bossUuid = null;
        this.bossDefeated = false;
        this.activeWarpName = null;
    }

    public boolean isActive() {
        return active;
    }

    public Location getCenterLocation() {
        return center;
    }

    public Location getBossLocation() {
        if (bossUuid != null) {
            Entity entity = Bukkit.getEntity(bossUuid);
            if (entity != null && (!entity.isClosed()) && !entity.isAlive() == false) {
                return entity.getLocation();
            }
        }
        for (UUID id : cloneIds) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null && (!entity.isClosed()) && !entity.isAlive() == false) {
                return entity.getLocation();
            }
        }
        return center;
    }

    public int getSecondsRemaining() {
        long left = eventEndEpochSeconds - System.currentTimeMillis() / 1000L;
        return (int) Math.max(0L, left);
    }

    public int getSecondsToNextWave() {
        return getSecondsRemaining();
    }

    public boolean isRonaldo(Entity entity) {
        if (!active || entity == null) {
            return false;
        }
        if (cloneIds.contains(entity.getUniqueId())) {
            return true;
        }
        return PersistentDataContainer.ofEntity(entity).has(cloneKey, PersistentDataType.BYTE);
    }

    public boolean isBoss(Entity entity) {
        if (entity == null) {
            return false;
        }
        if (bossUuid != null && bossUuid.equals(entity.getUniqueId())) {
            return true;
        }
        Byte tag = PersistentDataContainer.ofEntity(entity).get(cloneKey, PersistentDataType.BYTE);
        return tag != null && tag == (byte) 2;
    }

    public boolean isProtectedBlock(Location loc) {
        return active && schematicManager.isProtectedBlock(loc);
    }

    public void handleDeath(EntityLiving entity) {
        if (entity == null) {
            return;
        }
        boolean boss = isBoss(entity);
        cloneIds.remove(entity.getUniqueId());
        if (boss) {
            bossUuid = null;
            bossDefeated = true;
        }
        Location loc = entity.getLocation();
        grantKillLevels(entity, boss);
        if (boss) {
            playKeyed(loc, "ronaldo_siuu", 2.2f, 0.9f, true);
            spawnBurst(loc, Color.RED, Color.GREEN);
            if (loc.getLevel() != null) {
                loc.getLevel().strikeLightningEffect(loc);
            }
            fountainLoot();
            distributeRewards();
            Bukkit.getScheduler().scheduleDelayedTask(plugin, this::stopCustomSounds, (int) 100L);
        }
        if (loc.getLevel() != null) {
            loc.getLevel().spawnParticle(Particle.CLOUD, loc.clone().add(0, 1.2, 0), 24, 0.4, 0.6, 0.4, 0.02);
        }
    }

    public int rollDeathLevels(boolean boss) {
        int value = boss
                ? plugin.getConfig().getInt("ronaldo.boss-levels", 50)
                : plugin.getConfig().getInt("ronaldo.levels", 30);
        return Math.max(1, value);
    }

    public void cleanupOrphanSchematic() {
        File snapshot = restoreSnapshotFile();
        if (snapshot.exists()) {
            plugin.getLogger().info("Откат схемы «Роналду», оставшейся после рестарта...");
            schematicManager.restorePersistedState(snapshot);
        }
        deleteEventWarp();
    }

    private File restoreSnapshotFile() {
        return new File(plugin.getDataFolder(), "ronaldo-restore.yml");
    }

    private void grantKillLevels(EntityLiving entity, boolean boss) {
        Player killer = entity.getKiller();
        if (killer == null) {
            return;
        }
        int levels = rollDeathLevels(boss);
        killer.giveExpLevels(levels);
        killer.sendMessage(ColorUtil.color("&e┠ &f+" + levels + " &aур. &7за &eCR7"));
    }

    private void spawnBoss() {
        if (bossDefeated || center == null) {
            return;
        }
        if (bossUuid != null) {
            Entity existing = Bukkit.getEntity(bossUuid);
            if (existing != null && (!existing.isClosed()) && !existing.isAlive() == false) {
                return;
            }
        }
        Location loc = snapToSurface(center.clone());
        loc.setY(loc.getY() + 1.0);
        EntityLiving boss = spawnBossEntity(loc);
        if (boss != null) {
            cloneIds.add(boss.getUniqueId());
            bossUuid = boss.getUniqueId();
        }
    }

    private EntityLiving spawnBossEntity(Location loc) {
        Level world = loc.getLevel();
        if (world == null) {
            return null;
        }
        loc.getChunk().load(true);
        Illusioner mob = world.spawn(loc, Illusioner.class, spawned -> {
            spawned.setSilent(true);
            spawned.setRemoveWhenFarAway(false);
            spawned.setPersistent(false);
            spawned.setCanPickupItems(false);
            spawned.setNameTagVisible(true);
            spawned.setNameTag(ColorUtil.color("&e&lCR7"));
            spawned.setGravity(true);
            spawned.setAI(true);
            spawned.setAware(true);
            spawned.setCollidable(true);
            spawned.setInvulnerable(false);
            PersistentDataContainer.ofEntity(spawned).set(cloneKey, PersistentDataType.BYTE, (byte) 2);
            try {
                spawned.setSpell(Spellcaster.Spell.NONE);
            } catch (Throwable ignored) {
            }
        });
        if (mob == null || (mob.isClosed())) {
            return null;
        }
        mob.setSilent(true);
        Pnx.addEffect(mob, "FIRE_RESISTANCE".toLowerCase(), 2000000, 0);
        double health = Math.max(1.0, plugin.getConfig().getDouble("ronaldo.boss-health", 900.0));
        double damage = Math.max(1.0, plugin.getConfig().getDouble("ronaldo.boss-damage", 40.0));
        double scale = Math.min(1.5, plugin.getConfig().getDouble("ronaldo.boss-scale", 1.35));
        BossAbilityController.applyEntityScale(mob, scale);
        BossAbilityController.setEntityAttribute(mob, "MAX_HEALTH", "generic.max_health", health);
        BossAbilityController.setEntityAttribute(mob, "ATTACK_DAMAGE", "generic.attack_damage", damage);
        BossAbilityController.setEntityAttribute(mob, "FOLLOW_RANGE", "generic.follow_range", 48.0);
        BossAbilityController.setEntityAttribute(mob, "MOVEMENT_SPEED", "generic.movement_speed", 0.34);
        mob.setHealth(Math.min(health, mob.getMaxHealth()));
        acquireTarget(mob);
        Pnx.particle(null);
        return mob;
    }

    private EntityLiving livingBoss() {
        if (bossUuid == null) {
            return null;
        }
        Entity entity = Bukkit.getEntity(bossUuid);
        if (entity instanceof EntityLiving living && (!living.isClosed()) && !living.isAlive() == false) {
            return living;
        }
        return null;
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
                    Pnx.broadcast(ColorUtil.color("&e┼ &eРоналду &cушёл со стадиона. Варп снят."));
                    stopEvent();
                    return;
                }
                pruneDead();
                keepOnPitch();
                if (!bossDefeated) {
                    spawnBoss();
                }
                EntityLiving boss = livingBoss();
                if (boss != null) {
                    suppressSpells(boss);
                    tickEnrage(boss);
                    tickJump(boss);
                    tickShoot(boss);
                    tickDash(boss);
                    tickStepOver(boss);
                    tickFreeKick(boss);
                    tickCelebrate(boss);
                    tickNetTrap(boss);
                    tickVoices(boss);
                }
                refreshHologram();
                refreshBossBar();
            }
        };
        tickTask.runTaskTimer(plugin, 20L, 20L);
    }

    private void suppressSpells(EntityLiving boss) {
        if (boss instanceof Spellcaster caster) {
            try {
                caster.setSpell(Spellcaster.Spell.NONE);
            } catch (Throwable ignored) {
            }
        }
    }

    private void tickJump(EntityLiving boss) {
        jumpTicks++;
        if (jumping && boss.isOnGround()) {
            jumping = false;
            Location loc = boss.getLocation();
            loc.getLevel().playSound(loc, Sound.RANDOM_EXPLODE, 1.4f, 0.85f);
            loc.getLevel().spawnParticle(Particle.EXPLOSION, loc.clone().add(0, 0.2, 0), 3, 0.4, 0.1, 0.4, 0.01);
            loc.getLevel().spawnParticle(Particle.CLOUD, loc.clone().add(0, 0.4, 0), 18, 0.7, 0.2, 0.7, 0.04);
            loc.getLevel().createExplosion(loc, 1.55f, false, false, boss);
            launchNearby(loc, 5.5, 1.15, 0.55);
            spawnBurst(loc, Color.RED, Color.GREEN);
            return;
        }
        int every = Math.max(4, plugin.getConfig().getInt("ronaldo.jump-interval-seconds", 6));
        if (enraged(boss)) {
            every = Math.max(3, every - 2);
        }
        if (jumpTicks >= every && boss.isOnGround()) {
            jumpTicks = 0;
            jumping = true;
            Vector3 dir = new Vector3(0, 1.05, 0);
            if (boss instanceof Mob mob && mob.getTarget() != null) {
                Vector3 to = mob.getTarget().getLocation().toVector().subtract(boss.getLocation().toVector());
                to.setY(0);
                if (to.lengthSquared() > 0.01) {
                    to.normalize().multiply(0.55);
                    dir.add(to);
                }
            }
            Pnx.velocity(boss, dir);
            Location loc = boss.getLocation();
            loc.getLevel().playSound(loc, Sound.GAME_PLAYER_ATTACK_STRONG, 1.2f, 0.7f);
            loc.getLevel().spawnParticle(Particle.CLOUD, loc, 10, 0.3, 0.1, 0.3, 0.02);
        }
    }

    private void tickShoot(EntityLiving boss) {
        shootTicks++;
        int every = Math.max(2, plugin.getConfig().getInt("ronaldo.shoot-interval-seconds", 4));
        if (enraged(boss)) {
            every = Math.max(2, every - 1);
        }
        if (shootTicks < every) {
            return;
        }
        shootTicks = 0;
        Player target = currentTarget(boss);
        if (target == null) {
            return;
        }
        Vector3 dir = target.getEyeLocation().toVector().subtract(boss.getEyeLocation().toVector());
        if (dir.lengthSquared() < 0.04) {
            return;
        }
        dir.normalize();
        int shots = enraged(boss) ? 3 : 1;
        for (int i = 0; i < shots; i++) {
            Vector3 shot = dir.clone();
            if (shots > 1) {
                double yaw = Math.toRadians((i - 1) * 14.0);
                double x = shot.getX() * Math.cos(yaw) - shot.getZ() * Math.sin(yaw);
                double z = shot.getX() * Math.sin(yaw) + shot.getZ() * Math.cos(yaw);
                shot.setX(x).setZ(z);
            }
            SmallFireball ball = boss.launchProjectile(SmallFireball.class, shot.multiply(1.12));
            PersistentDataContainer.ofEntity(ball).set(cloneKey, PersistentDataType.BYTE, (byte) 3);
            ball.setIsIncendiary(false);
            homeBall(ball, target);
        }
        boss.getLevel().playSound(boss.getLocation(), Sound.MOB_BLAZE_SHOOT, 1.1f, 0.9f);
    }

    private void tickDash(EntityLiving boss) {
        dashTicks++;
        int every = enraged(boss) ? 6 : 8;
        if (dashTicks < every || jumping) {
            return;
        }
        Player target = currentTarget(boss);
        if (target == null) {
            return;
        }
        dashTicks = 0;
        Vector3 to = target.getLocation().toVector().subtract(boss.getLocation().toVector());
        to.setY(0);
        if (to.lengthSquared() < 4.0) {
            return;
        }
        to.normalize().multiply(1.35).setY(0.28);
        Pnx.velocity(boss, to);
        Location loc = boss.getLocation();
        loc.getLevel().playSound(loc, Sound.GAME_PLAYER_ATTACK_STRONG, 1.2f, 0.8f);
        loc.getLevel().spawnParticle(Particle.CLOUD, loc, 8, 0.3, 0.1, 0.3, 0.02);
    }

    private void tickCelebrate(EntityLiving boss) {
        celebrateTicks++;
        int every = Math.max(12, plugin.getConfig().getInt("ronaldo.goal-interval-seconds", 22));
        if (celebrateTicks < every || jumping || center == null) {
            return;
        }
        celebrateTicks = 0;
        Location goal = nearestGoal(boss.getLocation());
        Vector3 to = goal.subtract(boss.getLocation().toVector());
        to.setY(0.4);
        if (to.lengthSquared() > 1.0) {
            to.normalize().multiply(1.55);
        }
        Pnx.velocity(boss, to);
        Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> {
            EntityLiving live = livingBoss();
            if (live == null) {
                return;
            }
            Location at = live.getLocation();
            at.getLevel().createExplosion(at, (int) 1.7f, false, false, live);
            at.getLevel().strikeLightningEffect(at);
            launchNearby(at, 6.5, 1.25, 0.7);
            spawnBurst(at, Color.YELLOW, Color.RED);
            double max = live.getMaxHealth();
            live.setHealth(Math.min(max, live.getHealth() + Math.max(40.0, max * 0.12)));
        }, 14L);
    }

    private void tickStepOver(EntityLiving boss) {
        stepTicks++;
        if (stepTicks < 7 || jumping) {
            return;
        }
        Player target = currentTarget(boss);
        if (target == null) {
            return;
        }
        stepTicks = 0;
        Vector3 to = target.getLocation().toVector().subtract(boss.getLocation().toVector());
        to.setY(0);
        if (to.lengthSquared() < 2.0) {
            return;
        }
        to.normalize();
        Vector3 side = new Vector3(-to.getZ(), 0.22, to.getX()).multiply(random.nextBoolean() ? 1.05 : -1.05);
        Pnx.velocity(boss, side);
        Location loc = boss.getLocation();
        loc.getLevel().playSound(loc, Sound.GAME_PLAYER_ATTACK_STRONG, 0.9f, 1.4f);
        loc.getLevel().spawnParticle(Particle.CLOUD, loc, 6, 0.25, 0.05, 0.25, 0.01);
    }

    private void tickFreeKick(EntityLiving boss) {
        freeKickTicks++;
        Location loc = boss.getLocation();
        if (chargingFreeKick) {
            chargingFreeKick = false;
            Player target = currentTarget(boss);
            if (target == null) {
                return;
            }
            Vector3 dir = target.getEyeLocation().toVector().subtract(boss.getEyeLocation().toVector());
            if (dir.lengthSquared() < 0.04) {
                return;
            }
            Snowball ball = boss.launchProjectile(Snowball.class, dir.normalize().multiply(1.65));
            PersistentDataContainer.ofEntity(ball).set(cloneKey, PersistentDataType.BYTE, (byte) 4);
            try {
                ball.setItem(Pnx.item("minecraft:slime_ball"));
            } catch (Throwable ignored) {
            }
            homeBall(ball, target);
            loc.getLevel().playSound(loc, Sound.RANDOM_EXPLODE, 1.0f, 1.4f);
            loc.getLevel().playSound(loc, Sound.MOB_BLAZE_SHOOT, 1.3f, 0.7f);
            loc.getLevel().strikeLightningEffect(loc.clone().add(dir.clone().multiply(2)));
            return;
        }
        int every = enraged(boss) ? 12 : 16;
        if (freeKickTicks < every || jumping) {
            return;
        }
        freeKickTicks = 0;
        chargingFreeKick = true;
        loc.getLevel().spawnParticle(Particle.CRIT, loc.clone().add(0, 1.2, 0), 18, 0.4, 0.5, 0.4, 0.05);
        loc.getLevel().spawnParticle(Particle.END_ROD, loc.clone().add(0, 1.4, 0), 10, 0.3, 0.4, 0.3, 0.02);
        loc.getLevel().playSound(loc, Sound.NOTE_BELL, 1.2f, 0.8f);
    }

    private void tickNetTrap(EntityLiving boss) {
        trapTicks++;
        if (trapTicks < 6 || center == null || center.getLevel() == null) {
            return;
        }
        trapTicks = 0;
        boolean hit = false;
        Location[] goals = {
                center.clone().add(0.0, 1.0, -13.0),
                center.clone().add(0.0, 1.0, 13.0)
        };
        for (Location goal : goals) {
            for (Player player : center.getLevel().getPlayers()) {
                if (!plugin.getBedrockService().canParticipate(player) || player.isAlive() == false) {
                    continue;
                }
                if (player.getLocation().distanceSquared(goal) > 16.0) {
                    continue;
                }
                Vector3 out = center.subtract(player.getLocation().toVector());
                out.setY(0);
                if (out.lengthSquared() < 0.01) {
                    out = new Vector3(0, 0, 1);
                }
                Pnx.velocity(player, out.normalize().multiply(1.15).setY(0.95));
                hit = true;
            }
        }
        if (hit) {
            boss.getLevel().playSound(boss.getLocation(), Sound.GAME_PLAYER_ATTACK_STRONG, 0.8f, 1.2f);
        }
    }

    private void dropTrophy(Location loc) {
        if (loc == null || loc.getLevel() == null) {
            return;
        }
        Item ball = Pnx.item("minecraft:slime_ball", 1);
        var meta = ItemMeta.of(ball);
        if (meta != null) {
            meta.setDisplayName(ColorUtil.color("&e&lМяч CR7"));
            meta.apply();
        }
        Item dropped = loc.getLevel().dropItemNaturally(loc, ball);
        dropped.setPickupDelay(10);
        dropped.setNameTag(ColorUtil.color("&e&lМяч CR7"));
        dropped.setNameTagVisible(true);
    }

    private void tickEnrage(EntityLiving boss) {
        if (!enraged(boss)) {
            return;
        }
        Pnx.addEffect(boss, "SPEED".toLowerCase(), 40, 1);
        Pnx.addEffect(boss, "GLOWING".toLowerCase(), 40, 0);
    }

    public void handleMeleeHit(Player player) {
        if (!active || player == null || livingBoss() == null) {
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastKickMs < 1600L) {
            return;
        }
        lastKickMs = now;
        EntityLiving boss = livingBoss();
        Vector3 kick = player.getLocation().toVector().subtract(boss.getLocation().toVector());
        if (kick.lengthSquared() < 0.01) {
            kick = player.getLocation().getDirection();
        }
        kick.setY(0);
        if (kick.lengthSquared() > 0.01) {
            kick.normalize();
        }
        kick.multiply(1.35).setY(0.85);
        Pnx.velocity(player, kick);
        Location loc = player.getLocation();
        loc.getLevel().playSound(loc, Sound.GAME_PLAYER_ATTACK_STRONG, 1.4f, 0.65f);
        loc.getLevel().spawnParticle(Particle.CLOUD, loc, 10, 0.2, 0.2, 0.2, 0.03);
    }

    private boolean enraged(EntityLiving boss) {
        return boss.getHealth() / Math.max(1.0, boss.getMaxHealth()) <= 0.4;
    }

    private Player currentTarget(EntityLiving boss) {
        if (boss instanceof Mob mob && mob.getTarget() instanceof Player player && !player.isAlive() == false) {
            return player;
        }
        return null;
    }

    private Location nearestGoal(Location from) {
        Location a = center.clone().add(0.0, 1.0, -13.0);
        Location b = center.clone().add(0.0, 1.0, 13.0);
        return from.distanceSquared(a) <= from.distanceSquared(b) ? a : b;
    }

    private void launchNearby(Location loc, double radius, double power, double up) {
        if (loc.getLevel() == null) {
            return;
        }
        double r2 = radius * radius;
        for (Player player : loc.getLevel().getPlayers()) {
            if (!plugin.getBedrockService().canParticipate(player) || player.isAlive() == false) {
                continue;
            }
            if (player.getLocation().distanceSquared(loc) > r2) {
                continue;
            }
            Vector3 kick = player.getLocation().toVector().subtract(loc);
            kick.setY(0);
            if (kick.lengthSquared() < 0.01) {
                kick = new Vector3(random.nextGaussian(), 0, random.nextGaussian());
            }
            if (kick.lengthSquared() > 0.01) {
                kick.normalize();
            }
            Pnx.velocity(player, kick.multiply(power).setY(up));
        }
    }

    private void spawnBurst(Location loc, Color a, Color b) {
        if (loc.getLevel() == null) {
            return;
        }
        Firework firework = loc.getLevel().spawn(loc.clone().add(0, 1, 0), Firework.class, fw -> {
            fw.setPersistent(false);
            FireworkMeta meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder()
                    .withColor(a, b, Color.WHITE)
                    .with(FireworkEffect.Type.BALL)
                    .flicker(true)
                    .trail(true)
                    .build());
            meta.setPower(0);
            fw.setFireworkMeta(meta);
        });
        Bukkit.getScheduler().scheduleDelayedTask(plugin, firework::detonate, (int) 2L);
    }

    private void homeBall(Projectile ball, Player target) {
        new NukkitRunnable() {
            int n = 0;

            @Override
            public void run() {
                if (!active || (ball.isClosed()) || ball.isAlive() == false || target.isAlive() == false || n++ > 35) {
                    cancel();
                    return;
                }
                Vector3 to = target.getEyeLocation().toVector().subtract(ball.getLocation().toVector());
                if (to.lengthSquared() < 0.04) {
                    return;
                }
                Pnx.velocity(ball, to.normalize().multiply(0.92));
            }
        }.runTaskTimer(plugin, 2L, 2L);
    }

    private void tickVoices(EntityLiving boss) {
        siuuTicks++;
        talkTicks++;
        int siuuEvery = Math.max(25, plugin.getConfig().getInt("ronaldo.siuu-interval-seconds", 45));
        int talkEvery = Math.max(20, plugin.getConfig().getInt("ronaldo.talk-interval-seconds", 35));
        Location loc = boss.getLocation();
        if (siuuTicks >= siuuEvery) {
            siuuTicks = 0;
            playKeyed(loc, "ronaldo_siuu", 1.8f, 1.0f);
        }
        if (talkTicks >= talkEvery) {
            talkTicks = 0;
            playKeyed(loc, "ronaldo_talk", 1.6f, 1.0f);
        }
    }

    private void pruneDead() {
        Iterator<UUID> it = cloneIds.iterator();
        while (it.hasNext()) {
            Entity entity = Bukkit.getEntity(it.next());
            if (entity == null || (entity.isClosed()) || entity.isAlive() == false) {
                Pnx.remove(it);
            }
        }
    }

    private void keepOnPitch() {
        if (center == null || center.getLevel() == null) {
            return;
        }
        Level world = center.getLevel();
        double maxDist = (ARENA_RADIUS - 4.0) * (ARENA_RADIUS - 4.0);
        for (UUID id : new ArrayList<>(cloneIds)) {
            Entity entity = Bukkit.getEntity(id);
            if (!(entity instanceof EntityLiving living) || living.isAlive() == false) {
                continue;
            }
            Location loc = living.getLocation();
            int surfaceY = world.getHighestBlockYAt(loc.getFloorX(), loc.getFloorZ(), HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (loc.getY() < surfaceY - 1.5 || loc.getY() < center.getY() - 3) {
                Location up = new Location(world, loc.getX(), surfaceY + 1.0, loc.getZ(), loc.getYaw(), loc.getPitch());
                living.teleport(up);
                loc = up;
            }
            if (loc.distanceSquared(center) > maxDist) {
                Location back = isBoss(living) ? snapToSurface(center.clone()) : randomPitchSpawn();
                if (back != null) {
                    back.setY(back.getY() + 1.0);
                    living.teleport(back);
                }
            }
            if (living instanceof Mob mob && (mob.getTarget() == null || mob.getTarget().isAlive() == false)) {
                acquireTarget(living);
            }
        }
    }

    private void acquireTarget(EntityLiving clone) {
        if (!(clone instanceof Mob mob) || clone.getLevel() == null) {
            return;
        }
        Player best = null;
        double bestDist = 48 * 48;
        for (Player player : clone.getLevel().getPlayers()) {
            if (!plugin.getBedrockService().canParticipate(player) || player.isAlive() == false) {
                continue;
            }
            double dist = player.getLocation().distanceSquared(clone.getLocation());
            if (dist < bestDist) {
                bestDist = dist;
                best = player;
            }
        }
        mob.setTarget(best);
    }

    public void recordDamage(Player attacker, double amount) {
        if (attacker == null || amount <= 0 || !active) {
            return;
        }
        leaderboard.addDamage(attacker.getUniqueId(), attacker.getName(), amount);
    }

    private void fountainLoot() {
        Location origin = center != null ? center.clone().add(0.5, 1.4, 0.5) : null;
        burstLoot(origin);
        Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> burstLoot(origin), (int) 10L);
        Bukkit.getScheduler().scheduleDelayedTask(plugin, () -> burstLoot(origin), (int) 20L);
        dropTrophy(origin);
    }

    private void burstLoot(Location loc) {
        if (loc == null || loc.getLevel() == null) {
            return;
        }
        List<PluginConfig.AlienLootItem> loot = plugin.getPluginConfig().getRonaldoLoot();
        if (loot == null || loot.isEmpty()) {
            launchDrop(loc, new Item("minecraft:gold_ingot", 1 + random.nextInt(4)));
            return;
        }
        for (PluginConfig.AlienLootItem item : loot) {
            if (item.material() == null || Pnx.isAir(item.material())) {
                continue;
            }
            if (random.nextDouble() * 100.0 > item.chancePercent()) {
                continue;
            }
            int min = Math.max(1, item.minAmount());
            int max = Math.max(min, item.maxAmount());
            int amount = min + random.nextInt(max - min + 1);
            launchDrop(loc, ru.geyserevent.util.LootStacks.fromAlien(item, amount));
        }
    }

    private void launchDrop(Location loc, Item stack) {
        Item dropped = loc.getLevel().dropItem(loc, stack);
        dropped.setPickupDelay(12);
        Pnx.velocity(dropped, new Vector3(
                (random.nextDouble() - 0.5) * 0.55,
                0.45 + random.nextDouble() * 0.35,
                (random.nextDouble() - 0.5) * 0.55
        ));
    }

    private void distributeRewards() {
        List<DamageLeaderboard.DamageEntry> top = leaderboard.getTop(3);
        if (top.isEmpty()) {
            return;
        }
        int[] prizes = {
                plugin.getConfig().getInt("ronaldo.rewards.1", 500),
                plugin.getConfig().getInt("ronaldo.rewards.2", 300),
                plugin.getConfig().getInt("ronaldo.rewards.3", 100)
        };
        String[] labels = {"&61 место", "&f2 место", "&c3 место"};
        Pnx.broadcast(ColorUtil.color("&e┼ &eТоп урона по CR7:"));
        for (int i = 0; i < top.size(); i++) {
            DamageLeaderboard.DamageEntry entry = top.get(i);
            int reward = prizes[i];
            Pnx.broadcast(ColorUtil.color(String.format(
                    "&e┠ %s: &#E0C912%s &8(&c%d ❤&8) &7+&a%d осколков",
                    labels[i], entry.playerName(), (int) Math.round(entry.damage()), reward)));
            if (reward > 0 && plugin.getPlayerPointsHook() != null) {
                plugin.getPlayerPointsHook().giveShards(entry.uuid(), entry.playerName(), reward);
            }
            Player online = Bukkit.getPlayer(entry.uuid());
            if (online != null && online.isOnline()) {
                try {
                    online.sendTitle(
                            ColorUtil.color("&6&l" + (i + 1) + " МЕСТО"),
                            ColorUtil.color("&a+" + reward + " осколков"),
                            8, 50, 12);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void spawnHologram() {
        removeHologram();
        if (center == null || center.getLevel() == null) {
            return;
        }
        Location base = hologramLocation();
        if (base == null) {
            return;
        }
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
        if (!active) {
            return;
        }
        String[] lines = hologramLines();
        if (hologramIds.size() != lines.length) {
            spawnHologram();
            return;
        }
        Location base = hologramLocation();
        for (int i = 0; i < lines.length; i++) {
            Entity entity = Bukkit.getEntity(hologramIds.get(i));
            if (!(entity instanceof ArmorStand stand) || (stand.isClosed())) {
                spawnHologram();
                return;
            }
            stand.setNameTag(lines[i]);
            stand.setNameTagVisible(true);
            stand.setInvisible(true);
            stand.setGravity(false);
            if (base != null) {
                Location home = base.clone().add(0, -0.28 * i, 0);
                if (stand.getLocation().distanceSquared(home) > 0.25) {
                    stand.teleport(home);
                }
            }
        }
    }

    private Location hologramLocation() {
        if (center == null) {
            return null;
        }
        return new Location(center.getLevel(), center.getX(), center.getY() + 2.8, center.getZ());
    }

    private String[] hologramLines() {
        String warp = plugin.getConfig().getString("ronaldo.warp-name", "ronaldo");
        return new String[]{
                ColorUtil.color("&e&lУбейте Роналду"),
                ColorUtil.color("&7До конца: &#E0C912" + ColorUtil.formatDuration(getSecondsRemaining())),
                ColorUtil.color("&7Варп: &#E0C912/warp " + warp)
        };
    }

    private void removeHologram() {
        for (UUID id : hologramIds) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null) {
                Pnx.remove(entity);
            }
        }
        hologramIds.clear();
    }

    private void removeClones() {
        for (UUID id : cloneIds) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null) {
                Pnx.remove(entity);
            }
        }
        cloneIds.clear();
    }

    private void createBossBar() {
        if (bossBar != null) {
            bossBar.removeAll();
        }
        bossBar = Bukkit.createBossBar(ColorUtil.color("&e&lРоналду SIUU"), BarColor.YELLOW, BarStyle.SEGMENTED_10);
        bossBar.setVisible(true);
        refreshBossBar();
    }

    private void refreshBossBar() {
        if (bossBar == null) {
            return;
        }
        int left = getSecondsRemaining();
        int total = Math.max(1, plugin.getConfig().getInt("ronaldo.duration-minutes", 8) * 60);
        bossBar.setProgress(Math.max(0.0, Math.min(1.0, left / (double) total)));
        EntityLiving boss = livingBoss();
        String mood = (boss != null && enraged(boss)) ? "&c&lCR7 ЗЛИТСЯ" : "&e&lCR7";
        bossBar.setColor((boss != null && enraged(boss)) ? BarColor.RED : BarColor.YELLOW);
        bossBar.setTitle(ColorUtil.color(mood + " &8| &fдо конца &#E0C912"
                + ColorUtil.formatDuration(left)));
        for (Player player : Pnx.players()) {
            if (plugin.getBedrockService().canParticipate(player)) {
                bossBar.addPlayer(player);
            }
        }
    }

    private int aliveCount() {
        int n = 0;
        for (UUID id : cloneIds) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null && (!entity.isClosed()) && !entity.isAlive() == false) {
                n++;
            }
        }
        return n;
    }

    private void broadcastSpawn() {
        if (center == null) {
            return;
        }
        String warp = plugin.getConfig().getString("ronaldo.warp-name", "ronaldo");
        Pnx.broadcast(ColorUtil.color("&e┼ &eРоналду на стадионе. &#E0C912/warp " + warp
                + " &7· убейте босса."));
    }

    private Location randomPitchSpawn() {
        if (center == null || center.getLevel() == null) {
            return null;
        }
        Level world = center.getLevel();
        for (int attempt = 0; attempt < 28; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double dist = 8.0 + random.nextDouble() * 14.0;
            int x = center.getFloorX() + (int) Math.round(Math.cos(angle) * dist);
            int z = center.getFloorZ() + (int) Math.round(Math.sin(angle) * dist);
            int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
            if (y < world.getMinHeight() + 4) {
                continue;
            }
            Block ground = world.getBlock(x, y, z);
            if (!Pnx.isSolid(ground)) {
                y = world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
                ground = world.getBlock(x, y, z);
            }
            if (!Pnx.isSolid(ground)) {
                continue;
            }
            return Pnx.loc(world, x + 0.5, y + 1.0, z + 0.5);
        }
        Location fallback = snapToSurface(center.clone().add(10, 0, 0));
        fallback.setY(fallback.getY() + 1.0);
        return fallback;
    }

    private Location snapToSurface(Location loc) {
        Level world = loc.getLevel();
        int x = loc.getFloorX();
        int z = loc.getFloorZ();
        int y = world.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        return Pnx.loc(world, x + 0.5, y, z + 0.5);
    }

    private void playKeyed(Location loc, String key, float volume, float pitch) {
        playKeyed(loc, key, volume, pitch, false);
    }

    private void playKeyed(Location loc, String key, float volume, float pitch, boolean force) {
        if (loc == null || loc.getLevel() == null) {
            return;
        }
        if (!force && livingBoss() == null) {
            return;
        }
        loc.getLevel().playSound(loc, key, volume, pitch);
        for (Player player : loc.getLevel().getPlayers()) {
            if (player.getLocation().distanceSquared(loc) <= 48 * 48) {
                Pnx.play(player.getLocation(), key);
            }
        }
    }

    private void stopCustomSounds() {
        for (Player player : Pnx.players()) {
            try {
                player.stopSound("ronaldo_siuu");
                player.stopSound("ronaldo_talk");
            } catch (Throwable ignored) {
            }
        }
    }

    public boolean isRonaldoProjectile(Entity entity) {
        if (entity == null) {
            return false;
        }
        Byte tag = PersistentDataContainer.ofEntity(entity).get(cloneKey, PersistentDataType.BYTE);
        return tag != null && (tag == (byte) 3 || tag == (byte) 4);
    }

    public void handleProjectileHit(Entity projectile, Location hit) {
        if (projectile == null || hit == null || hit.getLevel() == null) {
            return;
        }
        Byte tag = PersistentDataContainer.ofEntity(projectile).get(cloneKey, PersistentDataType.BYTE);
        Pnx.remove(projectile);
        boolean ball = tag != null && tag == (byte) 4;
        hit.getLevel().createExplosion(hit, ball ? 1.45f : 1.15f, false, false, projectile);
        hit.getLevel().playSound(hit, Sound.RANDOM_EXPLODE, 1.1f, ball ? 0.9f : 1.15f);
        hit.getLevel().spawnParticle(Particle.EXPLOSION, hit, ball ? 4 : 2, 0.25, 0.25, 0.25, 0.01);
        if (ball) {
            launchNearby(hit, 4.5, 1.2, 0.55);
        }
    }

    private void createEventWarp() {
        if (center == null) {
            return;
        }
        String name = warpName();
        this.activeWarpName = name;
        Location warpLoc = snapToSurface(center.clone());
        warpLoc.setY(warpLoc.getY() + 1.0);
        if (essentialsWarp(true, name, warpLoc)) {
            plugin.getLogger().info("Essentials: /setwarp " + name + " @ "
                    + warpLoc.getFloorX() + " " + warpLoc.getFloorY() + " " + warpLoc.getFloorZ());
        } else {
            plugin.getLogger().warning("Не удалось /setwarp " + name
                    + " — консоль Essentials setwarp не умеет. Нужен плагин Essentials.");
        }
    }

    private void deleteEventWarp() {
        String name = activeWarpName != null ? activeWarpName : warpName();
        if (essentialsWarp(false, name, null)) {
            plugin.getLogger().info("Essentials: /delwarp " + name);
        }
        this.activeWarpName = null;
    }

    private String warpName() {
        String name = plugin.getConfig().getString("ronaldo.warp-name", "ronaldo");
        return (name == null || name.isBlank()) ? "ronaldo" : name.trim();
    }

    private Plugin findEssentials() {
        for (String id : new String[]{"Essentials", "EssentialsX", "EssentialsX-Core"}) {
            Plugin ess = Bukkit.getPluginManager().getPlugin(id);
            if (ess != null && ess.isEnabled()) {
                return ess;
            }
        }
        return null;
    }

    private boolean essentialsWarp(boolean set, String name, Location loc) {
        Plugin ess = findEssentials();
        if (ess == null) {
            plugin.getLogger().warning("Essentials не найден — варп " + name + " не выставлен.");
            return false;
        }
        try {
            Object warps = ess.getClass().getMethod("getWarps").invoke(ess);
            if (set) {
                invokeNamed(warps, name, loc, "setWarp");
            } else {
                try {
                    invokeNamed(warps, name, null, "removeWarp", "delWarp", "remove");
                } catch (NoSuchMethodException missing) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "delwarp " + name);
                    return true;
                }
            }
            return true;
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            String msg = String.valueOf(cause).toLowerCase();
            if (!set && (msg.contains("не существует") || msg.contains("not exist") || msg.contains("invalidwarp"))) {
                return false;
            }
            plugin.getLogger().warning("Essentials " + (set ? "setwarp" : "delwarp") + " " + name + ": " + cause);
            return false;
        }
    }

    private static void invokeNamed(Object warps, String name, Location loc, String... methods) throws Exception {
        NoSuchMethodException last = null;
        for (String method : methods) {
            try {
                if (loc != null) {
                    warps.getClass().getMethod(method, String.class, Location.class).invoke(warps, name, loc);
                } else {
                    warps.getClass().getMethod(method, String.class).invoke(warps, name);
                }
                return;
            } catch (NoSuchMethodException ex) {
                last = ex;
            }
        }
        if (last != null) {
            throw last;
        }
    }

    private void setChunksForceLoaded(Location loc, boolean loaded) {
        if (loc == null || loc.getLevel() == null) {
            return;
        }
        Level world = loc.getLevel();
        int cx = loc.getFloorX() >> 4;
        int cz = loc.getFloorZ() >> 4;
        for (int dx = -5; dx <= 5; dx++) {
            for (int dz = -5; dz <= 5; dz++) {
                Chunk chunk = world.getChunkAt(cx + dx, cz + dz);
                chunk.setForceLoaded(loaded);
                if (loaded) {
                    chunk.load(true);
                }
            }
        }
    }
}
