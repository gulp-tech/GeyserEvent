package ru.geyserevent.pnx;

import ru.geyserevent.shim.*;
import org.powernukkitx.utils.Config;

import org.powernukkitx.Player;
import org.powernukkitx.Server;
import org.powernukkitx.block.Block;
import org.powernukkitx.block.property.type.BlockPropertyType;
import org.powernukkitx.entity.Entity;
import org.powernukkitx.entity.EntityLiving;
import org.powernukkitx.entity.effect.Effect;
import org.powernukkitx.entity.item.EntityItem;
import org.powernukkitx.inventory.Inventory;
import org.powernukkitx.inventory.fake.FakeInventory;
import org.powernukkitx.inventory.fake.FakeInventoryType;
import org.powernukkitx.item.Item;
import org.powernukkitx.item.enchantment.Enchantment;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Location;
import org.powernukkitx.level.Sound;
import org.powernukkitx.level.particle.CloudParticle;
import org.powernukkitx.level.particle.ElectricSparkParticle;
import org.powernukkitx.level.particle.EnchantmentTableParticle;
import org.powernukkitx.level.particle.ExplodeParticle;
import org.powernukkitx.level.particle.FlameParticle;
import org.powernukkitx.level.particle.HeartParticle;
import org.powernukkitx.level.particle.HugeExplodeSeedParticle;
import org.powernukkitx.level.particle.MobSpellParticle;
import org.powernukkitx.level.particle.Particle;
import org.powernukkitx.level.particle.PortalParticle;
import org.powernukkitx.level.particle.RedDustParticle;
import org.powernukkitx.level.particle.SmokeParticle;
import org.powernukkitx.math.Vector3;
import org.powernukkitx.nbt.tag.CompoundTag;
import org.powernukkitx.plugin.Plugin;
import org.powernukkitx.scheduler.TaskHandler;
import org.powernukkitx.utils.DummyBossBar;

import java.io.File;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * PowerNukkitX helpers used by the ported event managers.
 */
public final class Pnx {

    public static final String AIR = Ids.AIR;

    private Pnx() {
    }

    public static String id(String raw) {
        return Ids.id(raw);
    }

    public static String bukkitName(String id) {
        return Ids.bukkitName(id);
    }

    public static boolean isAir(String id) {
        return Ids.isAir(id);
    }

    public static boolean isAir(Item item) {
        return Items.isAir(item);
    }

    public static boolean isAir(Block block) {
        return Items.isAir(block);
    }

    public static boolean isSolid(Block block) {
        return block != null && block.isSolid();
    }

    public static boolean liquid(Block block) {
        if (block == null) {
            return false;
        }
        String name = Ids.bukkitName(block.getId());
        return name.contains("WATER") || name.contains("LAVA");
    }

    public static Block offset(Block block, int dx, int dy, int dz) {
        if (block == null || block.getLevel() == null) {
            return block;
        }
        return block.getLevel().getBlock(block.getFloorX() + dx, block.getFloorY() + dy, block.getFloorZ() + dz);
    }

    public static int firstEmpty(Inventory inventory) {
        if (inventory == null) {
            return -1;
        }
        return inventory.firstEmpty(Item.AIR);
    }

    public static void loadChunk(Location location) {
        if (location == null) {
            return;
        }
        try {
            if (location.getChunk() != null) {
                location.getChunk().load(true);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void setType(Block block, String id) {
        place(block, id);
    }

    public static void place(Block block, String state) {
        if (block == null || block.getLevel() == null) {
            return;
        }
        place(block.getLevel(), block.getFloorX(), block.getFloorY(), block.getFloorZ(), state);
    }

    public static void place(Level world, int x, int y, int z, String state) {
        if (world == null) {
            return;
        }
        String raw = state == null || state.isBlank() ? AIR : state.trim();
        String id = id(raw);
        try {
            Block block = Block.get(id);
            if (block == null) {
                return;
            }
            applyJavaBlockState(block, raw);
            world.setBlock(x, y, z, block, true, false);
        } catch (Throwable ignored) {
        }
    }

    private static void applyJavaBlockState(Block block, String state) {
        int bracket = state.indexOf('[');
        if (bracket < 0 || !state.endsWith("]") || block.getProperties() == null) {
            return;
        }
        String body = state.substring(bracket + 1, state.length() - 1);
        java.util.Map<String, String> java = new java.util.LinkedHashMap<>();
        for (String part : body.split(",")) {
            int eq = part.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            java.put(part.substring(0, eq).trim().toLowerCase(Locale.ROOT),
                    part.substring(eq + 1).trim().toLowerCase(Locale.ROOT));
        }
        if (java.isEmpty()) {
            return;
        }
        String facing = java.get("facing");
        String half = java.get("half");
        if (half == null) {
            half = java.get("type");
        }
        String open = java.get("open");
        String axis = java.get("axis");
        Integer dir = null;
        if (facing != null) {
            dir = switch (facing) {
                case "east" -> 0;
                case "west" -> 1;
                case "south" -> 2;
                case "north" -> 3;
                default -> null;
            };
        }
        try {
            for (BlockPropertyType<?> prop : block.getProperties().getPropertyTypeSet()) {
                String name = prop.getName();
                Object value = null;
                if ("open_bit".equals(name) && open != null) {
                    value = Boolean.parseBoolean(open);
                } else if ("upside_down_bit".equals(name) && half != null) {
                    value = "top".equals(half);
                } else if ("minecraft:vertical_half".equals(name) && half != null
                        && ("top".equals(half) || "bottom".equals(half))) {
                    value = half;
                } else if (("direction".equals(name) || "weirdo_direction".equals(name)) && dir != null) {
                    value = dir;
                } else if ("minecraft:cardinal_direction".equals(name) && facing != null
                        && !"up".equals(facing) && !"down".equals(facing)) {
                    value = facing;
                } else if ("pillar_axis".equals(name) && axis != null) {
                    value = axis;
                } else if ("facing_direction".equals(name) && facing != null) {
                    value = switch (facing) {
                        case "down" -> 0;
                        case "up" -> 1;
                        case "north" -> 2;
                        case "south" -> 3;
                        case "west" -> 4;
                        case "east" -> 5;
                        default -> null;
                    };
                } else if (java.containsKey(name)) {
                    value = java.get(name);
                }
                if (value == null) {
                    continue;
                }
                try {
                    block.setPropertyValue(prop.tryCreateValue(value));
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean alive(Entity entity) {
        return entity != null && entity.isAlive() && !entity.isClosed();
    }

    public static void remove(Entity entity) {
        if (entity != null && !entity.isClosed()) {
            entity.close();
        }
    }

    public static void damage(Entity entity, double amount) {
        if (entity != null) {
            entity.attack((float) amount);
        }
    }

    public static void velocity(Entity entity, Vector3 vector) {
        if (entity != null && vector != null) {
            entity.setMotion(vector);
        }
    }

    public static Vector3 direction(Location location) {
        if (location == null) {
            return new Vector3(0, 0, 1);
        }
        double yaw = Math.toRadians(location.getYaw());
        return new Vector3(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    public static void removeEffect(EntityLiving entity, String name) {
        if (entity == null) {
            return;
        }
        try {
            Effect effect = Effect.get(id(name));
            if (effect != null) {
                entity.removeEffect(effect.getType());
            }
        } catch (Throwable ignored) {
        }
    }

    public static void actionBar(Player player, String message) {
        if (player != null && message != null) {
            player.sendActionBar(message);
        }
    }

    public static void sound(Location location, String bukkitSound) {
        if (location == null || bukkitSound == null) {
            return;
        }
        play(location, bukkitSound.toLowerCase(Locale.ROOT).replace("entity_", "mob.").replace("block_", "block.").replace(' ', '_').replace('_', '.'));
    }

    public static boolean idEq(String a, String b) {
        return bukkitName(a).equals(bukkitName(b));
    }

    public static boolean idEq(Block block, String id) {
        return block != null && idEq(block.getId(), id);
    }

    public static boolean idEq(Item item, String id) {
        return item != null && idEq(item.getId(), id);
    }

    public static Item item(String id) {
        return Items.item(id, 1);
    }

    public static Item item(String id, int count) {
        return Items.item(id, count);
    }

    public static Item item(Item template, int count) {
        return Items.item(template, count);
    }

    public static Item named(Item item, String name, java.util.List<String> lore) {
        return Items.named(item, name, lore);
    }

    public static Item appendLore(Item item, java.util.List<String> extra) {
        return Items.appendLore(item, extra);
    }

    public static void enchant(Item item, Map<String, Integer> enchants) {
        Items.enchant(item, enchants);
    }

    public static Location loc(Level level, double x, double y, double z) {
        return new Location(x, y, z, level);
    }

    public static Location loc(Level level, double x, double y, double z, double yaw, double pitch) {
        return new Location(x, y, z, yaw, pitch, level);
    }

    public static Location copy(Location location) {
        if (location == null) {
            return null;
        }
        return new Location(location.getX(), location.getY(), location.getZ(),
                location.getYaw(), location.getPitch(), location.getLevel());
    }

    public static Location add(Location location, double x, double y, double z) {
        if (location == null) {
            return null;
        }
        return new Location(location.getX() + x, location.getY() + y, location.getZ() + z,
                location.getYaw(), location.getPitch(), location.getLevel());
    }

    public static Level world(String name) {
        if (name == null || name.isBlank()) {
            return Server.getInstance().getDefaultLevel();
        }
        Level level = Server.getInstance().getLevelByName(name);
        return level != null ? level : Server.getInstance().getDefaultLevel();
    }

    public static Collection<Player> players() {
        return Server.getInstance().getOnlinePlayers().values();
    }

    public static Collection<Player> players(Level level) {
        if (level == null || level.getPlayers() == null) {
            return java.util.List.of();
        }
        return level.getPlayers().values();
    }

    public static boolean creative(Player player) {
        if (player == null) {
            return false;
        }
        int mode = player.getGamemode();
        return mode == Player.CREATIVE || mode == Player.SPECTATOR;
    }

    public static void dropLeftovers(Location location, Item[] leftovers) {
        if (leftovers == null) {
            return;
        }
        for (Item leftover : leftovers) {
            drop(location, leftover);
        }
    }

    public static void hand(Entity entity, Item item) {
        if (entity instanceof Player player) {
            player.getInventory().setItemInMainHand(item);
        }
    }

    public static Player player(UUID uuid) {
        return uuid == null ? null : Server.getInstance().getPlayer(uuid).orElse(null);
    }

    public static Entity entity(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        for (Level level : Server.getInstance().getLevels().values()) {
            for (Entity entity : level.getEntities()) {
                if (uuid.equals(entity.getUniqueId())) {
                    return entity;
                }
            }
        }
        return null;
    }

    public static void broadcast(String message) {
        Server.getInstance().broadcastMessage(message);
    }

    public static TaskHandler later(Plugin plugin, Runnable task, int ticks) {
        return Server.getInstance().getScheduler().scheduleDelayedTask(plugin, task, Math.max(1, ticks));
    }

    public static TaskHandler repeat(Plugin plugin, Runnable task, int delay, int period) {
        return Server.getInstance().getScheduler().scheduleDelayedRepeatingTask(
                plugin, task, Math.max(1, delay), Math.max(1, period));
    }

    public static TaskHandler now(Plugin plugin, Runnable task) {
        return Server.getInstance().getScheduler().scheduleTask(plugin, task);
    }

    public static void cancel(TaskHandler handler) {
        if (handler != null) {
            handler.cancel();
        }
    }

    public static Block block(Location location) {
        if (location == null || location.getLevel() == null) {
            return Block.get(AIR);
        }
        return location.getLevel().getBlock(location.getFloorX(), location.getFloorY(), location.getFloorZ());
    }

    public static String blockId(Location location) {
        return block(location).getId();
    }

    public static void setBlock(Location location, String id) {
        if (location == null || location.getLevel() == null) {
            return;
        }
        String clean = id == null ? AIR : id;
        int bracket = clean.indexOf('[');
        if (bracket >= 0) {
            clean = clean.substring(0, bracket);
        }
        location.getLevel().setBlock(location, Block.get(id(clean)), true, true);
    }

    public static Entity spawn(Location location, String type) {
        if (location == null || location.getLevel() == null) {
            return null;
        }
        loadChunk(location);
        String primary = id(type);
        Entity entity = tryCreate(primary, location);
        if (entity == null && primary.contains("villager") && !primary.contains("villager_v2")) {
            entity = tryCreate("minecraft:villager_v2", location);
        }
        if (entity == null && primary.contains("armor_stand")) {
            entity = tryCreate("minecraft:armor_stand", location);
            if (entity == null) {
                entity = tryCreate("armor_stand", location);
            }
        }
        return entity;
    }

    private static Entity tryCreate(String identifier, Location location) {
        try {
            Entity entity = Entity.createEntity(identifier, location);
            if (entity != null) {
                entity.spawnToAll();
            }
            return entity;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void prepareHologram(Entity stand, String line) {
        if (stand == null) {
            return;
        }
        if (line != null) {
            stand.setNameTag(line);
        }
        stand.setNameTagVisible(true);
        alwaysShowName(stand);
        stand.setImmobile(true);
        setInvisible(stand, true);
        try {
            // Tiny scale culls the nametag from side angles on Bedrock.
            stand.setScale(1.0f);
        } catch (Throwable ignored) {
        }
    }

    public static void alwaysShowName(Entity entity) {
        if (entity == null) {
            return;
        }
        try {
            entity.setNameTagAlwaysVisible(true);
        } catch (Throwable ignored) {
        }
        try {
            entity.setNameTagVisible(true);
        } catch (Throwable ignored) {
        }
    }

    public static EntityItem drop(Location location, Item item) {
        if (location == null || location.getLevel() == null || isAir(item)) {
            return null;
        }
        EntityItem[] dropped = location.getLevel().dropItemAndGetEntities(location, item);
        return dropped != null && dropped.length > 0 ? dropped[0] : null;
    }

    public static void play(Location location, String sound) {
        if (location == null || location.getLevel() == null || sound == null || sound.isBlank()) {
            return;
        }
        String name = sound.trim();
        // Pack events keep their id (newyear_sleigh). Vanilla ids use dots (random.levelup).
        if (name.indexOf('.') >= 0 || name.indexOf(':') >= 0) {
            name = name.toLowerCase(Locale.ROOT).replace('_', '.');
        }
        try {
            location.getLevel().addSound(location, name, 1.0f, 1.0f);
        } catch (Throwable ignored) {
        }
    }

    public static void play(Location location, Sound sound) {
        play(location, sound, 1.0f, 1.0f);
    }

    public static void play(Location location, Sound sound, float volume, float pitch) {
        if (location == null || location.getLevel() == null || sound == null) {
            return;
        }
        float vol = Math.max(0.0f, Math.min(1.0f, volume));
        float pit = Math.max(0.0f, pitch);
        try {
            location.getLevel().addSound(location, sound, vol, pit);
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setInvisible(Entity entity, boolean invisible) {
        if (entity == null) {
            return;
        }
        try {
            Class<?> flags = Class.forName("org.cloudburstmc.protocol.bedrock.data.actor.ActorFlags");
            Object flag = Enum.valueOf((Class<Enum>) flags, "INVISIBLE");
            entity.getClass().getMethod("setDataFlag", flags, boolean.class).invoke(entity, flag, invisible);
        } catch (Throwable ignored) {
        }
    }

    public static void particle(Location location) {
        if (location == null || location.getLevel() == null) {
            return;
        }
        addParticle(location, new FlameParticle(location));
    }

    public static void particle(Location location, String kind) {
        if (location == null || location.getLevel() == null) {
            return;
        }
        if (kind == null || kind.isBlank()) {
            particle(location);
            return;
        }
        try {
            switch (kind.toLowerCase(Locale.ROOT)) {
                case "explode", "flash" -> explodeParticle(location);
                case "huge", "blast" -> hugeParticle(location);
                case "portal", "end_rod", "endrod" -> portalParticle(location);
                case "smoke" -> smokeParticle(location);
                case "heart" -> heartParticle(location);
                case "redstone", "dust" -> dustParticle(location);
                case "enchant", "enchantment" -> enchantParticle(location);
                case "spell", "witch" -> spellParticle(location);
                case "spark", "crit" -> sparkParticle(location);
                case "cloud" -> cloudParticle(location);
                default -> particle(location);
            }
        } catch (Throwable ignored) {
            particle(location);
        }
    }

    private static void explodeParticle(Location location) {
        addParticle(location, new ExplodeParticle(location));
    }

    private static void hugeParticle(Location location) {
        addParticle(location, new HugeExplodeSeedParticle(location));
    }

    private static void portalParticle(Location location) {
        addParticle(location, new PortalParticle(location));
    }

    private static void smokeParticle(Location location) {
        addParticle(location, new SmokeParticle(location));
    }

    private static void heartParticle(Location location) {
        addParticle(location, new HeartParticle(location));
    }

    private static void dustParticle(Location location) {
        addParticle(location, new RedDustParticle(location));
    }

    private static void enchantParticle(Location location) {
        addParticle(location, new EnchantmentTableParticle(location));
    }

    private static void spellParticle(Location location) {
        addParticle(location, new MobSpellParticle(location));
    }

    private static void sparkParticle(Location location) {
        addParticle(location, new ElectricSparkParticle(location));
    }

    private static void cloudParticle(Location location) {
        addParticle(location, new CloudParticle(location));
    }

    private static void addParticle(Location location, Particle particle) {
        if (location == null || location.getLevel() == null || particle == null) {
            return;
        }
        try {
            location.getLevel().addParticle(particle);
        } catch (Throwable ignored) {
        }
    }

    public static void particle(Location location, Particle particle) {
        if (location == null || location.getLevel() == null || particle == null) {
            return;
        }
        location.getLevel().addParticle(particle);
    }

    public static Item cursorItem(Player player) {
        if (player == null) {
            return Item.AIR;
        }
        try {
            Inventory cursor = player.getCursorInventory();
            if (cursor == null || cursor.getSize() <= 0) {
                return Item.AIR;
            }
            Item item = cursor.getItem(0);
            return item == null ? Item.AIR : item;
        } catch (Throwable ignored) {
            return Item.AIR;
        }
    }

    public static void clearCursor(Player player) {
        if (player == null) {
            return;
        }
        try {
            Inventory cursor = player.getCursorInventory();
            if (cursor != null) {
                cursor.clearAll();
            }
        } catch (Throwable ignored) {
        }
    }

    public static void setCursor(Player player, Item item) {
        if (player == null) {
            return;
        }
        try {
            Inventory cursor = player.getCursorInventory();
            if (cursor != null) {
                cursor.setItem(0, item == null ? Item.AIR : item);
            }
        } catch (Throwable ignored) {
        }
    }

    public static Effect effect(String name, int duration, int amplifier) {
        Effect effect = Effect.get(id(name));
        if (effect == null) {
            return null;
        }
        return effect.setDuration(Math.max(1, duration)).setAmplifier(Math.max(0, amplifier)).setVisible(true);
    }

    public static void addEffect(EntityLiving entity, String name, int duration, int amplifier) {
        if (entity == null) {
            return;
        }
        Effect effect = effect(name, duration, amplifier);
        if (effect != null) {
            entity.addEffect(effect);
        }
    }

    public static void tag(Entity entity, String key, boolean value) {
        if (entity == null) {
            return;
        }
        entity.getNbt().putBoolean(key, value);
    }

    public static boolean tagged(Entity entity, String key) {
        return entity != null && entity.getNbt() != null && entity.getNbt().getBoolean(key);
    }

    public static void tagItem(Item item, String key, String value) {
        Items.tagItem(item, key, value);
    }

    public static String itemTag(Item item, String key) {
        return Items.itemTag(item, key);
    }

    /**
     * Bedrock GUI without a fake chest block above the player.
     * Uses {@link FakeInventoryType#ENTITY} (same idea as GeyserMC Java inventories:
     * an invisible container entity, not a client-side chest at +2 Y).
     */
    @FunctionalInterface
    public interface MenuClick {
        void click(Player player, int slot, Item incoming);
    }

    public static FakeInventory menu(String title, int size, BiConsumer<Player, Integer> onClick) {
        return PnxMenus.menu(title, size, onClick);
    }

    public static FakeInventory menu(String title, int size, MenuClick onClick) {
        return PnxMenus.menu(title, size, onClick);
    }

    public static Item button(String id, String name, List<String> lore) {
        return PnxMenus.button(id, name, lore);
    }

    public static void open(Player player, FakeInventory inventory) {
        PnxMenus.open(player, inventory);
    }

    public static org.powernukkitx.utils.Config yaml(File file) {
        return new org.powernukkitx.utils.Config(file);
    }

    public static Vector3 vec(double x, double y, double z) {
        return new Vector3(x, y, z);
    }

    public static final class SharedBar {
        private final Map<UUID, DummyBossBar> bars = new ConcurrentHashMap<>();
        private String title;
        private float length = 100f;

        public SharedBar(String title) {
            this.title = title == null ? "" : title;
        }

        public void setTitle(String title) {
            this.title = title == null ? "" : title;
            bars.values().forEach(bar -> bar.setText(this.title));
        }

        public void setProgress(double progress) {
            this.length = (float) (Math.max(0.0, Math.min(1.0, progress)) * 100.0);
            bars.values().forEach(bar -> bar.setLength(this.length));
        }

        public void addPlayer(Player player) {
            if (player == null) {
                return;
            }
            DummyBossBar existing = bars.remove(player.getUniqueId());
            if (existing != null) {
                existing.destroy();
            }
            DummyBossBar bar = new DummyBossBar.Builder(player).text(title).length(length).build();
            bar.create();
            bars.put(player.getUniqueId(), bar);
        }

        public void removePlayer(Player player) {
            if (player == null) {
                return;
            }
            DummyBossBar bar = bars.remove(player.getUniqueId());
            if (bar != null) {
                bar.destroy();
            }
        }

        public void removeAll() {
            bars.values().forEach(DummyBossBar::destroy);
            bars.clear();
        }

        public boolean hasPlayer(Player player) {
            return player != null && bars.containsKey(player.getUniqueId());
        }
    }
}
